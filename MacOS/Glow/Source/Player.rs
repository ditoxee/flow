use super::*;
use crate::backend::{EStreamTarget, SStream};
use crate::library::EQuality;
use std::time::{Duration, Instant};

// Храним историю компактной, чтобы она целиком открывалась без ожидания сети.
const RECENT_LIMIT: usize = 100;
// Подготовленные потоки живут недолго: CDN может выдать подписанный URL.
const PRELOAD_LIFETIME: Duration = Duration::from_secs(5 * 60);
const PRELOAD_LIMIT: usize = 2;
const PRELOAD_POLL_INTERVAL: f64 = 0.25;

#[derive(Clone, Eq, PartialEq)]
struct SStreamKey {
    s_Track: String,
    s_Source: ESource,
    s_Original: Option<Url>,
    s_Quality: EQuality,
    s_AccountRequest: u64,
}

enum EPreload {
    Loading,
    Failed,
    Ready(Box<SPreparedStream>),
}

struct SPreparedStream {
    s_Stream: SStream,
    s_Player: Option<CPlayback>,
    s_IsPrimed: bool,
    s_ReadyAt: Instant,
}

struct SPreload {
    s_Key: SStreamKey,
    s_Request: u64,
    s_State: EPreload,
}

#[derive(Default)]
pub(super) struct CPrefetch {
    c_Entries: Vec<SPreload>,
    c_InFlight: usize,
    c_NextRequest: u64,
    c_Waiting: Option<u64>,
    c_NextPoll: f64,
}

impl CGlow {
    pub fn play_queue(&mut self, mut tracks: Vec<STrack>, index: usize) {
        if tracks.get(index).is_none() {
            return;
        }
        self.stop_wave();
        self.c_QueueTitle = self.queue_title();
        let index = if self.c_IsShuffle {
            use rand::seq::SliceRandom;
            tracks.swap(0, index);
            tracks[1..].shuffle(&mut rand::rng());
            0
        } else {
            index
        };
        self.c_Queue = tracks;
        self.begin(index, 0.0);
    }

    pub fn play_track(&mut self, track: STrack) {
        if self
            .track()
            .is_some_and(|current| current.key() == track.key())
        {
            self.toggle_play();
            return;
        }
        let tracks = self.tracks_for_page(&track);
        let selected = tracks.iter().position(|song| song.key() == track.key());
        match selected {
            Some(index) => self.play_queue(tracks, index),
            None => self.play_queue(vec![track], 0),
        }
    }

    fn tracks_for_page(&self, track: &STrack) -> Vec<STrack> {
        match &self.c_Page {
            EPage::Home | EPage::Recents => self.c_Recent.clone(),
            EPage::Search | EPage::SearchTracks(_) => {
                self.c_Results[usize::from(track.source == ESource::YouTube)].clone()
            }
            EPage::YandexPlaylist(kind) => {
                self.c_PlaylistTracks.get(kind).cloned().unwrap_or_default()
            }
            EPage::Playlist(name) => self.c_Lists.get(name).cloned().unwrap_or_default(),
            EPage::Library => self.music(),
            EPage::Favorites => self.c_FavoriteRows.to_vec(),
            EPage::Downloads => self.c_Library.downloads.clone(),
            EPage::Album => self
                .c_Album
                .as_ref()
                .map(|album| album.tracks.clone())
                .unwrap_or_default(),
            EPage::Artist => self
                .c_Artist
                .as_ref()
                .map(|artist| artist.s_Catalog.s_Tracks.clone())
                .unwrap_or_default(),
            _ => Vec::new(),
        }
    }

    fn queue_title(&self) -> Option<String> {
        match &self.c_Page {
            EPage::YandexPlaylist(kind) => self
                .c_Playlists
                .iter()
                .find(|playlist| playlist.s_Kind == *kind)
                .map(|playlist| playlist.s_Title.clone()),
            EPage::Album | EPage::Artist => Some(self.c_DetailTitle.clone()),
            EPage::Track => self.c_QueueTitle.clone(),
            page => Some(page.title().to_owned()),
        }
    }

