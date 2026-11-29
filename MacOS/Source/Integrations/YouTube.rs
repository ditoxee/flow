use crate::{contracts::*, http_client::CHttpClient};
use anyhow::{Result, anyhow, ensure};
use serde_json::{Value, json};
use std::{
    collections::{HashSet, VecDeque},
    env,
    path::PathBuf,
    process::Command,
    sync::{
        Arc, Mutex, OnceLock,
        atomic::{AtomicBool, Ordering},
    },
    time::{Duration, Instant},
};
use url::Url;

#[path = "YouTubeArtist.rs"]
mod artist;
pub use artist::{artist_profile, artist_profile_by_id, artist_tracks, search_artists};

const SEARCH: &str = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false";
const CLIENT_VERSION: &str = "1.20250310.01.00";
const SONG_FILTER: &str = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D";
const MAXIMUM_SEARCH_DEPTH: usize = 32;
const VIDEO_ID_LENGTH: usize = 11;

pub fn search(http: &CHttpClient, query: &str) -> Result<Vec<STrack>> {
    let reply = request(
        http,
        Url::parse(SEARCH)?,
        json!({
            "query": query, "params": SONG_FILTER,
        }),
    )?;
    Ok(tracks_in(&reply["contents"]))
}

fn request(http: &CHttpClient, url: Url, mut payload: Value) -> Result<Value> {
    let request = http
        .request("POST", &url, None)?
        .set("Origin", "https://music.youtube.com")
        .set("X-Youtube-Client-Name", "67")
        .set("X-Youtube-Client-Version", CLIENT_VERSION);
    payload["context"] = json!({"client": {
        "clientName": "WEB_REMIX", "clientVersion": CLIENT_VERSION, "hl": "ru"
    }});
    CHttpClient::json(CHttpClient::check(request.send_json(payload))?)
}

fn tracks_in(node: &Value) -> Vec<STrack> {
    let mut tracks = Vec::new();
    collect_tracks(node, &mut tracks, MAXIMUM_SEARCH_DEPTH);
    let mut seen = HashSet::new();
    tracks.retain(|track| seen.insert(track.id.clone()));
    tracks
}

fn collect_tracks(value: &Value, tracks: &mut Vec<STrack>, depth: usize) {
    if depth == 0 {
        return;
    }
    if let Some(renderer) = value.get("musicResponsiveListItemRenderer") {
        if let Some(track) = parse_track(renderer) {
            tracks.push(track);
        }
        return;
    }
    match value {
        Value::Array(children) => children
            .iter()
            .for_each(|child| collect_tracks(child, tracks, depth - 1)),
        Value::Object(children) => children
            .values()
            .for_each(|child| collect_tracks(child, tracks, depth - 1)),
        _ => {}
    }
}

fn parse_track(renderer: &Value) -> Option<STrack> {
    let columns: Vec<_> = entries(&renderer["flexColumns"])
        .iter()
        .map(|column| entries(&column["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"]))
        .collect();
    let title_run = columns.first()?.first()?;
    let title = title_run["text"].as_str()?.trim().to_owned();
    let id = renderer["playlistItemData"]["videoId"]
        .as_str()
        .or_else(|| title_run["navigationEndpoint"]["watchEndpoint"]["videoId"].as_str())?;
    if title.is_empty() || !valid_video_id(id) {
        return None;
    }
    let metadata: Vec<_> = columns
        .iter()
        .skip(1)
        .map(|runs| {
            runs.iter()
                .filter_map(|run| run["text"].as_str())
                .collect::<String>()
        })
        .collect();
    let fields = metadata
        .iter()
        .flat_map(|column| column.split('•'))
        .map(str::trim);
    let duration = fields
        .clone()
        .filter_map(parse_duration)
        .next_back()
        .unwrap_or_default();
    let artist = fields
        .clone()
        .find(|field| !field.is_empty() && parse_duration(field).is_none())
        .unwrap_or_default()
        .to_owned();
    let artists = columns
        .iter()
        .skip(1)
        .flat_map(|runs| runs.iter())
        .filter_map(artist::artist_reference)
        .collect();
    let cover = renderer["thumbnail"]["musicThumbnailRenderer"]["thumbnail"]["thumbnails"]
        .as_array()
        .and_then(|thumbnails| thumbnails.last())
        .and_then(|thumbnail| thumbnail["url"].as_str())
        .and_then(https_url)
        .map(Into::into);
    Some(STrack {
        id: id.to_owned(),
        title,
        artist,
        artists,
        duration,
        cover,
        album_id: None,
        album_title: None,
        source: ESource::YouTube,
    })
}

fn parse_duration(label: &str) -> Option<f64> {
    const SECONDS_PER_MINUTE: u32 = 60;
    if !label.contains(':') || label.len() > "00:00:00".len() {
        return None;
    }
    let seconds = label.split(':').try_fold(0_u32, |total, part| {
        let part = part.parse::<u32>().ok()?;
        total.checked_mul(SECONDS_PER_MINUTE)?.checked_add(part)
    })?;
    Some(f64::from(seconds))
}

