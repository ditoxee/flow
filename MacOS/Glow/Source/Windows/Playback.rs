use crate::win_rt::CWinRt;
use anyhow::{Context, Result, anyhow};
use std::{
    cell::{Cell, RefCell},
    path::PathBuf,
    sync::{
        Arc,
        atomic::{AtomicBool, Ordering},
        mpsc::{self, Receiver, TryRecvError},
    },
    thread,
};
use url::Url;
use windows::{
    Foundation::{TimeSpan, TypedEventHandler, Uri},
    Media::{
        Core::MediaSource,
        Playback::{
            MediaPlaybackSession, MediaPlaybackState, MediaPlayer, MediaPlayerFailedEventArgs,
        },
    },
    Storage::StorageFile,
    Win32::System::WinRT::{RO_INIT_MULTITHREADED, RO_INIT_SINGLETHREADED},
    core::HSTRING,
};

// WinRT хранит время в интервалах по 100 наносекунд.
const TICKS_PER_SECOND: f64 = 10_000_000.0;

#[derive(Default)]
struct SPlaybackSignals {
    s_HasEnded: AtomicBool,
    s_HasFailed: AtomicBool,
}

pub struct CPlayback {
    c_Player: MediaPlayer,
    c_Session: MediaPlaybackSession,
    c_Signals: Arc<SPlaybackSignals>,
    c_PendingFile: RefCell<Option<Receiver<Result<MediaSource>>>>,
    c_PendingSeek: Cell<Option<TimeSpan>>,
    c_IsPlaying: Cell<bool>,
    _Runtime: CWinRt,
}

impl CPlayback {
    /// Открывает локальный файл или поток для воспроизведения с заданной громкостью.
    pub fn new(url: &Url, volume: f32, _is_fast_start: bool) -> Result<Self> {
        let runtime = CWinRt::initialize(RO_INIT_SINGLETHREADED)?;
        let player = MediaPlayer::new().context("Не удалось запустить медиаплеер Windows")?;
        player.SetAutoPlay(false)?;
        let session = player.PlaybackSession()?;
        player.SetVolume(f64::from(volume.clamp(0., 1.)))?;
        let signals = Arc::new(SPlaybackSignals::default());
        let playback = Self {
            c_Player: player,
            c_Session: session,
            c_Signals: signals,
            c_PendingFile: RefCell::default(),
            c_PendingSeek: Cell::default(),
            c_IsPlaying: Cell::default(),
            _Runtime: runtime,
        };
        playback.watch_media()?;
        playback.set_source(url)?;
        Ok(playback)
    }

    /// Открывает типизированный файл оригинальной версии на Windows.
    pub fn with_mime(
        url: &Url,
        volume: f32,
        is_fast_start: bool,
        mime: Option<&str>,
    ) -> Result<Self> {
        anyhow::ensure!(
            mime.is_none(),
            "Этот источник требует локальный аудиофайл на Windows"
        );
        Self::new(url, volume, is_fast_start)
    }

    /// Продолжает подготовку источника Windows без запуска воспроизведения.
    pub fn prime(&self) -> bool {
        !self.state().is_buffering
    }

    fn watch_media(&self) -> Result<()> {
        let signals = Arc::clone(&self.c_Signals);
        self.c_Player
            .MediaEnded(&TypedEventHandler::new(move |_, _| {
                signals.s_HasEnded.store(true, Ordering::Relaxed);
                Ok(())
            }))?;
        let signals = Arc::clone(&self.c_Signals);
        self.c_Player.MediaFailed(
            &TypedEventHandler::<MediaPlayer, MediaPlayerFailedEventArgs>::new(move |_, args| {
                signals.s_HasFailed.store(true, Ordering::Relaxed);
                if let Some(code) = args.as_ref().and_then(|args| args.ExtendedErrorCode().ok()) {
                    eprintln!("Воспроизведение Windows завершилось ошибкой: {code:?}");
                }
                Ok(())
            }),
        )?;
        Ok(())
    }

    fn set_source(&self, url: &Url) -> Result<()> {
        if url.scheme() == "file" {
            let path = url
                .to_file_path()
                .map_err(|()| anyhow!("Некорректный путь аудио"))?;
            let (sender, receiver) = mpsc::channel();
            thread::Builder::new()
                .name("GlowAudio".into())
                .spawn(move || {
                    let source = open_file(path);
                    // При смене трека получатель уже может быть закрыт.
                    let _ = sender.send(source);
                })?;
            self.c_PendingFile.replace(Some(receiver));
            return Ok(());
        }
        let uri = Uri::CreateUri(&HSTRING::from(url.as_str()))?;
        let source = MediaSource::CreateFromUri(&uri)?;
        self.c_Player.SetSource(&source)?;
        Ok(())
    }

