use anyhow::{Result, ensure};
use md5::{Digest, Md5};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use url::Url;

#[derive(Clone, Copy, Debug, Default, Deserialize, Eq, PartialEq, Serialize)]
pub enum ESource {
    #[default]
    Yandex,
    YouTube,
    Local,
}

impl ESource {
    pub fn label(self) -> &'static str {
        match self {
            Self::Yandex => "Яндекс Музыка",
            Self::YouTube => "YouTube Music",
            Self::Local => "Локальный файл",
        }
    }
}

#[derive(Clone, Debug, Default, Deserialize, Serialize)]
pub struct STrack {
    pub id: String,
    pub title: String,
    pub artist: String,
    #[serde(default)]
    pub artists: Vec<SArtistReference>,
    pub duration: f64,
    pub cover: Option<String>,
    pub album_id: Option<String>,
    #[serde(default)]
    pub album_title: Option<String>,
    pub source: ESource,
}

#[derive(Clone, Debug, Deserialize, Eq, PartialEq, Serialize)]
pub struct SArtistReference {
    pub s_Id: String,
    pub s_Name: String,
}

pub struct SArtistSearchResult {
    pub s_Reference: SArtistReference,
    pub s_Cover: Option<String>,
}

#[derive(Clone, Debug)]
pub enum EArtistCursor {
    Yandex {
        artist_id: String,
        page: usize,
    },
    YouTube {
        playlist: String,
        continuation: Option<String>,
    },
}

#[derive(Debug, Default)]
pub struct SArtistTracks {
    pub s_Tracks: Vec<STrack>,
    pub s_Next: Option<EArtistCursor>,
}

pub struct SArtistProfile {
    pub s_Reference: SArtistReference,
    pub s_Source: ESource,
    pub s_Cover: Option<String>,
    pub s_Popular: Vec<STrack>,
    pub s_Recent: Vec<STrack>,
    pub s_Catalog: SArtistTracks,
}

#[derive(Clone, Debug, Default, Eq, PartialEq)]
pub enum EWaveStation {
    #[default]
    Personal,
    Track(String),
}

pub struct SWaveBatch {
    pub s_Id: String,
    pub s_Tracks: Vec<STrack>,
}

impl STrack {
    pub fn key(&self) -> String {
        format!("{:?}:{}", self.source, self.id)
    }
}

#[derive(Clone, Debug)]
pub struct SAlbum {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub artists: Vec<SArtistReference>,
    pub cover: Option<String>,
    pub year: Option<u64>,
    pub tracks: Vec<STrack>,
}

#[derive(Clone, Debug, Default)]
pub struct SLyrics {
    pub lines: Vec<SLyricLine>,
}

#[derive(Clone, Debug)]
pub struct SLyricLine {
    pub seconds: Option<f64>,
    pub text: String,
}

impl SLyrics {
    pub fn active_line(&self, seconds: f64) -> Option<usize> {
        self.lines
            .iter()
            .rposition(|line| line.seconds.is_some_and(|start| start <= seconds))
    }
}

pub fn normalize_token(raw: &str) -> Option<String> {
    const OAUTH_PREFIX: &str = "OAuth ";
    const MINIMUM_LENGTH: usize = 10;
    let raw = raw.trim().trim_matches(['\'', '"']).trim();
    let token = if let Some((_, fragment)) = raw.split_once("access_token=") {
        fragment.split(['&', '#']).next()?
    } else if raw
        .get(..OAUTH_PREFIX.len())?
        .eq_ignore_ascii_case(OAUTH_PREFIX)
    {
        raw.get(OAUTH_PREFIX.len()..)?.trim()
    } else {
        raw
    };
    (token.len() >= MINIMUM_LENGTH
        && token
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b"._-".contains(&byte)))
    .then(|| token.to_owned())
}

pub fn https_url(raw: &str) -> Option<Url> {
    let url = Url::parse(raw).ok()?;
    (url.scheme() == "https"
        && url.host().is_some()
        && url.username().is_empty()
        && url.password().is_none())
    .then_some(url)
}

