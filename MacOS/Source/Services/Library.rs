use crate::{
    contracts::{ESource, STrack, https_url},
    http_client::CHttpClient,
};
use anyhow::{Result, ensure};
use md5::{Digest, Md5};
use serde::{Deserialize, Serialize};
use std::{
    collections::BTreeMap,
    env,
    fs::{self, OpenOptions},
    io::{self, BufReader, Read, Write},
    path::{Path, PathBuf},
};
use url::Url;

const ARTWORK_CACHE_LIMIT: u64 = 96 * 1024 * 1024;
const ARTWORK_FILE_LIMIT: u64 = 4 * 1024 * 1024;
const FILE_LIMIT: u64 = 150 * 1024 * 1024;
const LOCAL_EXTENSION: &[&str] = &["mp3", "m4a", "aac", "wav", "aiff", "flac", "alac", "caf"];

#[derive(Clone, Copy, Debug, Default, Deserialize, Eq, PartialEq, Serialize)]
pub enum ETheme {
    #[default]
    System,
    Light,
    Dark,
}

#[derive(Clone, Copy, Debug, Default, Deserialize, Eq, PartialEq, Serialize)]
pub enum EQuality {
    Low,
    Standard,
    #[default]
    High,
}

impl EQuality {
    pub fn bitrate(self) -> u64 {
        match self {
            Self::Low => 128,
            Self::Standard => 192,
            Self::High => 320,
        }
    }
}

#[derive(Clone, Debug, Default, Deserialize, Serialize)]
#[serde(default)]
pub struct SLibrary {
    pub likes: Vec<STrack>,
    pub downloads: Vec<STrack>,
    pub local: Vec<STrack>,
    pub theme: ETheme,
    pub quality: EQuality,
    pub config: Option<PathBuf>,
    pub is_accent_enabled: bool,
    pub is_liberty_enabled: bool,
    pub is_motion_disabled: bool,
    pub volume: Option<f32>,
    pub wave_batch: String,
    pub wave_queue: Vec<STrack>,
    pub yandex_uid: Option<String>,
    pub yandex_likes: Vec<STrack>,
    pub lyrics: BTreeMap<String, String>,
}

#[derive(Clone)]
pub struct CLibrary {
    c_Root: PathBuf,
    c_Artwork: PathBuf,
}

impl CLibrary {
    pub fn new() -> Result<Self> {
        Self::for_application("YClient", "dev.yclient.macos")
    }

    /// Создаёт отдельные каталоги медиатеки и обложек для приложения.
    pub fn for_application(name: &str, identifier: &str) -> Result<Self> {
        let root = Self::application_directory(name)
            .ok_or_else(|| anyhow::anyhow!("Каталог настроек приложения недоступен"))?;
        #[cfg(target_os = "macos")]
        let cache = env::var_os("HOME").map(|home| PathBuf::from(home).join("Library/Caches"));
        #[cfg(target_os = "windows")]
        let cache = env::var_os("LOCALAPPDATA").map(PathBuf::from);
        let artwork = cache
            .ok_or_else(|| anyhow::anyhow!("Каталог кэша приложения недоступен"))?
            .join(identifier)
            .join("Artwork");
        fs::create_dir_all(root.join("Downloads"))?;
        Ok(Self {
            c_Root: root,
            c_Artwork: artwork,
        })
    }

    /// Возвращает каталог пользовательских настроек для указанного приложения.
    pub fn application_directory(name: &str) -> Option<PathBuf> {
        #[cfg(target_os = "macos")]
        let settings =
            env::var_os("HOME").map(|home| PathBuf::from(home).join("Library/Application Support"));
        #[cfg(target_os = "windows")]
        let settings = env::var_os("APPDATA").map(PathBuf::from);
        settings.map(|path| path.join(name))
    }

    pub fn load(&self) -> Result<SLibrary> {
        match fs::read(self.c_Root.join("Library.json")) {
            Ok(bytes) => Ok(serde_json::from_slice(&bytes)?),
            Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(SLibrary::default()),
            Err(error) => Err(error.into()),
        }
    }

    pub fn save(&self, library: &SLibrary) -> Result<()> {
        let path = self.c_Root.join("Library.json");
        let pending = self.c_Root.join("Library.pending");
        let mut file = fs::File::create(&pending)?;
        serde_json::to_writer(&mut file, library)?;
        file.sync_all()?;
        fs::rename(pending, path)?;
        Ok(())
    }

    fn artwork_file(&self, address: &str) -> PathBuf {
        let digest = Md5::digest(address);
        self.c_Artwork.join(format!("{digest:x}.image"))
    }