    fn finish_opening_file(&self) -> Result<()> {
        let mut pending_file = self.c_PendingFile.borrow_mut();
        let Some(receiver) = pending_file.as_ref() else {
            return Ok(());
        };
        let source = match receiver.try_recv() {
            Ok(source) => source,
            Err(TryRecvError::Empty) => return Ok(()),
            Err(error) => Err(error.into()),
        };
        *pending_file = None;
        self.c_Player.SetSource(&source?)?;
        if self.c_IsPlaying.get() {
            self.c_Player.Play()?;
        }
        Ok(())
    }

    /// Запускает или возобновляет воспроизведение.
    pub fn play(&self) {
        self.c_IsPlaying.set(true);
        if self.c_PendingFile.borrow().is_none()
            && let Err(error) = self.c_Player.Play()
        {
            eprintln!(
                "Не удалось продолжить воспроизведение Windows: {:?}",
                error.code()
            );
            self.c_Signals.s_HasFailed.store(true, Ordering::Relaxed);
        }
    }

    /// Приостанавливает текущий трек.
    pub fn pause(&self) {
        self.c_IsPlaying.set(false);
        if self.c_PendingFile.borrow().is_none()
            && let Err(error) = self.c_Player.Pause()
        {
            eprintln!(
                "Не удалось приостановить воспроизведение Windows: {:?}",
                error.code()
            );
            self.c_Signals.s_HasFailed.store(true, Ordering::Relaxed);
        }
    }

    /// Перемещает позицию воспроизведения в секундах.
    pub fn seek(&self, seconds: f64) {
        if !seconds.is_finite() || seconds < 0. {
            return;
        }
        self.c_PendingSeek.set(Some(TimeSpan {
            Duration: (seconds * TICKS_PER_SECOND).round() as i64,
        }));
        self.apply_seek();
    }

    fn apply_seek(&self) {
        let Some(position) = self.c_PendingSeek.get() else {
            return;
        };
        if !self.c_Session.CanSeek().unwrap_or(false) {
            return;
        }
        self.c_PendingSeek.set(None);
        if let Err(error) = self.c_Session.SetPosition(position) {
            eprintln!("Не удалось перемотать трек Windows: {:?}", error.code());
        }
    }

    /// Устанавливает линейную громкость.
    pub fn set_volume(&self, volume: f32) {
        if let Err(error) = self.c_Player.SetVolume(f64::from(volume.clamp(0., 1.))) {
            eprintln!("Не удалось изменить громкость Windows: {:?}", error.code());
        }
    }

    /// Возвращает позицию, длительность и признаки загрузки, завершения или ошибки.
    pub fn state(&self) -> SPlaybackState {
        if let Err(error) = self.finish_opening_file() {
            eprintln!("Не удалось открыть локальный аудиофайл: {error:#}");
            self.c_Signals.s_HasFailed.store(true, Ordering::Relaxed);
        }
        self.apply_seek();
        let state = self.c_Session.PlaybackState();
        let has_ended = self.c_Signals.s_HasEnded.load(Ordering::Relaxed);
        SPlaybackState {
            position: span_seconds(self.c_Session.Position().unwrap_or_default()),
            duration: span_seconds(self.c_Session.NaturalDuration().unwrap_or_default()),
            is_buffering: !has_ended
                && matches!(
                    state,
                    Ok(MediaPlaybackState::None
                        | MediaPlaybackState::Opening
                        | MediaPlaybackState::Buffering)
                ),
            has_failed: state.is_err() || self.c_Signals.s_HasFailed.load(Ordering::Relaxed),
            has_ended,
            is_stopped: matches!(
                state,
                Ok(MediaPlaybackState::None | MediaPlaybackState::Paused)
            ),
        }
    }
}

impl Drop for CPlayback {
    fn drop(&mut self) {
        if let Err(error) = self.c_Player.Close() {
            eprintln!("Не удалось закрыть медиаплеер Windows: {:?}", error.code());
        }
    }
}

fn open_file(path: PathBuf) -> Result<MediaSource> {
    let _runtime = CWinRt::initialize(RO_INIT_MULTITHREADED)?;
    let file = StorageFile::GetFileFromPathAsync(&HSTRING::from(path.as_os_str()))?.join()?;
    Ok(MediaSource::CreateFromStorageFile(&file)?)
}

