use super::*;

impl EPage {
    pub fn title(&self) -> &str {
        match self {
            Self::Home => "Главная",
            Self::Search => "Поиск",
            Self::SearchTracks(source) => source.label(),
            Self::Library => "Моя музыка",
            Self::Playlists => "Плейлисты",
            Self::Favorites => "Любимые",
            Self::Recents => "Недавно слушали",
            Self::Albums => "Альбомы",
            Self::Artists => "Исполнители",
            Self::Settings => "Настройки",
            Self::YandexPlaylist(_) => "Плейлист Яндекс Музыки",
            Self::Playlist(name) => name,
            Self::Album => "Альбом",
            Self::Artist => "Исполнитель",
            Self::Track => "Сейчас играет",
            Self::Downloads => "Загрузки",
        }
    }
}

impl CGlow {
    pub fn go(&mut self, page: EPage) {
        if self.c_Page != page {
            self.c_Back.push(std::mem::replace(&mut self.c_Page, page));
            self.c_Forward.clear();
        }
        self.c_IsTrackMenuOpen = false;
    }

    pub fn can_back(&self) -> bool {
        !self.c_Back.is_empty()
    }
    pub fn can_forward(&self) -> bool {
        !self.c_Forward.is_empty()
    }

    pub fn back(&mut self) {
        if let Some(page) = self.c_Back.pop() {
            self.c_Forward
                .push(std::mem::replace(&mut self.c_Page, page));
        }
    }

    pub fn forward(&mut self) {
        if let Some(page) = self.c_Forward.pop() {
            self.c_Back.push(std::mem::replace(&mut self.c_Page, page));
        }
    }

    pub fn search(&mut self) {
        let query = self.c_Search.text.trim().to_owned();
        self.go(EPage::Search);
        self.c_SearchRequest += 1;
        self.c_Results = Default::default();
        self.c_SearchErrors = Default::default();
        self.c_SearchPending = [false; 2];
        self.c_ArtistSearch = Default::default();
        if query.is_empty() {
            return;
        }
        if let Some(track) = youtube::from_address(&query) {
            self.c_Results[1] = vec![track];
            return;
        }
        self.c_SearchPending = [true; 2];
        self.c_ArtistSearch = [ESearchArtists::Pending, ESearchArtists::Pending];
        self.c_Backend.search(self.c_SearchRequest, query);
    }

    pub(super) fn receive_search_artists(
        &mut self,
        source: ESource,
        result: anyhow::Result<Vec<SArtistSearchResult>>,
    ) {
        self.c_ArtistSearch[usize::from(source == ESource::YouTube)] = match result {
            Ok(artists) => ESearchArtists::Found(artists),
            Err(error) => ESearchArtists::Failed(error.to_string()),
        };
    }

    pub(super) fn receive_search(&mut self, source: ESource, result: anyhow::Result<Vec<STrack>>) {
        let index = usize::from(source == ESource::YouTube);
        self.c_SearchPending[index] = false;
        match result {
            Ok(tracks) => {
                self.queue_art(&tracks);
                self.c_Results[index] = tracks;
            }
            Err(error) => self.c_SearchErrors[index] = Some(error.to_string()),
        }
    }

    pub fn open_album(&mut self, track: STrack) {
        let title = track
            .album_title
            .clone()
            .unwrap_or_else(|| track.title.clone());
        self.prepare_detail(EPage::Album, title.clone());
        self.c_Album = None;
        if track.source == ESource::Yandex
            && let Some(id) = track.album_id
        {
            let request = self.c_DetailRequest;
            let yandex = self.c_Backend.c_Yandex.clone();
            self.c_Backend
                .send(move || EEvent::Album(request, yandex.album(&id)));
            return;
        }
        let mut tracks: Vec<_> = self
            .music()
            .into_iter()
            .filter(|song| song.album_title.as_deref() == Some(title.as_str()))
            .collect();
        if tracks.is_empty() {
            tracks.push(track.clone());
        }
        self.receive_album(Ok(SAlbum {
            id: title.clone(),
            title,
            artist: track.artist,
            artists: track.artists,
            cover: track.cover,
            year: None,
            tracks,
        }));
    }

    pub(super) fn receive_album(&mut self, result: anyhow::Result<SAlbum>) {
        self.c_IsDetailPending = false;
        match result {
            Ok(album) => {
                self.queue_art(&album.tracks);
                self.c_Album = Some(album);
            }
            Err(error) => self.c_DetailError = Some(error.to_string()),
        }
    }