    pub fn playback_context(&self) -> Option<&str> {
        if self.c_IsPlayingManual {
            Some("Ручная очередь")
        } else {
            self.c_QueueTitle.as_deref()
        }
    }

    fn begin(&mut self, index: usize, position: f64) {
        let Some(track) = self.c_Queue.get(index).cloned() else {
            return;
        };
        if let Some(player) = self.c_Player.take() {
            player.pause();
        }
        self.c_Index = index;
        #[cfg(target_os = "macos")]
        {
            self.c_Meter = CAudioMeter::default();
        }
        self.c_OriginalFallback = None;
        self.c_OriginalAudio = None;
        self.c_IsPlayingManual = false;
        self.c_HasRecordedCurrent = false;
        self.c_PlayerRequest += 1;
        self.c_Prefetch.c_Waiting = None;
        self.c_HasRetriedStream = false;
        self.c_IsNetworkPlayback = track.source != ESource::Local;
        self.c_SeekOnLoad = position;
        self.c_Position = position;
        self.c_Duration = track.duration;
        self.c_IsPlaying = true;
        self.c_IsBuffering = !self.c_IsHeadless;
        self.queue_art(std::slice::from_ref(&track));
        self.c_LyricsRequest += 1;
        self.c_Lyrics = None;
        self.c_AreLyricsPending = false;
        self.c_LyricsError = None;
        if self.c_Side == ESide::Lyrics {
            self.request_lyrics();
        }
        if !self.c_IsHeadless {
            self.load_stream(track);
        }
    }

    fn load_stream(&mut self, track: STrack) {
        let key = self.stream_key(&track);
        if let Some(index) = self
            .c_Prefetch
            .c_Entries
            .iter()
            .position(|entry| entry.s_Key == key)
        {
            let entry = &self.c_Prefetch.c_Entries[index];
            if matches!(entry.s_State, EPreload::Loading) {
                self.c_Prefetch.c_Waiting = Some(entry.s_Request);
                return;
            }
            let entry = self.c_Prefetch.c_Entries.swap_remove(index);
            if let EPreload::Ready(prepared) = entry.s_State
                && prepared.s_ReadyAt.elapsed() < PRELOAD_LIFETIME
            {
                let player = prepared
                    .s_Player
                    .filter(|player| !player.state().has_failed);
                self.receive_stream(Ok(prepared.s_Stream), player);
                return;
            }
        }
        self.c_Backend.stream(
            EStreamTarget::Current(self.c_PlayerRequest),
            track,
            key.s_Quality,
            key.s_Original,
        );
    }

    fn stream_key(&self, track: &STrack) -> SStreamKey {
        SStreamKey {
            s_Track: track.key(),
            s_Source: track.source,
            s_Original: self.original_for(track).cloned(),
            s_Quality: self.c_Library.quality,
            s_AccountRequest: self.c_AuthRequest,
        }
    }

    fn upcoming_tracks(&self) -> Vec<STrack> {
        let armed_wave = self.c_Wave.as_ref().filter(|wave| wave.s_IsArmed);
        if let Some(wave) = armed_wave {
            return wave
                .s_Ready
                .iter()
                .flat_map(|batch| &batch.s_Tracks)
                .take(PRELOAD_LIMIT)
                .cloned()
                .collect();
        }
        let wrap = self.c_Repeat == ERepeat::All && self.c_Wave.is_none();
        let current = self.track();
        let mut upcoming: Vec<STrack> = Vec::new();
        for track in self
            .c_ManualQueue
            .iter()
            .chain(self.c_Queue.iter().skip(self.c_Index + 1))
            .chain(
                self.c_Queue
                    .iter()
                    .take(if wrap { self.c_Index } else { 0 }),
            )
        {
            let matches = |other: &STrack| other.id == track.id && other.source == track.source;
            if current.is_some_and(matches) || upcoming.iter().any(matches) {
                continue;
            }
            upcoming.push(track.clone());
            if upcoming.len() == PRELOAD_LIMIT {
                break;
            }
        }
        upcoming
    }

