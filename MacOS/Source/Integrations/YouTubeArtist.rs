use super::*;
use anyhow::Context as _;

const BROWSE: &str = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false";
// Фильтр выдачи YouTube Music по исполнителям.
const ARTIST_FILTER: &str = "EgWKAQIgAWoMEA4QChADEAQQCRAF";
const CHANNEL_ID_LENGTH: usize = 24;
const RECENT_RELEASES: usize = 3;
const RECENT_TRACKS: usize = 12;

pub(super) fn artist_reference(run: &Value) -> Option<SArtistReference> {
    reference_from_endpoint(&run["navigationEndpoint"], run["text"].as_str()?)
}

fn reference_from_endpoint(endpoint: &Value, name: &str) -> Option<SArtistReference> {
    let endpoint = &endpoint["browseEndpoint"];
    let page =
        &endpoint["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"];
    let id = endpoint["browseId"].as_str()?;
    let name = name.trim();
    (page["pageType"] == "MUSIC_PAGE_TYPE_ARTIST" && valid_channel(id) && !name.is_empty()).then(
        || SArtistReference {
            s_Id: id.into(),
            s_Name: name.into(),
        },
    )
}

/// Ищет исполнителей в каталоге YouTube Music.
pub fn search_artists(http: &CHttpClient, query: &str) -> Result<Vec<SArtistSearchResult>> {
    let reply = request(
        http,
        Url::parse(SEARCH)?,
        json!({"query": query, "params": ARTIST_FILTER}),
    )?;
    Ok(artists_in(&reply["contents"]))
}

fn artists_in(contents: &Value) -> Vec<SArtistSearchResult> {
    let mut seen = HashSet::new();
    renderers(contents, "musicResponsiveListItemRenderer")
        .into_iter()
        .filter_map(|renderer| {
            let title = &renderer["flexColumns"][0]["musicResponsiveListItemFlexColumnRenderer"]
                ["text"]["runs"][0];
            let reference = reference_from_endpoint(
                &renderer["navigationEndpoint"],
                title["text"].as_str()?,
            )
            .or_else(|| artist_reference(title))?;
            let thumbnail = &renderer["thumbnail"]["musicThumbnailRenderer"]["thumbnail"];
            Some(SArtistSearchResult {
                s_Reference: reference,
                s_Cover: thumbnail_url(thumbnail),
            })
        })
        .filter(|artist| seen.insert(artist.s_Reference.s_Id.clone()))
        .collect()
}

/// Получает карточку по каналу из результата поиска или восстанавливает его по точному ID трека.
pub fn artist_profile(
    http: &CHttpClient,
    artist_id: Option<&str>,
    track: &STrack,
) -> Result<SArtistProfile> {
    let id = match artist_id {
        Some(id) => id.to_owned(),
        None => {
            search(http, &format!("{} {}", track.artist, track.title))?
                .into_iter()
                .find(|result| result.id == track.id)
                .and_then(|result| result.artists.into_iter().next())
                .context("YouTube Music не вернул канал исполнителя этого трека")?
                .s_Id
        }
    };
    artist_profile_by_id(http, &id)
}

/// Загружает профиль и каталог исполнителя по ID канала YouTube Music.
pub fn artist_profile_by_id(http: &CHttpClient, id: &str) -> Result<SArtistProfile> {
    ensure!(valid_channel(id), "Некорректный ID канала YouTube Music");
    let page = browse(http, json!({"browseId": id}))?;
    let (reference, cover) = artist_header(id, &page)?;
    let contents = &page["contents"];
    let songs = renderers(contents, "musicShelfRenderer");
    let (popular, playlist) = top_songs(&songs);
    let (catalog, recent) = std::thread::scope(|scope| {
        let recent = scope.spawn(|| recent_tracks(http, contents));
        let catalog = match playlist {
            Some(playlist) => artist_tracks(http, playlist, None),
            None => Ok(SArtistTracks {
                s_Tracks: popular.clone(),
                s_Next: None,
            }),
        };
        Ok::<_, anyhow::Error>((
            catalog?,
            recent
                .join()
                .map_err(|_| anyhow!("Не удалось загрузить релизы YouTube Music"))??,
        ))
    })?;
    Ok(SArtistProfile {
        s_Reference: reference,
        s_Source: ESource::YouTube,
        s_Cover: cover,
        s_Popular: popular,
        s_Recent: recent,
        s_Catalog: catalog,
    })
}