    pub fn open_artist(&mut self, track: STrack) {
        self.prepare_artist(track.artist.clone());
        if track.source == ESource::Local {
            let tracks: Vec<_> = self
                .music()
                .into_iter()
                .filter(|song| song.artist == track.artist)
                .collect();
            let reference = SArtistReference {
                s_Id: track.artist.clone(),
                s_Name: track.artist,
            };
            self.receive_artist(Ok(Box::new(SArtistProfile {
                s_Reference: reference,
                s_Source: ESource::Local,
                s_Cover: track.cover,
                s_Popular: tracks.clone(),
                s_Recent: Vec::new(),
                s_Catalog: SArtistTracks {
                    s_Tracks: tracks,
                    s_Next: None,
                },
            })));
            return;
        }
        let request = self.c_DetailRequest;
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_Backend.send(move || {
            let id = track.artists.first().map(|artist| artist.s_Id.as_str());
            let result = match track.source {
                ESource::Yandex => yandex.artist(id, &track),
                _ => youtube::artist_profile(&yandex.c_Http, id, &track),
            };
            EEvent::Artist(request, result.map(Box::new))
        });
    }

    pub fn open_search_artist(&mut self, source: ESource, artist: SArtistReference) {
        self.prepare_artist(artist.s_Name);
        let request = self.c_DetailRequest;
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_Backend.send(move || {
            let result = match source {
                ESource::Yandex => yandex.artist_by_id(&artist.s_Id),
                ESource::YouTube => youtube::artist_profile_by_id(&yandex.c_Http, &artist.s_Id),
                ESource::Local => Err(anyhow::anyhow!(
                    "Локальный исполнитель отсутствует в поиске"
                )),
            };
            EEvent::Artist(request, result.map(Box::new))
        });
    }

    fn prepare_artist(&mut self, name: String) {
        self.prepare_detail(EPage::Artist, name);
        self.c_Artist = None;
    }

    pub(super) fn receive_artist(&mut self, result: anyhow::Result<Box<SArtistProfile>>) {
        self.c_IsDetailPending = false;
        match result {
            Ok(profile) => {
                self.queue_art(&profile.s_Catalog.s_Tracks);
                self.c_Artist = Some(profile);
            }
            Err(error) => self.c_DetailError = Some(error.to_string()),
        }
    }

    pub fn more_artist(&mut self) {
        if self.c_IsDetailPending {
            return;
        }
        let Some(cursor) = self
            .c_Artist
            .as_ref()
            .and_then(|artist| artist.s_Catalog.s_Next.clone())
        else {
            return;
        };
        self.c_IsDetailPending = true;
        let request = self.c_DetailRequest;
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_Backend.send(move || {
            EEvent::ArtistPage(
                request,
                match cursor {
                    EArtistCursor::Yandex { artist_id, page } => {
                        yandex.artist_tracks(&artist_id, page)
                    }
                    EArtistCursor::YouTube {
                        playlist,
                        continuation,
                    } => youtube::artist_tracks(&yandex.c_Http, &playlist, continuation.as_deref()),
                },
            )
        });
    }

    pub(super) fn receive_artist_page(&mut self, result: anyhow::Result<SArtistTracks>) {
        self.c_IsDetailPending = false;
        match result {
            Ok(page) => {
                self.queue_art(&page.s_Tracks);
                if let Some(artist) = self.c_Artist.as_mut() {
                    artist.s_Catalog.s_Tracks.extend(page.s_Tracks);
                    artist.s_Catalog.s_Next = page.s_Next;
                }
            }
            Err(error) => self.status(error.to_string()),
        }
    }

    fn prepare_detail(&mut self, page: EPage, title: String) {
        self.go(page);
        self.c_DetailRequest += 1;
        self.c_DetailTitle = title;
        self.c_DetailError = None;
        self.c_IsDetailPending = true;
    }

    pub fn create_playlist(&mut self) {
        let name = self
            .c_ListName
            .text
            .trim()
            .chars()
            .take(80)
            .collect::<String>();
        if name.is_empty() {
            self.status("Введите название плейлиста");
            return;
        }
        self.c_Lists.entry(name.clone()).or_default();
        self.c_IsListFormOpen = false;
        self.c_ListName = TextEdit::default();
        self.save_prefs();
        if self.c_IsChoosingList {
            self.add_to_playlist(&name);
        }
        self.go(EPage::Playlist(name));
    }

    pub fn add_to_playlist(&mut self, name: &str) {
        let Some(track) = self.c_MenuTrack.take().or_else(|| self.track().cloned()) else {
            return;
        };
        let Some(list) = self.c_Lists.get_mut(name) else {
            return;
        };
        if !list.iter().any(|candidate| candidate.key() == track.key()) {
            list.push(track);
        }
        self.c_IsChoosingList = false;
        self.save_prefs();
        self.status(format!("Добавлено в «{name}»"));
    }

    pub fn music(&self) -> Vec<STrack> {
        let mut seen = HashSet::new();
        self.c_Library
            .local
            .iter()
            .chain(&self.c_Library.likes)
            .chain(&self.c_Library.yandex_likes)
            .chain(&self.c_Library.downloads)
            .filter(|track| seen.insert(track.key()))
            .cloned()
            .collect()
    }
}