    pub(super) fn poll_prefetch(&mut self, clock: f64, tx: &mut Tx) {
        if self.c_IsHeadless || !self.c_IsPlaying || !self.c_HasRecordedCurrent {
            return;
        }
        if clock >= self.c_Prefetch.c_NextPoll {
            self.c_Prefetch.c_NextPoll = clock + PRELOAD_POLL_INTERVAL;
            self.refresh_prefetch();
        }
        tx.wake_at(self.c_Prefetch.c_NextPoll);
    }

    fn refresh_prefetch(&mut self) {
        let upcoming = self
            .upcoming_tracks()
            .into_iter()
            .filter(|track| track.source != ESource::Local)
            .map(|track| (self.stream_key(&track), track))
            .collect::<Vec<_>>();
        let waiting = self.c_Prefetch.c_Waiting;
        self.c_Prefetch.c_Entries.retain_mut(|entry| {
            if waiting == Some(entry.s_Request) {
                return true;
            }
            if !upcoming.iter().any(|(key, _)| key == &entry.s_Key) {
                return false;
            }
            if let EPreload::Ready(prepared) = &mut entry.s_State {
                if prepared.s_ReadyAt.elapsed() >= PRELOAD_LIFETIME {
                    return false;
                }
                if let Some(player) = &prepared.s_Player
                    && !prepared.s_IsPrimed
                {
                    prepared.s_IsPrimed = player.prime();
                }
            }
            true
        });
        for (key, track) in upcoming {
            if self.c_Prefetch.c_InFlight >= PRELOAD_LIMIT {
                break;
            }
            if self
                .c_Prefetch
                .c_Entries
                .iter()
                .any(|entry| entry.s_Key == key)
            {
                continue;
            }
            self.c_Prefetch.c_NextRequest += 1;
            let request = self.c_Prefetch.c_NextRequest;
            self.c_Backend.stream(
                EStreamTarget::Upcoming(request),
                track,
                key.s_Quality,
                key.s_Original.clone(),
            );
            self.c_Prefetch.c_InFlight += 1;
            self.c_Prefetch.c_Entries.push(SPreload {
                s_Key: key,
                s_Request: request,
                s_State: EPreload::Loading,
            });
        }
    }

    pub(super) fn receive_preloaded(&mut self, request: u64, result: anyhow::Result<SStream>) {
        self.c_Prefetch.c_InFlight -= 1;
        let Some(index) = self
            .c_Prefetch
            .c_Entries
            .iter()
            .position(|entry| entry.s_Request == request)
        else {
            return;
        };
        if self.c_Prefetch.c_Waiting == Some(request) {
            self.c_Prefetch.c_Waiting = None;
            self.c_Prefetch.c_Entries.swap_remove(index);
            self.receive_stream(result, None);
            return;
        }
        let entry = &mut self.c_Prefetch.c_Entries[index];
        entry.s_State = match result {
            Ok(stream) => {
                let original = stream
                    .s_Original
                    .as_ref()
                    .and_then(|result| result.as_ref().ok());
                let (url, mime) = original.map_or((&stream.s_Standard, None), |audio| {
                    (&audio.s_Url, audio.s_Mime)
                });
                let is_fast = entry.s_Key.s_Source == ESource::YouTube;
                let player = make_player(url, self.c_Volume, is_fast, mime)
                    .inspect_err(|error| eprintln!("Не удалось подготовить аудиобуфер: {error:#}"))
                    .ok();
                EPreload::Ready(Box::new(SPreparedStream {
                    s_Stream: stream,
                    s_Player: player,
                    s_IsPrimed: false,
                    s_ReadyAt: Instant::now(),
                }))
            }
            Err(error) => {
                eprintln!("Не удалось подготовить следующий поток: {error:#}");
                EPreload::Failed
            }
        };
    }