pub fn valid_video_id(id: &str) -> bool {
    id.len() == VIDEO_ID_LENGTH
        && id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b"_-".contains(&byte))
}

pub fn from_address(address: &str) -> Option<STrack> {
    let url = https_url(address)?;
    let id = match url.host_str()? {
        "youtu.be" => url.path_segments()?.next()?.to_owned(),
        "www.youtube.com" | "youtube.com" | "music.youtube.com" if url.path() == "/watch" => url
            .query_pairs()
            .find(|(key, _)| key == "v")?
            .1
            .into_owned(),
        _ => return None,
    };
    valid_video_id(&id).then(|| STrack {
        title: format!("YouTube · {id}"),
        id,
        artist: "YouTube Music".into(),
        source: ESource::YouTube,
        ..STrack::default()
    })
}

const STREAM_CACHE_LIMIT: usize = 24;
const STREAM_CACHE_TTL: Duration = Duration::from_secs(15 * 60);
const EXPIRY_MARGIN_SECONDS: u64 = 30;

struct SCachedStream {
    s_Url: Url,
    s_ValidUntil: Instant,
}

type StreamSlot = Arc<Mutex<Option<SCachedStream>>>;
type StreamCache = VecDeque<(String, StreamSlot)>;
static STREAMS: OnceLock<Mutex<StreamCache>> = OnceLock::new();
static IS_PREFETCHING: AtomicBool = AtomicBool::new(false);

pub fn prefetch(id: String) {
    if !valid_video_id(&id) || IS_PREFETCHING.swap(true, Ordering::AcqRel) {
        return;
    }
    std::thread::spawn(move || {
        let _background_result = stream(&id, false);
        IS_PREFETCHING.store(false, Ordering::Release);
    });
}

pub fn stream(id: &str, should_refresh: bool) -> Result<Url> {
    ensure!(valid_video_id(id), "Некорректный идентификатор YouTube");
    let watch = Url::parse(&format!("https://music.youtube.com/watch?v={id}"))?;
    let proxy = CHttpClient::proxy_for_url(&watch);
    let key = format!("{id}:{}", proxy.as_ref().map_or("", Url::as_str));
    let slot = stream_slot(key)?;
    // Предзагрузка и старт одного трека делят запрос. Другие треки используют отдельные блокировки.
    let mut cached = slot
        .lock()
        .map_err(|_| anyhow!("Кэш аудиопотоков недоступен"))?;
    if !should_refresh
        && let Some(current) = cached
            .as_ref()
            .filter(|current| current.s_ValidUntil > Instant::now())
    {
        return Ok(current.s_Url.clone());
    }
    *cached = None;
    let url = extract_stream(&watch, proxy.as_ref())?;
    let ttl = stream_ttl(&url, chrono::Utc::now().timestamp() as u64);
    *cached = Some(SCachedStream {
        s_Url: url.clone(),
        s_ValidUntil: Instant::now() + ttl,
    });
    Ok(url)
}

fn stream_slot(key: String) -> Result<StreamSlot> {
    let mut cache = STREAMS
        .get_or_init(Mutex::default)
        .lock()
        .map_err(|_| anyhow!("Кэш аудиопотоков недоступен"))?;
    if let Some(index) = cache.iter().position(|(cached, _)| cached == &key)
        && let Some(existing) = cache.remove(index)
    {
        let slot = existing.1.clone();
        cache.push_back(existing);
        return Ok(slot);
    }
    let slot = Arc::new(Mutex::new(None));
    cache.push_back((key, slot.clone()));
    if cache.len() > STREAM_CACHE_LIMIT {
        cache.pop_front();
    }
    Ok(slot)
}

fn stream_ttl(url: &Url, now: u64) -> Duration {
    let expiry = url
        .query_pairs()
        .find(|(key, _)| key == "expire")
        .and_then(|(_, value)| value.parse::<u64>().ok());
    expiry.map_or(STREAM_CACHE_TTL, |expiry| {
        Duration::from_secs(
            expiry
                .saturating_sub(now)
                .saturating_sub(EXPIRY_MARGIN_SECONDS),
        )
        .min(STREAM_CACHE_TTL)
    })
}

fn extract_stream(watch: &Url, proxy: Option<&Url>) -> Result<Url> {
    // Прогрессивный M4A подходит обоим плеерам, поэтому сначала пропускаем манифесты.
    if let Some(url) = extract(watch, proxy, Some("youtube:skip=hls,dash"))? {
        return Ok(url);
    }
    extract(watch, proxy, None)?
        .ok_or_else(|| anyhow!("Для этого трека YouTube Music не вернула аудио в M4A"))
}

