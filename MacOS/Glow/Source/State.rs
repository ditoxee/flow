#[cfg(target_os = "macos")]
use crate::audio_meter::CAudioMeter;
use crate::{
    backend::{CBackend, EEvent},
    contracts::*,
    library::{self, CLibrary, SLibrary},
    playback::CPlayback,
    yandex::{SYandexAccount, SYandexConfig, SYandexPlaylist},
    youtube,
};
use rune::{FileDialogOptions, Image, ImageCache, Key, KeyEvent, TextEdit, Tx, Waker};
use std::{
    collections::{BTreeMap, HashMap, HashSet, VecDeque},
    path::PathBuf,
    sync::{Arc, atomic::AtomicBool, mpsc},
};
use url::Url;

// Ограничивает число одновременных запросов, когда открывается большая медиатека.
const ARTWORK_CONCURRENCY: usize = 6;

#[path = "Auth.rs"]
mod auth;
#[path = "Favorites.rs"]
mod favorites;
#[path = "Navigation.rs"]
mod navigation;
#[path = "Player.rs"]
mod player;
#[path = "Playlists.rs"]
mod playlists;
#[path = "Update.rs"]
pub(crate) mod update;

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum EPage {
    Home,
    Search,
    SearchTracks(ESource),
    Library,
    Playlists,
    Favorites,
    Recents,
    Albums,
    Artists,
    Settings,
    YandexPlaylist(u64),
    Playlist(String),
    Album,
    Artist,
    Track,
    Downloads,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum ESide {
    Queue,
    Lyrics,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum ERepeat {
    Off,
    All,
    One,
}

#[derive(Default)]
pub enum ESearchArtists {
    #[default]
    Idle,
    Pending,
    Found(Vec<SArtistSearchResult>),
    Failed(String),
}

impl ESearchArtists {
    pub fn artists(&self) -> &[SArtistSearchResult] {
        match self {
            Self::Found(artists) => artists,
            _ => &[],
        }
    }
}

pub struct SWave {
    s_Station: EWaveStation,
    s_Batch: String,
    s_Ready: Option<SWaveBatch>,
    s_IsArmed: bool,
    s_IsWaiting: bool,
    s_IsPending: bool,
    s_Seen: HashSet<String>,
}

pub struct CGlow {
    c_Updater: update::CUpdater,
    pub c_Page: EPage,
    pub c_Side: ESide,
    pub c_IsSideHidden: bool,
    pub c_Position: f64,
    pub c_Duration: f64,
    pub c_Volume: f32,
    pub c_IsPlaying: bool,
    pub c_IsBuffering: bool,
    pub c_Phase: f32,
    pub c_AudioLevel: f32,
    pub c_IsReducedMotion: bool,
    pub c_Queue: Vec<STrack>,
    c_QueueTitle: Option<String>,
    pub c_Index: usize,
    pub c_ManualQueue: VecDeque<STrack>,
    c_IsPlayingManual: bool,
    c_HasRecordedCurrent: bool,
    pub c_IsShuffle: bool,
    pub c_Repeat: ERepeat,
    pub c_Library: SLibrary,
    pub c_Lists: BTreeMap<String, Vec<STrack>>,
    pub c_Playlists: Vec<SYandexPlaylist>,
    pub c_ArePlaylistsPending: bool,
    pub c_PlaylistsError: Option<String>,
    pub c_PlaylistTracks: BTreeMap<u64, Vec<STrack>>,
    pub c_PlaylistErrors: HashMap<u64, String>,
    c_PendingPlaylists: HashSet<u64>,
    pub c_Recent: Vec<STrack>,
    pub c_Search: TextEdit,
    pub c_Token: TextEdit,
    pub c_ListName: TextEdit,
    pub c_Results: [Vec<STrack>; 2],
    pub c_SearchErrors: [Option<String>; 2],
    pub c_SearchPending: [bool; 2],
    pub c_ArtistSearch: [ESearchArtists; 2],
    pub c_Account: Option<SYandexAccount>,
    pub c_IsSigningIn: bool,
    pub c_LoginCode: Option<(String, Url)>,
    pub c_LoginError: Option<String>,
    pub c_FavoriteSource: Option<ESource>,
    pub c_FavoriteRows: Arc<[STrack]>,
    pub c_FavoritesVersion: u64,
    pub c_AreLikesPending: bool,
    pub c_LikesError: Option<String>,
    pub c_Album: Option<SAlbum>,
    pub c_Artist: Option<Box<SArtistProfile>>,
    pub c_Lyrics: Option<SLyrics>,
    pub c_LyricsError: Option<String>,
    pub c_AreLyricsPending: bool,
    pub c_IsDetailPending: bool,
    pub c_DetailTitle: String,
    pub c_DetailError: Option<String>,
    pub c_Status: Option<String>,
    pub c_IsTrackMenuOpen: bool,
    pub c_MenuAnchor: Option<(String, Option<[f32; 2]>)>,
    pub c_MenuTrack: Option<STrack>,
    pub c_IsListFormOpen: bool,
    pub c_IsChoosingList: bool,
    pub c_Images: HashMap<String, Image>,
    c_ArtRequested: HashSet<String>,
    c_ArtQueue: VecDeque<String>,
    c_ArtInFlight: usize,
    c_Cache: Option<ImageCache>,
    c_Receiver: mpsc::Receiver<EEvent>,
    c_Backend: CBackend,
    c_AuthRequest: u64,
    c_CancelLogin: Arc<AtomicBool>,
    c_LikedKeys: HashSet<String>,
    c_LikeRequests: HashSet<String>,
    c_Player: Option<CPlayback>,
    #[cfg(target_os = "macos")]
    c_Meter: CAudioMeter,
    c_Originals: HashMap<String, Url>,
    c_OriginalFailures: HashSet<String>,
    c_OriginalFallback: Option<Url>,
    c_OriginalAudio: Option<tempfile::NamedTempFile>,
    pub c_AreOriginalsDisabled: bool,
    c_PlayerRequest: u64,
    c_Prefetch: player::CPrefetch,
    c_HasRetriedStream: bool,
    c_IsNetworkPlayback: bool,
    c_DetailRequest: u64,
    c_SearchRequest: u64,
    c_LyricsRequest: u64,
    c_WaveRequest: u64,
    c_SeekOnLoad: f64,
    c_Wave: Option<SWave>,
    c_Back: Vec<EPage>,
    c_Forward: Vec<EPage>,
    c_StatusTime: f64,
    c_LastFrame: f64,
    c_IsHeadless: bool,
    c_UserFile: Option<PathBuf>,
}

#[derive(serde::Deserialize, serde::Serialize, Default)]
#[serde(default)]
struct SLocalPrefs {
    s_Lists: BTreeMap<String, Vec<STrack>>,
    s_Recent: Vec<STrack>,
    s_IsSideHidden: bool,
    s_AreOriginalsDisabled: bool,
}

impl SLocalPrefs {
    fn remove_examples(&mut self, library: &mut SLibrary) {
        self.s_Recent.retain(is_real_track);
        for tracks in self.s_Lists.values_mut() {
            tracks.retain(is_real_track);
        }
        library.likes.retain(is_real_track);
        library.local.retain(is_real_track);
        library.downloads.retain(is_real_track);
    }
}

fn is_real_track(track: &STrack) -> bool {
    track.source != ESource::Local
        || !matches!(
            track.id.strip_prefix("glow-sample-"),
            Some("0" | "1" | "2" | "3" | "4" | "5" | "6" | "7" | "8")
        )
}

impl Default for CGlow {
    fn default() -> Self {
        let (sender, receiver) = mpsc::channel();
        let is_headless = cfg!(test)
            || std::env::args()
                .any(|arg| matches!(arg.as_str(), "--snap" | "--tree" | "--video" | "--script"));
        let storage = (!is_headless)
            .then(|| CLibrary::for_application("Glow", "dev.glow.music"))
            .transpose()
            .unwrap_or_else(|error| {
                eprintln!("Медиатека Glow недоступна: {error}");
                None
            });
        let mut library = storage
            .as_ref()
            .and_then(|storage| {
                storage
                    .load()
                    .map_err(|error| eprintln!("Не удалось прочитать медиатеку Glow: {error}"))
                    .ok()
            })
            .unwrap_or_default();
        let prefs_path = (!is_headless)
            .then(|| CLibrary::application_directory("Glow"))
            .flatten()
            .map(|path| path.join("Collections.json"));
        let mut prefs: SLocalPrefs = prefs_path
            .as_ref()
            .and_then(|path| std::fs::read(path).ok())
            .and_then(|bytes| serde_json::from_slice::<SLocalPrefs>(&bytes).ok())
            .unwrap_or_default();
        let default_config = prefs_path
            .as_ref()
            .map(|path| path.with_file_name("Yandex.properties"));
        // Общая конфигурация OAuth находится в пользовательском каталоге старого клиента.
        let legacy_config = (!is_headless)
            .then(|| CLibrary::application_directory("YClient"))
            .flatten()
            .map(|path| path.join("Yandex.properties"));
        let config = SYandexConfig::from_files(default_config.into_iter().chain(legacy_config));
        let volume = library.volume.unwrap_or(0.72);
        prefs.remove_examples(&mut library);
        Self {
            c_Updater: update::CUpdater::default(),
            c_Page: EPage::Home,
            c_Side: ESide::Queue,
            c_IsSideHidden: prefs.s_IsSideHidden,
            c_Position: 0.0,
            c_Duration: 0.0,
            c_Volume: volume,
            c_IsPlaying: false,
            c_IsBuffering: false,
            c_Phase: 0.0,
            c_AudioLevel: 0.0,
            c_IsReducedMotion: false,
            c_Queue: Vec::new(),
            c_QueueTitle: None,
            c_Index: 0,
            c_ManualQueue: VecDeque::new(),
            c_IsPlayingManual: false,
            c_HasRecordedCurrent: false,
            c_IsShuffle: false,
            c_Repeat: ERepeat::Off,
            c_Library: library,
            c_Lists: prefs.s_Lists,
            c_Playlists: Vec::new(),
            c_ArePlaylistsPending: false,
            c_PlaylistsError: None,
            c_PlaylistTracks: BTreeMap::new(),
            c_PlaylistErrors: HashMap::new(),
            c_PendingPlaylists: HashSet::new(),
            c_Recent: prefs.s_Recent,
            c_Search: TextEdit::default(),
            c_Token: TextEdit::default(),
            c_ListName: TextEdit::default(),
            c_Results: Default::default(),
            c_SearchErrors: Default::default(),
            c_SearchPending: [false; 2],
            c_ArtistSearch: Default::default(),
            c_Account: None,
            c_IsSigningIn: false,
            c_LoginCode: None,
            c_LoginError: None,
            c_FavoriteSource: None,
            c_FavoriteRows: Arc::default(),
            c_FavoritesVersion: 0,
            c_AreLikesPending: false,
            c_LikesError: None,
            c_Album: None,
            c_Artist: None,
            c_Lyrics: None,
            c_LyricsError: None,
            c_AreLyricsPending: false,
            c_IsDetailPending: false,
            c_DetailTitle: String::new(),
            c_DetailError: None,
            c_Status: None,
            c_IsTrackMenuOpen: false,
            c_MenuAnchor: None,
            c_MenuTrack: None,
            c_IsListFormOpen: false,
            c_IsChoosingList: false,
            c_Images: HashMap::new(),
            c_ArtRequested: HashSet::new(),
            c_ArtQueue: VecDeque::new(),
            c_ArtInFlight: 0,
            c_Cache: None,
            c_Receiver: receiver,
            c_Backend: CBackend::new(sender, storage, config),
            c_AuthRequest: 0,
            c_CancelLogin: Arc::default(),
            c_LikedKeys: HashSet::new(),
            c_LikeRequests: HashSet::new(),
            c_Player: None,
            #[cfg(target_os = "macos")]
            c_Meter: CAudioMeter::default(),
            c_Originals: HashMap::new(),
            c_OriginalFailures: HashSet::new(),
            c_OriginalFallback: None,
            c_OriginalAudio: None,
            c_AreOriginalsDisabled: prefs.s_AreOriginalsDisabled,
            c_PlayerRequest: 0,
            c_Prefetch: player::CPrefetch::default(),
            c_HasRetriedStream: false,
            c_IsNetworkPlayback: false,
            c_DetailRequest: 0,
            c_SearchRequest: 0,
            c_LyricsRequest: 0,
            c_WaveRequest: 0,
            c_SeekOnLoad: 0.0,
            c_Wave: None,
            c_Back: vec![],
            c_Forward: vec![],
            c_StatusTime: 0.0,
            c_LastFrame: 0.0,
            c_IsHeadless: is_headless,
            c_UserFile: prefs_path,
        }
    }
}

impl CGlow {
    pub fn setup(&mut self, waker: Waker) {
        self.c_Cache = Some(ImageCache::new(waker.clone()));
        self.c_Backend.set_waker(waker);
        self.rebuild_favorites();
        if !self.c_IsHeadless {
            self.c_Backend.account(self.c_AuthRequest, None);
            if !self.c_AreOriginalsDisabled {
                self.c_Backend.fetch_originals();
            }
            self.queue_art(&self.c_Recent.iter().take(6).cloned().collect::<Vec<_>>());
        }
    }

    pub fn track(&self) -> Option<&STrack> {
        self.c_Queue.get(self.c_Index)
    }

    pub fn poll(&mut self, clock: f64, tx: &mut Tx) -> bool {
        let elapsed = (clock - self.c_LastFrame).clamp(0.0, 0.10);
        self.c_LastFrame = clock;
        let mut has_changed = false;
        while let Ok(event) = self.c_Receiver.try_recv() {
            self.receive(event, tx);
            has_changed = true;
        }
        has_changed |= self.poll_updates(clock, tx);
        if self.c_Status.is_some() && clock >= self.c_StatusTime {
            self.c_Status = None;
            has_changed = true;
        }
        has_changed |= self.update_playback();
        self.poll_prefetch(clock, tx);
        has_changed |= self.update_meter(elapsed as f32);
        if self.c_IsPlaying && !self.c_IsReducedMotion && elapsed > 0.0 {
            self.c_Phase = (self.c_Phase + elapsed as f32) % 4096.0;
            has_changed = true;
        }
        if self.c_IsPlaying || self.c_IsBuffering || self.c_AudioLevel > 0.0 {
            tx.wake_at(clock + 1.0 / 48.0);
        }
        if self.c_Status.is_some() {
            tx.wake_at(self.c_StatusTime);
        }
        has_changed
    }

    fn receive(&mut self, event: EEvent, tx: &mut Tx) {
        match event {
            EEvent::UpdateChecked(result) => self.receive_update(result),
            EEvent::UpdateDownloaded(result) => self.receive_installer(result, tx),
            EEvent::Playback(request, result) if request == self.c_PlayerRequest => {
                self.receive_stream(result, None)
            }
            EEvent::Preloaded(request, result) => self.receive_preloaded(request, result),
            EEvent::Originals(result) => match result {
                Ok(originals) => self.c_Originals = originals,
                Err(error) => eprintln!("Каталог оригинальных версий: {error:#}"),
            },
            EEvent::Lyrics(request, result) if request == self.c_LyricsRequest => {
                self.c_AreLyricsPending = false;
                match result {
                    Ok(lyrics) => self.c_Lyrics = lyrics,
                    Err(error) => self.c_LyricsError = Some(error.to_string()),
                }
            }
            EEvent::Artwork(address, result) => {
                self.c_ArtInFlight -= 1;
                if let (Some(cache), Ok(bytes)) = (&self.c_Cache, result) {
                    self.c_Images.insert(address, cache.load(bytes));
                }
                self.load_artwork();
            }
            EEvent::Wave(request, result) if request == self.c_WaveRequest => {
                self.receive_wave(result)
            }
            EEvent::WaveFeedback(request, Err(error)) if request == self.c_WaveRequest => {
                eprintln!("Не удалось обновить Мою волну: {error}");
            }
            EEvent::Search(request, source, result) if request == self.c_SearchRequest => {
                self.receive_search(source, result)
            }
            EEvent::SearchArtists(request, source, result) if request == self.c_SearchRequest => {
                self.receive_search_artists(source, result)
            }
            EEvent::Album(request, result) if request == self.c_DetailRequest => {
                self.receive_album(result)
            }
            EEvent::Artist(request, result) if request == self.c_DetailRequest => {
                self.receive_artist(result)
            }
            EEvent::ArtistPage(request, result) if request == self.c_DetailRequest => {
                self.receive_artist_page(result)
            }
            EEvent::Account(request, result) if request == self.c_AuthRequest => {
                self.receive_account(request, result)
            }
            EEvent::DeviceCode(request, result) if request == self.c_AuthRequest => {
                self.receive_device_code(result, tx)
            }
            EEvent::Likes(request, result) if request == self.c_AuthRequest => {
                self.receive_likes(result)
            }
            EEvent::Playlists(request, result) if request == self.c_AuthRequest => {
                self.receive_playlists(result);
            }
            EEvent::PlaylistTracks(request, kind, result) if request == self.c_AuthRequest => {
                self.receive_playlist(kind, result);
            }
            EEvent::Like(request, track, is_liked, result) if request == self.c_AuthRequest => {
                self.receive_like(track, is_liked, result)
            }
            EEvent::Download(track, result) => self.receive_download(track, result),
            _ => {}
        }
    }

    pub fn status(&mut self, message: impl Into<String>) {
        self.c_Status = Some(message.into());
        self.c_StatusTime = self.c_LastFrame + 5.0;
    }

    pub fn save_library(&mut self) {
        if let Some(storage) = &self.c_Backend.c_Storage
            && let Err(error) = storage.save(&self.c_Library)
        {
            self.status(format!("Не удалось сохранить медиатеку: {error}"));
        }
    }

    pub fn save_prefs(&mut self) {
        let Some(path) = self.c_UserFile.as_ref() else {
            return;
        };
        let prefs = SLocalPrefs {
            s_Lists: self.c_Lists.clone(),
            s_Recent: self.c_Recent.clone(),
            s_IsSideHidden: self.c_IsSideHidden,
            s_AreOriginalsDisabled: self.c_AreOriginalsDisabled,
        };
        let pending = path.with_extension("pending");
        let result = (|| -> anyhow::Result<()> {
            std::fs::write(&pending, serde_json::to_vec(&prefs)?)?;
            std::fs::rename(&pending, path)?;
            Ok(())
        })();
        if let Err(error) = result {
            self.status(format!("Не удалось сохранить подборки: {error}"));
        }
    }

    pub fn has_side_content(&self) -> bool {
        self.track().is_some() || !self.c_ManualQueue.is_empty()
    }

    pub fn toggle_side_panel(&mut self) {
        self.c_IsSideHidden = !self.c_IsSideHidden;
        self.save_prefs();
    }

    pub fn toggle_queue_panel(&mut self) {
        if !self.c_IsSideHidden && self.c_Side != ESide::Queue {
            self.set_side(ESide::Queue);
        } else {
            self.toggle_side_panel();
            self.set_side(ESide::Queue);
        }
    }

    pub fn original_for(&self, track: &STrack) -> Option<&Url> {
        if self.c_AreOriginalsDisabled
            || self.c_Account.is_none()
            || track.source != ESource::Yandex
            || self.c_OriginalFailures.contains(&track.id)
        {
            return None;
        }
        self.c_Originals.get(&track.id)
    }

    pub fn is_playing_original(&self, track: &STrack) -> bool {
        self.c_OriginalFallback.is_some()
            && !self.c_IsBuffering
            && self
                .track()
                .is_some_and(|current| current.source == track.source && current.id == track.id)
    }

    pub fn has_original_failed(&self, track: &STrack) -> bool {
        !self.c_AreOriginalsDisabled
            && self.c_Account.is_some()
            && track.source == ESource::Yandex
            && self.c_OriginalFailures.contains(&track.id)
    }

    pub fn toggle_originals(&mut self) {
        self.c_AreOriginalsDisabled = !self.c_AreOriginalsDisabled;
        if !self.c_IsHeadless && !self.c_AreOriginalsDisabled && self.c_Originals.is_empty() {
            self.c_Backend.fetch_originals();
        }
        self.save_prefs();
    }

    pub fn queue_art(&mut self, tracks: &[STrack]) {
        for address in tracks.iter().filter_map(|track| track.cover.as_ref()) {
            self.request_artwork(address);
        }
    }

    pub fn request_artwork(&mut self, address: &str) {
        if !self.c_IsHeadless
            && https_url(address).is_some()
            && self.c_ArtRequested.insert(address.into())
        {
            self.c_ArtQueue.push_back(address.into());
            self.load_artwork();
        }
    }

    fn load_artwork(&mut self) {
        while self.c_ArtInFlight < ARTWORK_CONCURRENCY {
            let Some(address) = self.c_ArtQueue.pop_front() else {
                return;
            };
            self.c_ArtInFlight += 1;
            self.c_Backend.art(address);
        }
    }

    pub fn import_files(&mut self, tx: &mut Tx) {
        let options = FileDialogOptions {
            title: "Добавить музыку".into(),
            ..Default::default()
        }
        .filter("Аудиофайлы", &["mp3", "m4a", "aac", "wav", "flac", "aiff"]);
        tx.open_files(options, |state: &mut Self, result, _| match result {
            Ok(Some(paths)) => {
                let mut seen: HashSet<_> = state.c_Library.local.iter().map(STrack::key).collect();
                state.c_Library.local.extend(
                    paths
                        .iter()
                        .filter_map(|path| library::local_track(path))
                        .filter(|track| seen.insert(track.key())),
                );
                state.save_library();
                state.go(EPage::Library);
            }
            Err(error) => state.status(error.to_string()),
            Ok(None) => {}
        });
    }

    pub fn download_track(&mut self, track: STrack) {
        if track.source == ESource::Local {
            self.status("Этот трек уже хранится на устройстве");
            return;
        }
        if self
            .c_Library
            .downloads
            .iter()
            .any(|download| download.key() == track.key())
        {
            self.status("Этот трек уже загружен");
            return;
        }
        self.status("Загружаем трек…");
        self.c_Backend.download(track, self.c_Library.quality);
    }

    fn receive_download(&mut self, track: STrack, result: anyhow::Result<()>) {
        match result {
            Ok(()) => {
                self.c_Library
                    .downloads
                    .retain(|current| current.key() != track.key());
                self.c_Library.downloads.push(track);
                self.save_library();
                self.status("Трек доступен офлайн");
            }
            Err(error) => self.status(format!("Загрузки: {error}")),
        }
    }
}

pub fn keyboard(state: &mut CGlow, event: &KeyEvent, tx: &mut Tx) -> bool {
    if event.is_command('k') || event.is_command('f') {
        state.go(EPage::Search);
        tx.focus("search", false);
        return true;
    }
    if event.is_command('o') {
        state.import_files(tx);
        return true;
    }
    match &event.key {
        Key::Text(text) if text == " " && !event.mods.cmd => state.toggle_play(),
        Key::Escape if state.c_IsTrackMenuOpen => state.c_IsTrackMenuOpen = false,
        Key::Escape => state.back(),
        _ => return false,
    }
    true
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn очищает_примеры_сохраняя_личные_данные() {
        let example = STrack {
            id: "glow-sample-0".into(),
            source: ESource::Local,
            ..Default::default()
        };
        let personal = STrack {
            id: "/Music/glow-sample-0.m4a".into(),
            source: ESource::Local,
            ..Default::default()
        };
        let mut prefs = SLocalPrefs {
            s_Lists: BTreeMap::from([(
                "Мой список".into(),
                vec![example.clone(), personal.clone()],
            )]),
            s_Recent: vec![example.clone(), personal.clone()],
            ..Default::default()
        };
        let mut library = SLibrary {
            likes: vec![example, personal.clone()],
            ..Default::default()
        };
        prefs.remove_examples(&mut library);
        assert_eq!(prefs.s_Recent.len(), 1);
        assert_eq!(prefs.s_Lists["Мой список"][0].id, personal.id);
        assert_eq!(library.likes[0].id, personal.id);
        assert!(CGlow::default().track().is_none());
    }
}
