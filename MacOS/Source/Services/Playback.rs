use anyhow::{Result, anyhow};
use objc2::MainThreadMarker;
use objc2::rc::Retained;
use objc2_av_foundation::{AVPlayer, AVPlayerItem, AVPlayerItemStatus, AVPlayerTimeControlStatus};
use objc2_core_media::CMTime;
use objc2_foundation::{NSString, NSURL};
use url::Url;

const TIMESCALE: i32 = 1000;

pub struct CPlayback {
    c_Player: Retained<AVPlayer>,
    c_IsFastStart: bool,
}

impl CPlayback {
    pub fn new(url: &Url, volume: f32, is_fast_start: bool) -> Result<Self> {
        let marker =
            MainThreadMarker::new().ok_or_else(|| anyhow!("Плеер требует главный поток macOS"))?;
        let address = NSURL::URLWithString(&NSString::from_str(url.as_str()))
            .ok_or_else(|| anyhow!("Недопустимая ссылка аудио"))?;
        // AVPlayer создаётся на главном потоке и остаётся внутри GPUI-сущности.
        let player = unsafe { AVPlayer::playerWithURL(&address, marker) };
        let playback = Self {
            c_Player: player,
            c_IsFastStart: is_fast_start,
        };
        playback.set_volume(volume);
        Ok(playback)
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
                has_failed: current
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