fn extract(watch: &Url, proxy: Option<&Url>, arguments: Option<&str>) -> Result<Option<Url>> {
    let extractor = executable("yt-dlp").ok_or_else(|| anyhow!("В сборке отсутствует yt-dlp"))?;
    let mut command = Command::new(extractor);
    #[cfg(target_os = "windows")]
    {
        use std::os::windows::process::CommandExt;
        use windows::Win32::System::Threading::CREATE_NO_WINDOW;
        command.creation_flags(CREATE_NO_WINDOW.0);
    }
    command.args([
        "--ignore-config",
        "--no-playlist",
        "--socket-timeout",
        "6",
        "--retries",
        "0",
        "--extractor-retries",
        "0",
        "--quiet",
        "--no-warnings",
        "-f",
        "bestaudio[ext=m4a]",
        "--get-url",
    ]);
    if let Some(deno) = executable("deno") {
        command
            .arg("--js-runtimes")
            .arg(format!("deno:{}", deno.display()));
    } else if let Some(node) = executable("node") {
        command
            .arg("--js-runtimes")
            .arg(format!("node:{}", node.display()));
    }
    if let Some(arguments) = arguments {
        command.arg("--extractor-args").arg(arguments);
    }
    if let Some(proxy) = proxy {
        command
            .arg("--proxy")
            .arg(proxy.as_str().trim_end_matches('/'));
    }
    let reply = command.arg("--").arg(watch.as_str()).output()?;
    if !reply.status.success() {
        let details = String::from_utf8_lossy(&reply.stderr);
        if details.contains("Requested format is not available") {
            return Ok(None);
        }
        anyhow::bail!("YouTube Music не отдала аудиопоток. Проверьте доступ к YouTube");
    }
    let url = String::from_utf8(reply.stdout)?;
    https_url(url.trim())
        .map(Some)
        .ok_or_else(|| anyhow!("YouTube Music вернула некорректную ссылку потока"))
}

#[cfg(target_os = "macos")]
fn executable(name: &str) -> Option<PathBuf> {
    let current = env::current_exe().ok()?;
    let bundled = current
        .parent()?
        .parent()?
        .join("Resources")
        .join("Tools")
        .join(name);
    let bundled_folder = bundled.with_file_name("YouTube").join(name);
    if name == "yt-dlp" && bundled_folder.is_file() {
        return Some(bundled_folder);
    }
    if bundled.is_file() {
        return Some(bundled);
    }
    let local = current
        .ancestors()
        .map(|parent| parent.join(".Tools").join(name))
        .find(|candidate| candidate.is_file());
    local.or_else(|| {
        ["/opt/homebrew/bin", "/usr/local/bin", "/usr/bin"]
            .iter()
            .map(|directory| PathBuf::from(directory).join(name))
            .find(|candidate| candidate.is_file())
    })
}

#[cfg(target_os = "windows")]
fn executable(name: &str) -> Option<PathBuf> {
    let current = env::current_exe().ok()?;
    let name = format!("{name}.exe");
    bundled_executable(&current, &name).or_else(|| {
        env::split_paths(&env::var_os("PATH")?)
            .filter(|directory| directory.is_absolute())
            .map(|directory| directory.join(&name))
            .find(|candidate| candidate.is_file())
    })
}

#[cfg(target_os = "windows")]
fn bundled_executable(current: &std::path::Path, name: &str) -> Option<PathBuf> {
    let bundled = current.parent()?.join("Tools").join(name);
    if bundled.is_file() {
        return Some(bundled);
    }
    current
        .ancestors()
        .skip(1)
        .map(|directory| directory.join(".Tools").join(name))
        .find(|candidate| candidate.is_file())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[cfg(target_os = "windows")]
    #[test]
    fn находит_упакованный_инструмент_рядом_с_glow() {
        let installer = tempfile::tempdir().unwrap();
        let tools = installer.path().join("Tools");
        std::fs::create_dir(&tools).unwrap();
        let extractor = tools.join("yt-dlp.exe");
        std::fs::write(&extractor, []).unwrap();
        let development = installer.path().join(".Tools");
        std::fs::create_dir(&development).unwrap();
        std::fs::write(development.join("yt-dlp.exe"), []).unwrap();

        assert_eq!(
            bundled_executable(&installer.path().join("Glow.exe"), "yt-dlp.exe"),
            Some(extractor)
        );
    }

    #[test]
    fn заранее_исключает_истекшие_ссылки() {
        let url = Url::parse("https://audio.example/stream?expire=120").unwrap();
        assert_eq!(stream_ttl(&url, 60), Duration::from_secs(30));
        assert_eq!(stream_ttl(&url, 120), Duration::ZERO);
    }

    #[test]
    fn распознает_ссылку_youtube_music() {
        let result =
            from_address("https://music.youtube.com/watch?v=5qap5aO4i9I&list=abc").unwrap();
        assert_eq!(result.source, ESource::YouTube);
        assert_eq!(result.id, "5qap5aO4i9I");
        assert!(
            from_address("https://music.youtube.com.example.org/watch?v=5qap5aO4i9I").is_none()
        );
        assert!(from_address("https://youtu.be/incorrect").is_none());
    }

    #[test]
    fn читает_песню_из_ответа_web_remix() {
        let column = |text: &str| json!({"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":text}]}}});
        let example = json!({
            "playlistItemData": {"videoId": "5qap5aO4i9I"},
            "flexColumns": [column("Трек"), column("Исполнитель • Альбом • 3:25")]
        });
        let track = parse_track(&example).unwrap();
        assert_eq!(track.title, "Трек");
        assert_eq!(track.artist, "Исполнитель");
        assert_eq!(track.duration, 205.);
    }
}