    pub(super) fn receive_stream(
        &mut self,
        result: anyhow::Result<SStream>,
        prepared: Option<CPlayback>,
    ) {
        let result = result.and_then(|stream| {
            let (original_player, standard_player) =
                if stream.s_Original.as_ref().is_some_and(Result::is_ok) {
                    (prepared, None)
                } else {
                    (None, prepared)
                };
            match stream.s_Original.transpose() {
                Ok(Some(original)) if !self.c_AreOriginalsDisabled => {
                    if self.try_original(original, original_player) {
                        self.c_OriginalFallback = Some(stream.s_Standard);
                        return Ok(());
                    }
                }
                Err(error) => {
                    eprintln!("Не удалось подготовить оригинальную версию: {error:#}");
                    self.mark_original_unavailable();
                }
                _ => {}
            }
            self.open_stream(&stream.s_Standard, None, standard_player)
        });
        if let Err(error) = result {
            eprintln!("Не удалось открыть аудиопоток: {error:#}");
            if self.retry_stream() {
                return;
            }
            self.c_IsPlaying = false;
            self.c_IsBuffering = false;
            self.status(format!("Не удалось воспроизвести трек: {error}"));
        }
    }

    fn try_original(
        &mut self,
        original: crate::originals::SOriginalAudio,
        prepared: Option<CPlayback>,
    ) -> bool {
        let opened = self.open_stream(&original.s_Url, original.s_Mime, prepared);
        if let Err(error) = opened {
            eprintln!("Оригинальная версия трека: {error}");
            self.mark_original_unavailable();
            return false;
        }
        self.c_OriginalAudio = original.s_File;
        true
    }

    fn open_stream(
        &mut self,
        url: &Url,
        mime: Option<&str>,
        prepared: Option<CPlayback>,
    ) -> anyhow::Result<()> {
        let is_fast = self
            .track()
            .is_some_and(|track| track.source == ESource::YouTube);
        self.c_IsNetworkPlayback = url.scheme() == "https";
        let player = prepared.map_or_else(|| make_player(url, self.c_Volume, is_fast, mime), Ok)?;
        player.set_volume(self.c_Volume);
        if self.c_SeekOnLoad > 0.0 {
            player.seek(self.c_SeekOnLoad);
        }
        if self.c_IsPlaying {
            player.play();
        }
        self.c_Player = Some(player);
        #[cfg(target_os = "macos")]
        {
            self.c_Meter = CAudioMeter::default();
        }
        Ok(())
    }

    fn mark_original_unavailable(&mut self) {
        if let Some(id) = self.track().map(|track| track.id.clone()) {
            self.c_OriginalFailures.insert(id);
        }
    }

    fn restore_standard_stream(&mut self) -> bool {
        let Some(standard) = self.c_OriginalFallback.take() else {
            return false;
        };
        self.mark_original_unavailable();
        self.c_SeekOnLoad = self.c_Position;
        self.c_IsBuffering = true;
        let restored = self.open_stream(&standard, None, None);
        self.c_OriginalAudio = None;
        match restored {
            Ok(()) => true,
            Err(error) => {
                eprintln!("Не удалось переключиться на поток сервиса: {error}");
                false
            }
        }
    }

    fn retry_stream(&mut self) -> bool {
        if self.c_HasRetriedStream || !self.c_IsNetworkPlayback || !self.c_IsPlaying {
            return false;
        }
        let Some(track) = self.track().cloned() else {
            return false;
        };
        self.c_HasRetriedStream = true;
        self.c_Player = None;
        self.c_PlayerRequest += 1;
        self.c_SeekOnLoad = self.c_Position;
        self.c_IsBuffering = !self.c_IsHeadless;
        if !self.c_IsHeadless {
            self.c_Backend.stream(
                EStreamTarget::Retry(self.c_PlayerRequest),
                track,
                self.c_Library.quality,
                None,
            );
        }
        true
    }

    #[cfg(target_os = "macos")]
    pub(super) fn update_meter(&mut self, elapsed: f32) -> bool {
        if self.c_IsReducedMotion {
            return std::mem::replace(&mut self.c_AudioLevel, 0.0) > 0.0;
        }
        if elapsed <= 0.0 {
            return false;
        }
        let target = if self.c_IsPlaying && !self.c_IsBuffering {
            if self.c_Meter.needs_attachment()
                && let Some(item) = self.c_Player.as_ref().and_then(CPlayback::current_item)
                && let Err(error) = self.c_Meter.attach(&item)
            {
                eprintln!("Аудиометр: {error}");
            }
            self.c_Meter.level().sqrt()
        } else {
            0.0
        };
        let rate = if target > self.c_AudioLevel {
            16.0
        } else {
            8.0
        };
        let level =
            self.c_AudioLevel + (target - self.c_AudioLevel) * (1.0 - (-rate * elapsed).exp());
        let level = if level < 0.002 { 0.0 } else { level };
        let changed =
            (level - self.c_AudioLevel).abs() > 0.001 || level == 0.0 && self.c_AudioLevel > 0.0;
        self.c_AudioLevel = level;
        changed
    }