/// Загружает страницу песен из каталога канала по курсору YouTube Music.
pub fn artist_tracks(
    http: &CHttpClient,
    playlist: &str,
    continuation: Option<&str>,
) -> Result<SArtistTracks> {
    ensure!(
        playlist.starts_with("VL") && valid_id(playlist),
        "Некорректный каталог YouTube Music"
    );
    let payload = continuation.map_or_else(
        || json!({"browseId": playlist}),
        |token| json!({"continuation": token}),
    );
    let response = browse(http, payload)?;
    let page = if continuation.is_some() {
        response
            .get("onResponseReceivedActions")
            .or_else(|| response.get("continuationContents"))
            .context("YouTube Music не вернул следующую страницу треков")?
    } else {
        &response["contents"]
    };
    let next = renderers(page, "continuationItemRenderer")
        .into_iter()
        .find_map(|item| item["continuationEndpoint"]["continuationCommand"]["token"].as_str())
        .or_else(|| {
            renderers(page, "nextContinuationData")
                .into_iter()
                .find_map(|item| item["continuation"].as_str())
        })
        .filter(|token| !token.is_empty() && Some(*token) != continuation);
    Ok(SArtistTracks {
        s_Tracks: tracks_in(page),
        s_Next: next.map(|token| EArtistCursor::YouTube {
            playlist: playlist.to_owned(),
            continuation: Some(token.to_owned()),
        }),
    })
}

fn browse(http: &CHttpClient, payload: Value) -> Result<Value> {
    request(http, Url::parse(BROWSE)?, payload)
}

fn valid_id(id: &str) -> bool {
    !id.is_empty()
        && id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b"_-".contains(&byte))
}

fn valid_channel(id: &str) -> bool {
    id.len() == CHANNEL_ID_LENGTH && id.starts_with("UC") && valid_id(id)
}

fn thumbnail_url(node: &Value) -> Option<String> {
    renderers(node, "thumbnails")
        .into_iter()
        .flat_map(entries)
        .filter_map(|image| image["url"].as_str())
        .filter_map(https_url)
        .next_back()
        .map(Into::into)
}

fn artist_header(id: &str, page: &Value) -> Result<(SArtistReference, Option<String>)> {
    let header = renderers(page, "musicImmersiveHeaderRenderer")
        .into_iter()
        .next()
        .or_else(|| {
            renderers(page, "musicVisualHeaderRenderer")
                .into_iter()
                .next()
        })
        .context("YouTube Music не вернул страницу исполнителя")?;
    let name = header["title"]["runs"][0]["text"]
        .as_str()
        .filter(|name| !name.trim().is_empty())
        .context("YouTube Music не вернул имя исполнителя")?;
    let cover = thumbnail_url(&header["thumbnail"]);
    Ok((
        SArtistReference {
            s_Id: id.to_owned(),
            s_Name: name.to_owned(),
        },
        cover,
    ))
}

fn top_songs<'shelf>(shelves: &[&'shelf Value]) -> (Vec<STrack>, Option<&'shelf str>) {
    shelves
        .iter()
        .find_map(|shelf| {
            let tracks = tracks_in(&shelf["contents"]);
            (!tracks.is_empty()).then(|| {
                let playlist = renderers(&shelf["title"], "browseEndpoint")
                    .into_iter()
                    .chain(renderers(&shelf["bottomEndpoint"], "browseEndpoint"))
                    .filter_map(|endpoint| endpoint["browseId"].as_str())
                    .find(|id| id.starts_with("VL"));
                (tracks, playlist)
            })
        })
        .unwrap_or_default()
}

fn recent_tracks(http: &CHttpClient, contents: &Value) -> Result<Vec<STrack>> {
    let mut releases: Vec<_> = renderers(contents, "musicCarouselShelfRenderer")
        .into_iter()
        .flat_map(|shelf| entries(&shelf["contents"]))
        .filter_map(|entry| release(&entry["musicTwoRowItemRenderer"]))
        .collect();
    releases.sort_by_key(|(_, year)| std::cmp::Reverse(*year));
    let mut albums = HashSet::new();
    let mut songs = HashSet::new();
    let mut tracks = Vec::new();
    for (album, _) in releases
        .into_iter()
        .filter(|(id, _)| albums.insert(*id))
        .take(RECENT_RELEASES)
    {
        let page = browse(http, json!({"browseId": album}))?;
        tracks.extend(
            tracks_in(&page["contents"])
                .into_iter()
                .filter(|track| songs.insert(track.id.clone())),
        );
        if tracks.len() >= RECENT_TRACKS {
            break;
        }
    }
    tracks.truncate(RECENT_TRACKS);
    Ok(tracks)
}