pub fn sign_stream(
    salt: &str,
    host: &str,
    path: &str,
    secret: &str,
    timestamp: &str,
) -> Result<Url> {
    ensure!(
        !salt.is_empty(),
        "В конфигурации отсутствует ключ потока Яндекс Музыки"
    );
    ensure!(
        !host.is_empty()
            && host
                .bytes()
                .all(|byte| byte.is_ascii_alphanumeric() || b".-".contains(&byte)),
        "Сервис вернул неверный адрес потока"
    );
    ensure!(
        path.starts_with('/')
            && !path.starts_with("//")
            && !secret.is_empty()
            && !timestamp.is_empty()
            && timestamp
                .bytes()
                .all(|byte| byte.is_ascii_alphanumeric() || b"_-".contains(&byte)),
        "Сервис вернул неполные параметры потока"
    );
    let digest = Md5::digest(format!("{salt}{}{secret}", path.trim_start_matches('/')));
    https_url(&format!(
        "https://{host}/get-mp3/{digest:x}/{timestamp}{path}"
    ))
    .ok_or_else(|| anyhow::anyhow!("Сервис вернул неверную ссылку потока"))
}

pub fn value_text(value: &Value) -> String {
    if let Some(text) = value.as_str() {
        return text.to_owned();
    }
    value
        .as_u64()
        .map_or_else(String::new, |number| number.to_string())
}

pub fn entries(value: &Value) -> &[Value] {
    value.as_array().map_or(&[], Vec::as_slice)
}

fn artist_names(value: &Value) -> String {
    entries(&value["artists"])
        .iter()
        .filter_map(|artist| artist["name"].as_str())
        .collect::<Vec<_>>()
        .join(", ")
}

pub fn yandex_artist(value: &Value) -> Option<SArtistReference> {
    let id = value_text(&value["id"]);
    let name = value["name"].as_str()?.trim();
    (!name.is_empty() && !id.is_empty() && id.bytes().all(|byte| byte.is_ascii_digit())).then(
        || SArtistReference {
            s_Id: id,
            s_Name: name.to_owned(),
        },
    )
}

pub fn cover_url(value: &Value) -> Option<String> {
    const COVER_SIZE: &str = "400x400";
    let uri = value.as_str()?.replace("%%", COVER_SIZE);
    if uri.trim().is_empty() {
        return None;
    }
    let address = uri
        .strip_prefix("https://")
        .or_else(|| uri.strip_prefix("http://"))
        .unwrap_or(&uri);
    https_url(&format!("https://{address}")).map(Into::into)
}

fn yandex_track(value: &Value) -> Option<STrack> {
    const MILLISECONDS_PER_SECOND: f64 = 1000.;
    let value = value
        .get("track")
        .filter(|track| track.is_object())
        .unwrap_or(value);
    let id = value_text(&value["id"]);
    let title = value["title"].as_str()?;
    if id.is_empty() || title.is_empty() {
        return None;
    }
    let album = &value["albums"][0];
    let album_id = value_text(&album["id"]);
    let version = value["version"]
        .as_str()
        .filter(|version| !version.is_empty());
    Some(STrack {
        id,
        title: version.map_or_else(
            || title.to_owned(),
            |version| format!("{title} ({version})"),
        ),
        artist: artist_names(value),
        artists: entries(&value["artists"])
            .iter()
            .filter_map(yandex_artist)
            .collect(),
        duration: value["durationMs"].as_f64().unwrap_or_default().max(0.)
            / MILLISECONDS_PER_SECOND,
        cover: cover_url(&album["coverUri"]).or_else(|| cover_url(&value["coverUri"])),
        album_id: (!album_id.is_empty()).then_some(album_id),
        album_title: album["title"].as_str().map(str::to_owned),
        source: ESource::Yandex,
    })
}

pub fn yandex_tracks(value: &Value) -> Vec<STrack> {
    entries(value).iter().filter_map(yandex_track).collect()
}

pub fn yandex_album(value: &Value) -> Option<SAlbum> {
    let id = value_text(&value["id"]);
    let title = value["title"].as_str()?.to_owned();
    if id.is_empty() || title.is_empty() {
        return None;
    }
    let cover = cover_url(&value["coverUri"]);
    let mut tracks: Vec<_> = entries(&value["volumes"])
        .iter()
        .flat_map(yandex_tracks)
        .collect();
    for track in &mut tracks {
        track.album_id.get_or_insert_with(|| id.clone());
        if track.cover.is_none() {
            track.cover = cover.clone();
        }
    }
    Some(SAlbum {
        id,
        title,
        cover,
        tracks,
        artist: artist_names(value),
        artists: entries(&value["artists"])
            .iter()
            .filter_map(yandex_artist)
            .collect(),
        year: value["year"].as_u64(),
    })
}