    #[cfg(target_os = "windows")]
    pub(super) fn update_meter(&mut self, _elapsed: f32) -> bool {
        // shortcut: Windows MediaPlayer не передаёт PCM. Используем анимацию по времени.
        false
    }

    pub(super) fn update_playback(&mut self) -> bool {
        let Some(player) = self.c_Player.as_ref() else {
            return false;
        };
        let state = player.state();
        if state.has_failed {
            if self.restore_standard_stream() || self.retry_stream() {
                return true;
            }
            self.c_Player = None;
            self.c_IsPlaying = false;
            self.c_IsBuffering = false;
            self.status("Аудиопоток прервался. Нажмите «Воспроизвести», чтобы попробовать снова");
            return true;
        }
        if self.c_IsPlaying && !state.is_buffering && state.position > self.c_SeekOnLoad {
            self.record_play();
        }
        if self.c_IsPlaying
            && !state.is_buffering
            && (state.has_ended
                || state.is_stopped
                    && self.c_Duration > 0.0
                    && state.position >= self.c_Duration - 0.22)
        {
            self.feedback("trackFinished");
            self.advance(true);
            return true;
        }
        let position = if state.is_buffering && state.position == 0.0 {
            self.c_Position
        } else {
            state.position
        };
        let has_changed = (position - self.c_Position).abs() > 0.01
            || self.c_IsBuffering != state.is_buffering
            || state.duration > 0.0 && self.c_Duration != state.duration;
        self.c_Position = position;
        self.c_IsBuffering = state.is_buffering;
        if state.duration > 0.0 {
            self.c_Duration = state.duration;
        }
        has_changed
    }

    fn record_play(&mut self) {
        if self.c_HasRecordedCurrent {
            return;
        }
        self.c_HasRecordedCurrent = true;
        self.feedback("trackStarted");
        let Some(track) = self.track().cloned() else {
            return;
        };
        self.c_Recent.retain(|recent| recent.key() != track.key());
        self.c_Recent.insert(0, track);
        self.c_Recent.truncate(RECENT_LIMIT);
        self.save_prefs();
    }

    pub fn toggle_play(&mut self) {
        if self.track().is_none() {
            if let Some(track) = self.c_ManualQueue.pop_front() {
                self.begin_manual(track);
            }
            return;
        }
        if let Some(player) = &self.c_Player {
            self.c_IsPlaying = !self.c_IsPlaying;
            if self.c_IsPlaying {
                player.play();
            } else {
                player.pause();
            }
        } else if self.c_IsBuffering || (self.c_IsHeadless && self.c_IsPlaying) {
            self.c_IsPlaying = !self.c_IsPlaying;
        } else {
            self.begin(self.c_Index, self.c_Position);
        }
    }

    pub fn set_volume(&mut self, value: f32) {
        if !value.is_finite() {
            return;
        }
        self.c_Volume = value.clamp(0.0, 1.0);
        self.c_Library.volume = Some(self.c_Volume);
        if let Some(player) = &self.c_Player {
            player.set_volume(self.c_Volume);
        }
    }

    pub fn seek(&mut self, fraction: f32) {
        if !fraction.is_finite() {
            return;
        }
        let seconds = self.c_Duration * f64::from(fraction.clamp(0.0, 1.0));
        if let Some(player) = &self.c_Player {
            player.seek(seconds);
        }
        self.c_Position = seconds;
        self.c_SeekOnLoad = seconds;
    }

    pub fn next(&mut self) {
        if self.c_Wave.as_ref().is_some_and(|wave| {
            wave.s_IsWaiting || (self.c_IsBuffering && wave.s_IsPending && !wave.s_IsArmed)
        }) {
            return;
        }
        self.feedback("skip");
        self.advance(false);
    }

