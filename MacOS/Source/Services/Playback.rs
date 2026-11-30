use anyhow::{Result, anyhow};
use objc2::MainThreadMarker;
use objc2::rc::Retained;
use objc2_av_foundation::{
    AVPlayer, AVPlayerItem, AVPlayerItemStatus, AVPlayerStatus, AVPlayerTimeControlStatus,
    AVURLAsset,
};
use objc2_core_media::CMTime;
use objc2_foundation::{NSDictionary, NSProcessInfo, NSString, NSURL};
use url::Url;

const TIMESCALE: i32 = 1000;
// Значение ключа Apple, доступного с macOS 14. Строка не добавляет сильную ссылку при загрузке приложения.
const MIME_OPTION: &str = "AVURLAssetOutOfBandMIMETypeKey";
const MINIMUM_TYPED_STREAM_VERSION: isize = 14;
const PRELOAD_DURATION: f64 = 5.0;

pub struct CPlayback {
    c_Player: Retained<AVPlayer>,
    c_IsFastStart: bool,
}

impl CPlayback {
    pub fn new(url: &Url, volume: f32, is_fast_start: bool) -> Result<Self> {
        Self::with_mime(url, volume, is_fast_start, None)
    }

    /// Указывает контейнер для потока, который CDN отдаёт без расширения и аудио MIME.
    #[allow(dead_code)] // Используется в Glow, а GPUI-клиент открывает обычные адреса.
    pub fn with_mime(
        url: &Url,
        volume: f32,
        is_fast_start: bool,
        mime: Option<&str>,
    ) -> Result<Self> {
        let marker =
            MainThreadMarker::new().ok_or_else(|| anyhow!("Плеер требует главный поток macOS"))?;
        let address = NSURL::URLWithString(&NSString::from_str(url.as_str()))
            .ok_or_else(|| anyhow!("Недопустимая ссылка аудио"))?;
        // AVPlayer и AVPlayerItem создаются на главном потоке.
        let player = unsafe {
            if let Some(mime) = mime {
                let options: Retained<NSDictionary<NSString, objc2::runtime::AnyObject>> =
                    NSDictionary::from_slices(
                        &[&*NSString::from_str(MIME_OPTION)],
                        &[&*NSString::from_str(mime)],
                    );
                let asset = AVURLAsset::URLAssetWithURL_options(&address, Some(&options));
                let audio = AVPlayerItem::playerItemWithAsset(&asset, marker);
                AVPlayer::playerWithPlayerItem(Some(&audio), marker)
            } else {
                AVPlayer::playerWithURL(&address, marker)
            }
        };
        let playback = Self {
            c_Player: player,
            c_IsFastStart: is_fast_start,
        };
        playback.set_volume(volume);
        Ok(playback)
    }

    /// Проверяет доступность переопределения MIME в системном плеере.
    #[allow(dead_code)] // Этот режим используется в Glow.
    pub fn supports_typed_stream() -> bool {
        NSProcessInfo::processInfo()
            .operatingSystemVersion()
            .majorVersion
            >= MINIMUM_TYPED_STREAM_VERSION
    }

    /// Запускает буферизацию подготовленного элемента без вывода звука.
    #[allow(dead_code)] // Предзагрузкой управляет очередь Glow.
    pub fn prime(&self) -> bool {
        // AVFoundation допускает preroll только для готового AVPlayer.
        unsafe {
            if self.c_Player.status() != AVPlayerStatus::ReadyToPlay {
                return self.state().has_failed;
            }
            if let Some(audio) = self.current_item() {
                audio.setPreferredForwardBufferDuration(PRELOAD_DURATION);
            }
            self.c_Player.prerollAtRate_completionHandler(1.0, None);
        }
        true
    }

    pub fn play(&self) {
        // Ссылка удерживается Rust, вызов выполняется на главном потоке.
        unsafe {
            if self.c_IsFastStart {
                self.c_Player.playImmediatelyAtRate(1.);
            } else {
                self.c_Player.play();
            }
        };
    }

    pub fn pause(&self) {
        // Ссылка удерживается Rust, вызов выполняется на главном потоке.
        unsafe { self.c_Player.pause() };
    }

    pub fn seek(&self, seconds: f64) {
        if !seconds.is_finite() || seconds < 0. {
            return;
        }
        // Масштаб положительный, время конечно и неотрицательно.
        unsafe {
            self.c_Player
                .seekToTime(CMTime::with_seconds(seconds, TIMESCALE))
        };
    }

    pub fn set_volume(&self, volume: f32) {
        // AVFoundation ожидает линейное значение от 0 до 1.
        unsafe { self.c_Player.setVolume(volume.clamp(0., 1.)) };
    }

    /// Возвращает текущий элемент AVPlayer для работы на главном потоке.
    pub fn current_item(&self) -> Option<Retained<AVPlayerItem>> {
        // Объект создаётся и используется на главном потоке.
        unsafe { self.c_Player.currentItem() }
    }

    pub fn state(&self) -> SPlaybackState {
        // Объект и его элемент удерживаются на время чтения.
        unsafe {
            let current = self.current_item();
            SPlaybackState {
                position: finite_seconds(self.c_Player.currentTime().seconds()),
                duration: current
                    .as_ref()
                    .map_or(0., |track| finite_seconds(track.duration().seconds())),
                is_buffering: self.c_Player.timeControlStatus()
                    == AVPlayerTimeControlStatus::WaitingToPlayAtSpecifiedRate
                    || current
                        .as_ref()
                        .is_some_and(|track| track.status() == AVPlayerItemStatus::Unknown),
                has_failed: self.c_Player.status() == AVPlayerStatus::Failed
                    || current
                        .as_ref()
                        .is_some_and(|track| track.status() == AVPlayerItemStatus::Failed),
                has_ended: false,
                is_stopped: self.c_Player.rate() == 0.,
            }
        }
    }
}

fn finite_seconds(seconds: f64) -> f64 {
    if seconds.is_finite() {
        seconds.max(0.)
    } else {
        0.
    }
}

pub struct SPlaybackState {
    pub position: f64,
    pub duration: f64,
    pub is_buffering: bool,
    pub has_failed: bool,
    #[allow(dead_code)] // Конец трека на macOS определяется позицией и скоростью AVPlayer.
    pub has_ended: bool,
    pub is_stopped: bool,
}
