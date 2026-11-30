use crate::{
    contracts::*,
    credentials::read_credentials,
    http_client::{CHttpClient, SHttpStatus},
    library::{CLibrary, EQuality},
    yandex::{CYandex, SDeviceCode, SYandexAccount, SYandexConfig, SYandexPlaylist},
    youtube,
};
use anyhow::{Context, Result};
use rune::Waker;
use std::{
    path::PathBuf,
    sync::{
        Arc,
        atomic::{AtomicBool, Ordering},
        mpsc,
    },
    thread,
};
use url::Url;

#[cfg(target_os = "macos")]
const OAUTH_DEVICE_NAME: &str = "Glow (Mac)";
#[cfg(target_os = "windows")]
const OAUTH_DEVICE_NAME: &str = "Glow (Windows)";

pub enum EEvent {
    UpdateChecked(Result<Option<crate::state::update::SRelease>>),
    UpdateDownloaded(Result<crate::state::update::SDownloadedUpdate>),
    Search(u64, ESource, Result<Vec<STrack>>),
    SearchArtists(u64, ESource, Result<Vec<SArtistSearchResult>>),
    Playback(u64, Result<SStream>),
    Preloaded(u64, Result<SStream>),
    Originals(Result<std::collections::HashMap<String, Url>>),
    Lyrics(u64, Result<Option<SLyrics>>),
    Artwork(String, Result<Vec<u8>>),
    Wave(u64, Result<SWaveBatch>),
    WaveFeedback(u64, Result<()>),
    Album(u64, Result<SAlbum>),
    Artist(u64, Result<Box<SArtistProfile>>),
    ArtistPage(u64, Result<SArtistTracks>),
    Account(u64, Result<Option<(String, SYandexAccount)>>),
    DeviceCode(u64, Result<SDeviceCode>),
    Likes(u64, Result<Vec<STrack>>),
    Playlists(u64, Result<Vec<SYandexPlaylist>>),
    PlaylistTracks(u64, u64, Result<Vec<STrack>>),
    Download(STrack, Result<()>),
    Like(u64, STrack, bool, Result<()>),
}

pub struct SStream {
    pub s_Standard: Url,
    pub s_Original: Option<Result<crate::originals::SOriginalAudio>>,
}

pub enum EStreamTarget {
    Current(u64),
    Retry(u64),
    Upcoming(u64),
}

pub struct CBackend {
    pub c_Yandex: CYandex,
    pub c_Storage: Option<CLibrary>,
    c_Sender: mpsc::Sender<EEvent>,
    c_Waker: Option<Waker>,
}

impl CBackend {
    pub fn new(
        sender: mpsc::Sender<EEvent>,
        storage: Option<CLibrary>,
        config: SYandexConfig,
    ) -> Self {
        Self {
            c_Yandex: CYandex {
                c_Config: config,
                c_Token: None,
                c_Http: CHttpClient::default(),
            },
            c_Storage: storage,
            c_Sender: sender,
            c_Waker: None,
        }
    }

    pub fn set_waker(&mut self, waker: Waker) {
        self.c_Waker = Some(waker);
    }

    pub fn send(&self, operation: impl FnOnce() -> EEvent + Send + 'static) {
        let sender = self.c_Sender.clone();
        let waker = self.c_Waker.clone();
        thread::spawn(move || {
            if sender.send(operation()).is_ok()
                && let Some(waker) = waker
            {
                waker();
            }
        });
    }

    pub fn account(&self, request: u64, token: Option<String>) {
        let yandex = self.c_Yandex.clone();
        self.send(move || EEvent::Account(request, authenticate(yandex, token)));
    }

    pub fn device_code(&self, request: u64) {
        let yandex = self.c_Yandex.clone();
        self.send(move || EEvent::DeviceCode(request, yandex.device_code_for(OAUTH_DEVICE_NAME)));
    }

    pub fn wait_for_device(&self, request: u64, code: SDeviceCode, cancelled: Arc<AtomicBool>) {
        let yandex = self.c_Yandex.clone();
        self.send(move || {
            let result = yandex
                .poll_device(&code, || cancelled.load(Ordering::Relaxed))
                .and_then(|token| authenticate(yandex, Some(token)));
            EEvent::Account(request, result)
        });
    }

    pub fn search(&self, request: u64, text: String) {
        let yandex = self.c_Yandex.clone();
        let yandex_query = text.clone();
        self.send(move || {
            EEvent::Search(request, ESource::Yandex, yandex.search(&yandex_query, 0))
        });
        let yandex = self.c_Yandex.clone();
        let yandex_query = text.clone();
        self.send(move || {
            EEvent::SearchArtists(
                request,
                ESource::Yandex,
                yandex.search_artists(&yandex_query),
            )
        });
        let http = self.c_Yandex.c_Http.clone();
        let youtube_query = text.clone();
        self.send(move || {
            EEvent::Search(
                request,
                ESource::YouTube,
                youtube::search(&http, &youtube_query),
            )
        });
        let http = self.c_Yandex.c_Http.clone();
        self.send(move || {
            EEvent::SearchArtists(
                request,
                ESource::YouTube,
                youtube::search_artists(&http, &text),
            )
        });
    }