    fn advance(&mut self, is_finished: bool) {
        if self.c_Wave.as_ref().is_some_and(|wave| wave.s_IsArmed) {
            self.cross_wave();
            return;
        }
        if is_finished && self.c_Repeat == ERepeat::One {
            let is_manual = self.c_IsPlayingManual;
            self.begin(self.c_Index, 0.0);
            self.c_IsPlayingManual = is_manual;
            return;
        }
        if let Some(track) = self.c_ManualQueue.pop_front() {
            self.begin_manual(track);
            return;
        }
        if self.track().is_none() {
            return;
        }
        if self.c_Index + 1 < self.c_Queue.len() {
            self.begin(self.c_Index + 1, 0.0);
        } else if self.c_Wave.is_some() {
            let last = self.c_Queue[..=self.c_Index]
                .iter()
                .rev()
                .find(|track| track.source == ESource::Yandex)
                .map(|track| track.id.clone());
            self.pause_for_wave();
            self.request_wave(last);
        } else if self.c_Repeat == ERepeat::All {
            self.begin(0, 0.0);
        } else {
            if let Some(player) = &self.c_Player {
                player.pause();
                player.seek(0.0);
            }
            self.c_Position = 0.0;
            self.c_IsPlaying = false;
        }
    }

    pub fn previous(&mut self) {
        if self.c_Position > 3.0 || self.c_Index == 0 {
            self.seek(0.0);
        } else {
            self.stop_wave();
            self.begin(self.c_Index - 1, 0.0);
        }
    }

    pub fn select_queue(&mut self, index: usize) {
        if index >= self.c_Queue.len() {
            return;
        }
        if index == self.c_Index {
            self.toggle_play();
        } else {
            self.stop_wave();
            self.begin(index, 0.0);
        }
    }

    pub fn enqueue(&mut self, track: STrack) {
        self.queue_art(std::slice::from_ref(&track));
        self.c_ManualQueue.push_back(track);
        self.set_side(ESide::Queue);
        self.status("Добавлено в очередь");
    }

    pub fn play_next(&mut self, track: STrack) {
        self.queue_art(std::slice::from_ref(&track));
        self.c_ManualQueue.push_front(track);
        self.set_side(ESide::Queue);
        self.status("Трек будет играть следующим");
    }

    pub fn select_manual(&mut self, index: usize) {
        if let Some(track) = self.c_ManualQueue.remove(index) {
            self.begin_manual(track);
        }
    }

    fn begin_manual(&mut self, track: STrack) {
        let position = if self.c_Queue.is_empty() {
            0
        } else {
            self.c_Index + 1
        };
        self.c_Queue.insert(position, track);
        self.begin(position, 0.0);
        self.c_IsPlayingManual = true;
    }

    pub fn remove_queued(&mut self, index: usize) {
        self.c_ManualQueue.remove(index);
    }

    pub fn switch_repeat(&mut self) {
        self.c_Repeat = match self.c_Repeat {
            ERepeat::Off => ERepeat::All,
            ERepeat::All => ERepeat::One,
            ERepeat::One => ERepeat::Off,
        };
    }

    pub fn set_side(&mut self, side: ESide) {
        self.c_Side = side;
        if side == ESide::Lyrics && self.c_Lyrics.is_none() && !self.c_AreLyricsPending {
            self.request_lyrics();
        }
    }

    pub fn request_lyrics(&mut self) {
        let Some(track) = self.track().cloned() else {
            return;
        };
        if self.c_AreLyricsPending {
            return;
        }
        self.c_LyricsRequest += 1;
        self.c_LyricsError = None;
        self.c_AreLyricsPending = !self.c_IsHeadless;
        if !self.c_IsHeadless {
            self.c_Backend.lyrics(self.c_LyricsRequest, track);
        }
    }

    pub fn is_personal_wave_playing(&self) -> bool {
        self.c_Wave
            .as_ref()
            .is_some_and(|wave| wave.s_Station == EWaveStation::Personal)
    }

    pub fn is_personal_wave_loading(&self) -> bool {
        self.c_Wave
            .as_ref()
            .is_some_and(|wave| wave.s_Station == EWaveStation::Personal && wave.s_IsPending)
    }

