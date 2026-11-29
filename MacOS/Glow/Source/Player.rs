use super::*;

// Храним историю компактной, чтобы она целиком открывалась без ожидания сети.
const RECENT_LIMIT: usize = 100;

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
            let original = self.original_for(&track).cloned();
            self.c_Backend.stream(
                self.c_PlayerRequest,
                track,
                self.c_Library.quality,
                original,
            );
        }
    }

    pub(super) fn receive_stream(&mut self, result: anyhow::Result<crate::backend::SStream>) {
        let result = result.and_then(|stream| {
            match stream.s_Original.transpose() {
                Ok(Some(original)) if !self.c_AreOriginalsDisabled => {
                    if self.try_original(original) {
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
            self.open_stream(&stream.s_Standard)
        });
        if let Err(error) = result {
            self.c_IsPlaying = false;
            self.c_IsBuffering = false;
            self.status(format!("Не удалось воспроизвести трек: {error}"));
        }
    }

    fn try_original(&mut self, original: tempfile::NamedTempFile) -> bool {
        let opened = Url::from_file_path(original.path())
            .map_err(|()| anyhow::anyhow!("Некорректный путь оригинальной версии"))
            .and_then(|url| self.open_stream(&url));
        if let Err(error) = opened {
            eprintln!("Оригинальная версия трека: {error}");
            self.mark_original_unavailable();
            return false;
        }
        self.c_OriginalAudio = Some(original);
        true
    }

    fn open_stream(&mut self, url: &Url) -> anyhow::Result<()> {
        let is_fast = self
            .track()
            .is_some_and(|track| track.source == ESource::YouTube);
        let player = CPlayback::new(url, self.c_Volume, is_fast);
        let player = player?;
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
        self.feedback("trackStarted");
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
        let restored = self.open_stream(&standard);
        self.c_OriginalAudio = None;
        match restored {
            Ok(()) => true,
            Err(error) => {
                eprintln!("Не удалось переключиться на поток сервиса: {error}");
                false
            }
        }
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
            if self.restore_standard_stream() {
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
        let has_changed = (state.position - self.c_Position).abs() > 0.01
            || self.c_IsBuffering != state.is_buffering
            || state.duration > 0.0 && self.c_Duration != state.duration;
        self.c_Position = state.position;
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

#[cfg(test)]
mod tests {
    use super::*;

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

        glow.receive_stream(Ok(crate::backend::SStream {
            s_Standard: missing,
            s_Original: Some(Err(anyhow::anyhow!("Оригинал недоступен"))),
        }));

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