    pub fn stream(
        &self,
        target: EStreamTarget,
        track: STrack,
        quality: EQuality,
        original: Option<Url>,
    ) {
        let yandex = self.c_Yandex.clone();
        let storage = self.c_Storage.clone();
        self.send(move || {
            let should_refresh = matches!(target, EStreamTarget::Retry(_));
            let resolved = resolve(&yandex, storage.as_ref(), &track, quality, should_refresh).map(
                |standard| {
                    let original = original.filter(|_| {
                        track.source == ESource::Yandex
                            && yandex.c_Token.is_some()
                            && standard.scheme() == "https"
                    });
                    SStream {
                        s_Standard: standard,
                        s_Original: original
                            .map(|url| crate::originals::prepare_audio(&yandex.c_Http, &url)),
                    }
                },
            );
            match target {
                EStreamTarget::Current(request) | EStreamTarget::Retry(request) => {
                    EEvent::Playback(request, resolved)
                }
                EStreamTarget::Upcoming(request) => EEvent::Preloaded(request, resolved),
            }
        });
    }

    pub fn fetch_originals(&self) {
        let http = self.c_Yandex.c_Http.clone();
        self.send(move || EEvent::Originals(crate::originals::fetch(&http)));
    }

    pub fn download(&self, track: STrack, quality: EQuality) {
        let yandex = self.c_Yandex.clone();
        let storage = self.c_Storage.clone();
        self.send(move || {
            let result = (|| {
                let storage = storage.as_ref().context("Локальная медиатека недоступна")?;
                let url = resolve(&yandex, Some(storage), &track, quality, false)?;
                storage.download(&track, &url, &yandex.c_Http)
            })();
            EEvent::Download(track, result)
        });
    }

    pub fn lyrics(&self, request: u64, track: STrack) {
        let yandex = self.c_Yandex.clone();
        self.send(move || EEvent::Lyrics(request, lyrics(&yandex, &track)));
    }

    pub fn art(&self, address: String) {
        let storage = self.c_Storage.clone();
        let http = self.c_Yandex.c_Http.clone();
        self.send(move || {
            let result = artwork(&http, storage.as_ref(), &address);
            EEvent::Artwork(address, result)
        });
    }
}

fn authenticate(
    mut yandex: CYandex,
    provided: Option<String>,
) -> Result<Option<(String, SYandexAccount)>> {
    let stored = match provided {
        Some(token) => Some(token),
        None => read_credentials()?,
    };
    let Some(token) = stored else {
        return Ok(None);
    };
    yandex.c_Token = Some(token.clone());
    let account = yandex.account()?;
    Ok(Some((token, account)))
}

fn resolve(
    yandex: &CYandex,
    storage: Option<&CLibrary>,
    track: &STrack,
    quality: EQuality,
    should_refresh: bool,
) -> Result<Url> {
    if let Some(path) = storage
        .map(|storage| storage.file(track))
        .filter(|path| path.is_file())
    {
        return Url::from_file_path(path)
            .map_err(|_| anyhow::anyhow!("Не удалось открыть загруженный файл"));
    }
    match track.source {
        ESource::Yandex => yandex.stream(&track.id, quality),
        ESource::YouTube => youtube::stream(&track.id, should_refresh),
        ESource::Local => {
            let path = PathBuf::from(&track.id);
            anyhow::ensure!(path.is_file(), "Аудиофайл недоступен");
            Url::from_file_path(path).map_err(|_| anyhow::anyhow!("Некорректный путь к аудиофайлу"))
        }
    }
}

fn lyrics(yandex: &CYandex, track: &STrack) -> Result<Option<SLyrics>> {
    if track.source == ESource::Yandex {
        match yandex.lyrics(&track.id) {
            Ok(Some(lyrics)) => return Ok(Some(lyrics)),
            Err(error) => eprintln!("Источник текста Яндекс Музыки: {error:#}"),
            Ok(None) => {}
        }
    }
    let duration = track.duration.round();
    let measured = (1.0..=3600.0).contains(&duration).then_some(duration);
    if let Some(duration) = measured {
        let timed = lrclib(&yandex.c_Http, track, Some(duration))?;
        if timed.is_some() {
            return Ok(timed);
        }
    }
    lrclib(&yandex.c_Http, track, None)
}

fn lrclib(http: &CHttpClient, track: &STrack, duration: Option<f64>) -> Result<Option<SLyrics>> {
    if track.title.trim().is_empty() || track.artist.trim().is_empty() {
        return Ok(None);
    }
    let mut url = Url::parse("https://lrclib.net/api/get")?;
    let mut query = url.query_pairs_mut();
    query
        .append_pair("track_name", &track.title)
        .append_pair("artist_name", &track.artist);
    if let Some(album) = track
        .album_title
        .as_deref()
        .filter(|name| !name.trim().is_empty())
    {
        query.append_pair("album_name", album);
    }
    if let Some(duration) = duration {
        query.append_pair("duration", &duration.to_string());
    }
    drop(query);
    let reply = match http.get(&url) {
        Ok(response) => CHttpClient::json(response)?,
        Err(error)
            if error
                .downcast_ref::<SHttpStatus>()
                .is_some_and(|status| status.0 == 404) =>
        {
            return Ok(None);
        }
        Err(error) => return Err(error.context("LRCLIB недоступен")),
    };
    Ok(["syncedLyrics", "plainLyrics"]
        .into_iter()
        .filter_map(|key| reply[key].as_str())
        .map(parse_lyrics)
        .find(|lyrics| !lyrics.lines.is_empty()))
}

fn artwork(http: &CHttpClient, storage: Option<&CLibrary>, address: &str) -> Result<Vec<u8>> {
    if let Some(bytes) = storage.and_then(|storage| storage.cached_artwork(address)) {
        return Ok(bytes);
    }
    let url = https_url(address).context("Некорректная ссылка на обложку")?;
    let bytes = CHttpClient::bytes(http.get(&url)?)?;
    if let Some(storage) = storage
        && let Err(error) = storage.store_artwork(address, &bytes)
    {
        eprintln!("Не удалось сохранить обложку: {error}");
    }
    Ok(bytes)
}