    pub fn toggle_personal_wave(&mut self) {
        if self.is_personal_wave_loading() {
            return;
        }
        if self.is_personal_wave_playing() {
            self.toggle_play();
        } else {
            self.start_wave(false);
        }
    }

    pub fn is_wave_armed(&self) -> bool {
        self.c_Wave.as_ref().is_some_and(|wave| wave.s_IsArmed)
    }

    pub fn start_wave(&mut self, by_track: bool) {
        if by_track && self.is_wave_armed() {
            let is_waiting = self.c_Wave.as_ref().is_some_and(|wave| wave.s_IsWaiting);
            self.stop_wave();
            if is_waiting {
                self.advance(false);
            }
            return;
        }
        if self.c_Account.is_none() {
            self.go(EPage::Settings);
            self.status("Войдите в Яндекс Музыку, чтобы включить Мою волну");
            return;
        }
        let station = if by_track {
            let Some(track) = self.track().filter(|song| song.source == ESource::Yandex) else {
                self.status("Волна по треку доступна для Яндекс Музыки");
                return;
            };
            EWaveStation::Track(track.id.clone())
        } else {
            EWaveStation::Personal
        };
        self.stop_wave();
        self.c_Wave = Some(SWave {
            s_Station: station,
            s_Batch: String::new(),
            s_Ready: None,
            s_IsArmed: by_track,
            s_IsWaiting: false,
            s_IsPending: false,
            s_Seen: HashSet::new(),
        });
        self.request_wave(None);
    }

    fn request_wave(&mut self, last: Option<String>) {
        let Some(wave) = self.c_Wave.as_mut() else {
            return;
        };
        if wave.s_IsPending {
            return;
        }
        wave.s_IsPending = true;
        self.c_WaveRequest += 1;
        let request = self.c_WaveRequest;
        let station = wave.s_Station.clone();
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_Backend
            .send(move || EEvent::Wave(request, yandex.wave(&station, last.as_deref())));
    }

    pub(super) fn receive_wave(&mut self, result: anyhow::Result<SWaveBatch>) {
        let Some(wave) = self.c_Wave.as_mut() else {
            return;
        };
        wave.s_IsPending = false;
        let is_waiting = wave.s_IsWaiting;
        let playing_station = !wave.s_Batch.is_empty();
        let batch = result.and_then(|mut batch| {
            batch.s_Tracks.retain(|track| {
                !matches!(&wave.s_Station, EWaveStation::Track(seed) if &track.id == seed)
                    && wave.s_Seen.insert(track.key())
            });
            anyhow::ensure!(
                !batch.s_Tracks.is_empty(),
                "Яндекс Музыка не вернула новые треки"
            );
            Ok(batch)
        });
        match batch {
            Ok(batch) if wave.s_IsArmed && !is_waiting => wave.s_Ready = Some(batch),
            Ok(batch) => self.play_batch(batch),
            Err(error) => {
                self.stop_wave();
                if is_waiting && !playing_station {
                    self.advance(false);
                }
                self.status(format!("Моя волна: {error}"));
            }
        }
    }

    fn cross_wave(&mut self) {
        let Some(wave) = self.c_Wave.as_mut() else {
            return;
        };
        if let Some(batch) = wave.s_Ready.take() {
            self.play_batch(batch);
        } else {
            wave.s_IsWaiting = true;
            self.pause_for_wave();
        }
    }

    fn pause_for_wave(&mut self) {
        if let Some(player) = self.c_Player.take() {
            player.pause();
        }
        self.c_PlayerRequest += 1;
        self.c_Prefetch.c_Waiting = None;
        self.c_IsPlaying = false;
        self.c_IsBuffering = true;
    }

    fn play_batch(&mut self, batch: SWaveBatch) {
        if let Some(wave) = self.c_Wave.as_mut() {
            wave.s_Batch = batch.s_Id;
            wave.s_IsArmed = false;
            wave.s_IsWaiting = false;
        }
        self.c_Queue = batch.s_Tracks;
        self.c_QueueTitle = Some("Моя волна".into());
        self.begin(0, 0.0);
    }