fn span_seconds(span: TimeSpan) -> f64 {
    span.Duration.max(0) as f64 / TICKS_PER_SECOND
}

#[cfg_attr(test, derive(Debug))]
pub struct SPlaybackState {
    pub position: f64,
    pub duration: f64,
    pub is_buffering: bool,
    pub has_failed: bool,
    pub has_ended: bool,
    pub is_stopped: bool,
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::{
        io::Write,
        time::{Duration, Instant},
    };
    use windows::Win32::UI::WindowsAndMessaging::{DispatchMessageW, MSG, PM_REMOVE, PeekMessageW};

    // Стандартный монофонический PCM проверяет проигрыватель без внешних сервисов.
    const SAMPLE_RATE: u32 = 8_000;
    const SAMPLE_BYTES: u16 = 2;
    const AUDIO_SECONDS: u32 = 4;
    const TEST_TIMEOUT: Duration = Duration::from_secs(15);
    const POLL_INTERVAL: Duration = Duration::from_millis(25);

    #[test]
    #[ignore = "требуется рабочая аудиосессия Windows"]
    fn воспроизводит_перематывает_и_завершает_локальный_wav() {
        let mut audio = tempfile::Builder::new().suffix(".wav").tempfile().unwrap();
        write_wave(&mut audio);
        let url = Url::from_file_path(audio.path()).unwrap();
        let playback = CPlayback::new(&url, 0., false).unwrap();
        playback.play();
        let state = wait_for_state(&playback, "play", |state| state.position > 0.05);
        assert_eq!(state.duration, f64::from(AUDIO_SECONDS));

        playback.pause();
        wait_for_state(&playback, "pause", |state| state.is_stopped);
        let target = f64::from(AUDIO_SECONDS) - 0.5;
        playback.seek(target);
        wait_for_state(&playback, "seek", |state| {
            (state.position - target).abs() < 0.05
        });
        playback.play();
        wait_for_state(&playback, "end", |state| state.has_ended);
    }

    fn write_wave(file: &mut impl Write) {
        let byte_rate = SAMPLE_RATE * u32::from(SAMPLE_BYTES);
        let samples = byte_rate * AUDIO_SECONDS;
        let block_header_bytes = 36;
        let format_header_bytes = 16_u32;
        let pcm_format = 1_u16;
        let mono_channels = 1_u16;
        file.write_all(b"RIFF").unwrap();
        file.write_all(&(samples + block_header_bytes).to_le_bytes())
            .unwrap();
        file.write_all(b"WAVEfmt ").unwrap();
        file.write_all(&format_header_bytes.to_le_bytes()).unwrap();
        file.write_all(&pcm_format.to_le_bytes()).unwrap();
        file.write_all(&mono_channels.to_le_bytes()).unwrap();
        file.write_all(&SAMPLE_RATE.to_le_bytes()).unwrap();
        file.write_all(&byte_rate.to_le_bytes()).unwrap();
        file.write_all(&SAMPLE_BYTES.to_le_bytes()).unwrap();
        file.write_all(&(SAMPLE_BYTES * u8::BITS as u16).to_le_bytes())
            .unwrap();
        file.write_all(b"data").unwrap();
        file.write_all(&samples.to_le_bytes()).unwrap();
        file.write_all(&vec![0; samples as usize]).unwrap();
        file.flush().unwrap();
    }

    fn wait_for_state(
        playback: &CPlayback,
        phase: &str,
        matches: impl Fn(&SPlaybackState) -> bool,
    ) -> SPlaybackState {
        let started = Instant::now();
        loop {
            pump_windows_messages();
            let state = playback.state();
            assert!(
                !state.has_failed,
                "WinRT playback failed at {phase}: {state:?}"
            );
            if matches(&state) {
                return state;
            }
            assert!(
                started.elapsed() < TEST_TIMEOUT,
                "WinRT timed out at {phase}: {state:?}"
            );
            thread::sleep(POLL_INTERVAL);
        }
    }

    fn pump_windows_messages() {
        let mut message = MSG::default();
        // В приложении STA-сообщения доставляет цикл Rune, а тест запускается без него.
        unsafe {
            while PeekMessageW(&mut message, None, 0, 0, PM_REMOVE).as_bool() {
                DispatchMessageW(&message);
            }
        }
    }
}