fn release(entry: &Value) -> Option<(&str, u32)> {
    let id = entry["navigationEndpoint"]["browseEndpoint"]["browseId"].as_str()?;
    if !id.starts_with("MPRE") || !valid_id(id) {
        return None;
    }
    let year = entries(&entry["subtitle"]["runs"])
        .iter()
        .filter_map(|run| run["text"].as_str()?.parse::<u32>().ok())
        .next_back()
        .unwrap_or_default();
    Some((id, year))
}

fn renderers<'reply>(node: &'reply Value, key: &str) -> Vec<&'reply Value> {
    fn visit<'reply>(node: &'reply Value, key: &str, found: &mut Vec<&'reply Value>, depth: usize) {
        if depth == 0 {
            return;
        }
        match node {
            Value::Object(fields) => {
                if let Some(value) = fields.get(key) {
                    found.push(value);
                }
                fields
                    .values()
                    .for_each(|value| visit(value, key, found, depth - 1));
            }
            Value::Array(values) => values
                .iter()
                .for_each(|value| visit(value, key, found, depth - 1)),
            _ => {}
        }
    }
    let mut found = Vec::new();
    visit(node, key, &mut found, MAXIMUM_SEARCH_DEPTH);
    found
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn отличает_канал_исполнителя_от_альбома() {
        let run = |kind| {
            json!({
                "text": "Daft Punk",
                "navigationEndpoint": {"browseEndpoint": {
                    "browseId": "UCRr1xG_2WIDs18a6cIiCxeA",
                    "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": kind}},
                }}
            })
        };
        assert!(artist_reference(&run("MUSIC_PAGE_TYPE_ARTIST")).is_some());
        assert!(artist_reference(&run("MUSIC_PAGE_TYPE_ALBUM")).is_none());
    }

    #[test]
    fn читает_карточки_исполнителей_из_поиска() {
        let renderer = |name, page_type, thumbnail| {
            json!({"musicResponsiveListItemRenderer": {
                "flexColumns": [{"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": name}]}}}],
                "navigationEndpoint": {"browseEndpoint": {
                    "browseId": "UCRr1xG_2WIDs18a6cIiCxeA",
                    "browseEndpointContextSupportedConfigs": {"browseEndpointContextMusicConfig": {"pageType": page_type}},
                }},
                "thumbnail": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [{"url": thumbnail}]}}},
            }})
        };
        let results = artists_in(&json!([
            renderer(
                "Альбом",
                "MUSIC_PAGE_TYPE_ALBUM",
                "https://example.com/album"
            ),
            renderer(
                "Daft Punk",
                "MUSIC_PAGE_TYPE_ARTIST",
                "https://example.com/artist"
            ),
            renderer(
                "Дубликат",
                "MUSIC_PAGE_TYPE_ARTIST",
                "https://example.com/duplicate"
            ),
        ]));
        assert_eq!(results.len(), 1);
        assert_eq!(results[0].s_Reference.s_Name, "Daft Punk");
        assert_eq!(
            results[0].s_Cover.as_deref(),
            Some("https://example.com/artist")
        );
    }

    #[test]
    #[ignore = "Обращается к живому каталогу YouTube Music"]
    fn проверяет_карточку_в_youtube_music() -> Result<()> {
        let http = CHttpClient::default();
        let searches = search(&http, "Daft Punk One More Time")?;
        let track = searches
            .iter()
            .find(|track| {
                track
                    .artists
                    .iter()
                    .any(|artist| artist.s_Name == "Daft Punk")
            })
            .context("Поиск не вернул исполнителя Daft Punk")?;
        let reference = track
            .artists
            .iter()
            .find(|artist| artist.s_Name == "Daft Punk")
            .unwrap();
        let profile = artist_profile(&http, Some(&reference.s_Id), track)?;
        assert!(!profile.s_Recent.is_empty() && !profile.s_Popular.is_empty());
        assert!(!profile.s_Catalog.s_Tracks.is_empty());
        let Some(EArtistCursor::YouTube {
            playlist,
            continuation,
        }) = profile.s_Catalog.s_Next
        else {
            panic!("Каталог должен содержать следующую страницу");
        };
        let next = artist_tracks(&http, &playlist, continuation.as_deref())?;
        assert!(!next.s_Tracks.is_empty());
        assert_ne!(profile.s_Catalog.s_Tracks[0].id, next.s_Tracks[0].id);
        Ok(())
    }
}