    pub(super) fn stop_wave(&mut self) {
        if self.c_Wave.take().is_some() {
            self.c_WaveRequest += 1;
            self.c_IsBuffering = false;
        }
    }

    fn feedback(&self, event: &'static str) {
        if self.c_IsPlayingManual {
            return;
        }
        let Some(wave) = self
            .c_Wave
            .as_ref()
            .filter(|wave| !wave.s_IsArmed && !wave.s_Batch.is_empty())
        else {
            return;
        };
        let yandex = self.c_Backend.c_Yandex.clone();
        let station = wave.s_Station.clone();
        let batch = wave.s_Batch.clone();
        let Some(track) = self.track().cloned() else {
            return;
        };
        let position = self.c_Position;
        let request = self.c_WaveRequest;
        self.c_Backend.send(move || {
            EEvent::WaveFeedback(
                request,
                yandex.wave_feedback(&station, event, &batch, Some(&track), position),
            )
        });
    }
}

fn make_player(
    url: &Url,
    volume: f32,
    is_fast: bool,
    mime: Option<&str>,
) -> anyhow::Result<CPlayback> {
    match mime {
        Some(mime) => CPlayback::with_mime(url, volume, is_fast, Some(mime)),
        None => CPlayback::new(url, volume, is_fast),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn готовит_два_трека_в_порядке_ручной_и_основной_очереди() {
        let mut glow = CGlow::default();
        let track = |id: &str| STrack {
            id: id.into(),
            ..Default::default()
        };
        glow.play_queue(vec![track("current"), track("second"), track("third")], 0);
        glow.play_next(track("manual"));
        assert_eq!(
            glow.upcoming_tracks()
                .iter()
                .map(|track| track.id.as_str())
                .collect::<Vec<_>>(),
            ["manual", "second"]
        );
    }

    #[test]
    fn повторяет_сетевой_поток_один_раз_с_текущей_позиции() {
        let mut glow = CGlow::default();
        glow.play_queue(
            vec![STrack {
                id: "42".into(),
                ..Default::default()
            }],
            0,
        );
        glow.c_Position = 12.0;
        assert!(glow.retry_stream());
        assert_eq!(glow.c_SeekOnLoad, 12.0);
        assert!(!glow.retry_stream());
    }

    #[test]
    fn сохраняет_ошибку_загрузки_оригинала() {
        let mut glow = CGlow::default();
        let track = STrack {
            id: "13905".into(),
            ..Default::default()
        };
        let original = Url::parse("https://example.com/original.mp3").unwrap();
        let missing = Url::parse("file:///__glow_test__/missing.mp3").unwrap();
        glow.c_Account = Some(SYandexAccount {
            uid: "42".into(),
            login: "listener".into(),
        });
        glow.c_Originals.insert(track.id.clone(), original);
        glow.play_queue(vec![track.clone()], 0);
        assert!(glow.original_for(&track).is_some());

        glow.receive_stream(
            Ok(crate::backend::SStream {
                s_Standard: missing,
                s_Original: Some(Err(anyhow::anyhow!("Оригинал недоступен"))),
            }),
            None,
        );

        assert!(glow.has_original_failed(&track));
        assert!(glow.original_for(&track).is_none());
        assert!(!glow.is_playing_original(&track));
    }

    #[test]
    fn ручная_очередь_возвращает_к_исходной_подборке() {
        let mut glow = CGlow::default();
        let example = |id: &str| STrack {
            id: id.into(),
            source: ESource::Local,
            ..Default::default()
        };
        let original = example("catalog-next").key();
        glow.play_queue(vec![example("catalog-current"), example("catalog-next")], 0);
        let appended = example("manual-later");
        let next = example("manual-next");
        glow.enqueue(appended.clone());
        glow.play_next(next.clone());

        glow.next();
        assert_eq!(glow.track().unwrap().key(), next.key());
        glow.next();
        assert_eq!(glow.track().unwrap().key(), appended.key());
        glow.next();
        assert_eq!(glow.track().unwrap().key(), original);
        assert!(glow.c_ManualQueue.is_empty());
    }
}
