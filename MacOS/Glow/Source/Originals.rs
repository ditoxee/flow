use crate::{contracts::https_url, http_client::CHttpClient};
use anyhow::{Context, Result, ensure};
use serde::Deserialize;
use std::{
    collections::HashMap,
    io::{self, Read, Write},
};
use tempfile::{Builder, NamedTempFile};
use url::Url;

const MANIFEST: &str =
    "https://raw.githubusercontent.com/fcensor-data/FkCensorData/refs/heads/main/list_v2.json";
const MEDIA_HOST: &str = "raw.githubusercontent.com";
const MEDIA_PREFIX: &str = "/fcensor-data/FkCensorData_";
const MAXIMUM_AUDIO_BYTES: u64 = 96 * 1024 * 1024;

pub struct SOriginalAudio {
    pub s_Url: Url,
    pub s_Mime: Option<&'static str>,
    pub s_File: Option<NamedTempFile>,
}

#[derive(Deserialize)]
struct SManifest {
    sources: Vec<SSource>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SSource {
    #[serde(default)]
    tracks_storages: Vec<SStorage>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SStorage {
    url_template: Option<String>,
    #[serde(default)]
    track_ids: Vec<ETrackId>,
    #[serde(default)]
    tracks: HashMap<String, EAudio>,
}

#[derive(Deserialize)]
#[serde(untagged)]
enum ETrackId {
    Number(u64),
    Versioned { id: u64, v: Option<u64> },
}

#[derive(Deserialize)]
#[serde(untagged)]
enum EAudio {
    Number(u64),
    Address(String),
    Versioned { url: EAddress, v: Option<u64> },
}

#[derive(Deserialize)]
#[serde(untagged)]
enum EAddress {
    Number(u64),
    Text(String),
}

/// Загружает индекс оригинальных версий из публичного каталога F_ckCensor.
pub fn fetch(http: &CHttpClient) -> Result<HashMap<String, Url>> {
    let reply = http.get(&Url::parse(MANIFEST)?)?;
    let manifest = serde_json::from_slice(&CHttpClient::bytes(reply)?)?;
    let originals = parse(manifest);
    ensure!(!originals.is_empty(), "Каталог оригинальных версий пуст");
    Ok(originals)
}

/// Определяет формат потока и сохраняет файл, если плеер не умеет указать MIME.
pub fn prepare_audio(http: &CHttpClient, url: &Url) -> Result<SOriginalAudio> {
    #[cfg(target_os = "macos")]
    if crate::playback::CPlayback::supports_typed_stream() {
        let mut header = [0; 12];
        http.get_prefix(url, header.len())?
            .into_reader()
            .read_exact(&mut header)?;
        let extension =
            audio_extension(&header).context("Формат оригинальной версии не поддерживается")?;
        let mime = match extension {
            ".mp3" => "audio/mpeg",
            ".flac" => "audio/flac",
            ".m4a" => "audio/mp4",
            ".wav" => "audio/wav",
            _ => anyhow::bail!("Неизвестный тип аудио"),
        };
        return Ok(SOriginalAudio {
            s_Url: url.clone(),
            s_Mime: Some(mime),
            s_File: None,
        });
    }
    let file = download_audio(http, url)?;
    let address = Url::from_file_path(file.path())
        .map_err(|()| anyhow::anyhow!("Некорректный путь оригинальной версии"))?;
    Ok(SOriginalAudio {
        s_Url: address,
        s_Mime: None,
        s_File: Some(file),
    })
}

fn download_audio(http: &CHttpClient, url: &Url) -> Result<NamedTempFile> {
    let response = http.get(url)?;
    let mut reader = response.into_reader();
    let mut header = [0; 12];
    reader.read_exact(&mut header)?;
    let extension =
        audio_extension(&header).context("Формат оригинальной версии не поддерживается")?;
    let mut audio = Builder::new()
        .prefix("GlowOriginal-")
        .suffix(extension)
        .tempfile()?;
    audio.write_all(&header)?;
    let limit = MAXIMUM_AUDIO_BYTES - header.len() as u64;
    let copied = io::copy(&mut reader.take(limit + 1), &mut audio)?;
    ensure!(copied <= limit, "Оригинальная версия превышает 96 МБ");
    audio.flush()?;
    Ok(audio)
}

fn audio_extension(header: &[u8; 12]) -> Option<&'static str> {
    if header.starts_with(b"ID3") || (header[0] == 0xff && header[1] & 0xe0 == 0xe0) {
        Some(".mp3")
    } else if header.starts_with(b"fLaC") {
        Some(".flac")
    } else if &header[4..8] == b"ftyp" {
        Some(".m4a")
    } else if header.starts_with(b"RIFF") && &header[8..12] == b"WAVE" {
        Some(".wav")
    } else {
        None
    }
}

fn parse(manifest: SManifest) -> HashMap<String, Url> {
    let mut originals = HashMap::new();
    for storage in manifest
        .sources
        .into_iter()
        .rev()
        .flat_map(|source| source.tracks_storages)
    {
        for (id, audio) in storage.tracks {
            if id.parse::<u64>().is_ok()
                && let Some(url) = from_audio(storage.url_template.as_deref(), audio)
            {
                originals.entry(id).or_insert(url);
            }
        }
        let Some(template) = storage.url_template.as_deref() else {
            continue;
        };
        for track in storage.track_ids {
            let (id, version) = match track {
                ETrackId::Number(id) => (id, None),
                ETrackId::Versioned { id, v } => (id, v),
            };
            let id = id.to_string();
            if let Some(url) = media_url(&template.replace("%%", &id), version) {
                originals.entry(id).or_insert(url);
            }
        }
    }
    originals
}

fn from_audio(template: Option<&str>, audio: EAudio) -> Option<Url> {
    let (address, version) = match audio {
        EAudio::Number(id) => (id.to_string(), None),
        EAudio::Address(address) => (address, None),
        EAudio::Versioned { url, v } => (
            match url {
                EAddress::Number(id) => id.to_string(),
                EAddress::Text(address) => address,
            },
            v,
        ),
    };
    if address.parse::<u64>().is_ok() {
        media_url(&template?.replace("%%", &address), version)
    } else {
        media_url(&address, version)
    }
}

fn media_url(address: &str, version: Option<u64>) -> Option<Url> {
    let address = if address.starts_with(MEDIA_HOST) {
        format!("https://{address}")
    } else {
        address.into()
    };
    let mut url = https_url(&address)?;
    // Индекс — данные. Принимаем только аудио из ожидаемых хранилищ проекта.
    if url.host_str() != Some(MEDIA_HOST) || url.port().is_some() || url.fragment().is_some() {
        return None;
    }
    let (number, file) = url
        .path()
        .strip_prefix(MEDIA_PREFIX)?
        .split_once("/refs/heads/main/tracks/")?;
    number.parse::<u16>().ok()?;
    file.parse::<u64>().ok()?;
    url.set_query(None);
    if let Some(version) = version {
        url.query_pairs_mut().append_pair("v", &version.to_string());
    }
    Some(url)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn индекс_принимает_файлы_проекта_и_отклоняет_посторонние() {
        let manifest: SManifest = serde_json::from_str(r#"{"sources":[{"tracksStorages":[
            {"urlTemplate":"raw.githubusercontent.com/fcensor-data/FkCensorData_02/refs/heads/main/tracks/%%",
                "trackIds":[26, {"id":27,"v":3}], "tracks":{"28":"https://other.example/28"}}
        ]}]}"#).unwrap();
        let originals = parse(manifest);
        assert_eq!(originals.len(), 2);
        assert_eq!(originals["27"].query(), Some("v=3"));
        assert!(!originals.contains_key("28"));
    }

    #[test]
    fn определяет_формат_без_заголовка_сервера() {
        assert_eq!(
            audio_extension(b"ID3\x03\x00\x00\x00\x05\x27\x76TI"),
            Some(".mp3")
        );
        assert_eq!(
            audio_extension(b"fLaC\x00\x00\x00\x22\x00\x00\x00\x00"),
            Some(".flac")
        );
        assert_eq!(audio_extension(b"<html>Oops.."), None);
    }
}