pub fn parse_lyrics(text: &str) -> SLyrics {
    let mut lines: Vec<_> = text.lines().flat_map(parse_lyric_line).collect();
    if lines.iter().any(|line| line.seconds.is_some()) {
        lines.retain(|line| line.seconds.is_some());
        lines.sort_by(|left, right| {
            left.seconds
                .unwrap_or_default()
                .total_cmp(&right.seconds.unwrap_or_default())
        });
    }
    SLyrics { lines }
}

fn parse_lyric_line(line: &str) -> Vec<SLyricLine> {
    const SECONDS_PER_MINUTE: f64 = 60.;
    let mut text = line.trim();
    let mut timestamps = Vec::new();
    while let Some((marker, remainder)) =
        text.strip_prefix('[').and_then(|line| line.split_once(']'))
    {
        let Some((minutes, seconds)) = marker.split_once(':') else {
            break;
        };
        let (Ok(minutes), Ok(seconds)) = (minutes.parse::<u32>(), seconds.parse::<f64>()) else {
            if timestamps.is_empty() {
                return Vec::new();
            }
            break;
        };
        if !seconds.is_finite() || !(0. ..SECONDS_PER_MINUTE).contains(&seconds) {
            break;
        }
        timestamps.push(Some(f64::from(minutes) * SECONDS_PER_MINUTE + seconds));
        text = remainder.trim_start();
    }
    if text.is_empty() {
        return Vec::new();
    }
    if timestamps.is_empty() {
        timestamps.push(None);
    }
    timestamps
        .into_iter()
        .map(|seconds| SLyricLine {
            seconds,
            text: text.to_owned(),
        })
        .collect()
}

pub fn time_label(seconds: f64) -> String {
    const SECONDS_PER_MINUTE: u64 = 60;
    let seconds = seconds.max(0.) as u64;
    format!(
        "{}:{:02}",
        seconds / SECONDS_PER_MINUTE,
        seconds % SECONDS_PER_MINUTE
    )
}
#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn нормализует_ссылку_авторизации() {
        assert_eq!(
            normalize_token(
                " https://music.yandex.ru/#access_token=valid-token_012&expires_in=99 "
            ),
            Some("valid-token_012".to_owned()),
        );
        assert_eq!(normalize_token("OAuth bad token"), None);
    }

    #[test]
    fn строит_ссылку_по_формату_android() {
        assert_eq!(
            sign_stream("test", "storage.example", "/audio.mp3", "key", "12")
                .unwrap()
                .as_str(),
            "https://storage.example/get-mp3/9199bb8f2c88d6704b3fa7a8fbfc7b7c/12/audio.mp3",
        );
        assert!(
            sign_stream(
                "test",
                "storage.example@other.example",
                "/audio",
                "key",
                "12"
            )
            .is_err()
        );
    }

    #[test]
    fn принимает_нечисловой_сегмент_времени_из_cdn() {
        let url = sign_stream(
            "test",
            "mds.storage.yandex.net",
            "/audio.mp3",
            "key",
            "YfmSgPbzyTQFGAzq",
        )
        .unwrap();
        assert!(url.path().ends_with("/YfmSgPbzyTQFGAzq/audio.mp3"));
        assert!(
            sign_stream(
                "test",
                "mds.storage.yandex.net",
                "/audio.mp3",
                "key",
                "../bad"
            )
            .is_err()
        );
    }

    #[test]
    fn разворачивает_волновую_обертку_трека() {
        let tracks = yandex_tracks(&serde_json::json!([{
            "track": {"id": 38, "title": "Untitled", "version": "Live", "artists": [{"name": "Example"}],
            "durationMs": 125000, "albums": [{"id": 7, "coverUri": "img.example/%%"}]}
        }]));
        assert_eq!(tracks[0].id, "38");
        assert_eq!(tracks[0].title, "Untitled (Live)");
        assert_eq!(tracks[0].album_id.as_deref(), Some("7"));
        assert_eq!(
            tracks[0].cover.as_deref(),
            Some("https://img.example/400x400")
        );
    }

    #[test]
    fn сортирует_синхронизированные_строки_и_выбирает_активную() {
        let lyrics = parse_lyrics("[00:43.10]Third\n[00:02.50][00:18.00]First\n[ar:Artist]");
        assert_eq!(lyrics.active_line(2.4), None);
        assert_eq!(lyrics.active_line(18.5), Some(1));
        assert_eq!(lyrics.lines[2].text, "Third");
    }
}