    pub fn cached_artwork(&self, address: &str) -> Option<Vec<u8>> {
        let file = fs::File::open(self.artwork_file(address)).ok()?;
        let size = file.metadata().ok()?.len();
        if !(1..=ARTWORK_FILE_LIMIT).contains(&size) {
            return None;
        }
        let mut bytes = Vec::with_capacity(size as usize);
        file.try_clone()
            .ok()?
            .take(ARTWORK_FILE_LIMIT)
            .read_to_end(&mut bytes)
            .ok()?;
        if let Err(error) = file.set_modified(std::time::SystemTime::now()) {
            eprintln!("Не удалось обновить время кэша обложки: {error}");
        }
        Some(bytes)
    }

    pub fn store_artwork(&self, address: &str, bytes: &[u8]) -> Result<()> {
        if bytes.len() as u64 > ARTWORK_FILE_LIMIT {
            return Ok(());
        }
        fs::create_dir_all(&self.c_Artwork)?;
        let path = self.artwork_file(address);
        let pending = path.with_extension("pending");
        fs::write(&pending, bytes)?;
        fs::rename(pending, path)?;
        self.prune_artwork()
    }

    fn prune_artwork(&self) -> Result<()> {
        let mut entries = Vec::new();
        for entry in fs::read_dir(&self.c_Artwork)? {
            let entry = entry?;
            let path = entry.path();
            if path.extension().and_then(|extension| extension.to_str()) != Some("image") {
                continue;
            }
            let Ok(metadata) = entry.metadata() else {
                continue;
            };
            entries.push((metadata.modified()?, metadata.len(), path));
        }
        if entries.iter().map(|(_, size, _)| size).sum::<u64>() <= ARTWORK_CACHE_LIMIT {
            return Ok(());
        }
        entries.sort_by_key(|(time, _, _)| *time);
        let mut remaining: u64 = entries.iter().map(|(_, size, _)| size).sum();
        for (_, size, path) in entries {
            match fs::remove_file(path) {
                Ok(()) => {}
                Err(error) if error.kind() == io::ErrorKind::NotFound => {}
                Err(error) => return Err(error.into()),
            }
            remaining -= size;
            if remaining <= ARTWORK_CACHE_LIMIT {
                break;
            }
        }
        Ok(())
    }

    pub fn file(&self, track: &STrack) -> PathBuf {
        let digest = Md5::digest(track.key());
        let extension = match track.source {
            ESource::YouTube => "m4a",
            _ => "mp3",
        };
        self.c_Root
            .join("Downloads")
            .join(format!("{digest:x}.{extension}"))
    }

    pub fn remove_download(&self, track: &STrack) -> Result<()> {
        let path = self.file(track);
        if path.exists() {
            fs::remove_file(path)?;
        }
        Ok(())
    }

    pub fn download(&self, track: &STrack, stream: &Url, http: &CHttpClient) -> Result<()> {
        let path = self.file(track);
        let pending = path.with_extension("pending");
        let mut file = OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&pending)?;
        let result = Self::write_audio(&mut file, stream, http)
            .and_then(|()| Ok(fs::rename(&pending, &path)?));
        if result.is_err()
            && let Err(error) = fs::remove_file(&pending)
        {
            eprintln!("Не удалось удалить частичную загрузку: {error}");
        }
        result
    }

    fn write_audio(file: &mut fs::File, stream: &Url, http: &CHttpClient) -> Result<()> {
        let response = http.get(stream)?;
        let mut reader = BufReader::new(response.into_reader()).take(FILE_LIMIT + 1);
        let written = io::copy(&mut reader, file)?;
        ensure!(
            (1..=FILE_LIMIT).contains(&written),
            "Сервис вернул неподходящий размер аудиофайла"
        );
        file.flush()?;
        file.sync_all()?;
        Ok(())
    }
}

pub fn local_track(path: &Path) -> Option<STrack> {
    let extension = path.extension()?.to_str()?.to_ascii_lowercase();
    if !path.is_file() || !LOCAL_EXTENSION.contains(&extension.as_str()) {
        return None;
    }
    Some(STrack {
        id: path.to_str()?.to_owned(),
        title: path.file_stem()?.to_string_lossy().into_owned(),
        artist: "Локальный файл".into(),
        source: ESource::Local,
        ..STrack::default()
    })
}

pub fn liberty_url(list: &str, id: &str, http: &CHttpClient) -> Result<Option<Url>> {
    use serde_json::Value;
    let mut last_error = None;
    for address in list
        .split([',', ';', ' '])
        .filter(|address| !address.trim().is_empty())
    {
        let Some(url) = https_url(address.trim()).filter(|url| {
            matches!(
                url.host_str(),
                Some("cdn.jsdelivr.net" | "raw.githubusercontent.com")
            )
        }) else {
            continue;
        };
        match http.get(&url).and_then(CHttpClient::json) {
            Ok(reply) => {
                let value: &Value = reply.get("tracks").unwrap_or(&reply);
                if let Some(link) = value[id].as_str().and_then(https_url) {
                    return Ok(Some(link));
                }
            }
            Err(error) => last_error = Some(error),
        }
    }
    last_error.map_or(Ok(None), Err)
}
