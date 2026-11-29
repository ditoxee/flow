use super::*;
use anyhow::Result;

impl CGlow {
    pub fn refresh_playlists(&mut self) {
        let Some(account) = &self.c_Account else {
            return;
        };
        if self.c_ArePlaylistsPending {
            return;
        }
        let uid = account.uid.clone();
        let request = self.c_AuthRequest;
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_ArePlaylistsPending = true;
        self.c_PlaylistsError = None;
        self.c_Backend
            .send(move || EEvent::Playlists(request, yandex.playlists(&uid)));
    }

    pub(super) fn receive_playlists(&mut self, result: Result<Vec<SYandexPlaylist>>) {
        self.c_ArePlaylistsPending = false;
        match result {
            Ok(playlists) => {
                for cover in playlists
                    .iter()
                    .filter_map(|playlist| playlist.s_Cover.as_deref())
                {
                    self.request_artwork(cover);
                }
                self.c_Playlists = playlists;
            }
            Err(error) => self.c_PlaylistsError = Some(error.to_string()),
        }
    }

    pub fn open_playlist(&mut self, kind: u64) {
        let Some(account) = &self.c_Account else {
            return;
        };
        let uid = account.uid.clone();
        self.go(EPage::YandexPlaylist(kind));
        if self.c_PlaylistTracks.contains_key(&kind) || !self.c_PendingPlaylists.insert(kind) {
            return;
        }
        self.c_PlaylistErrors.remove(&kind);
        let yandex = self.c_Backend.c_Yandex.clone();
        let request = self.c_AuthRequest;
        self.c_Backend.send(move || {
            EEvent::PlaylistTracks(request, kind, yandex.playlist_tracks(&uid, kind))
        });
    }

    pub(super) fn receive_playlist(&mut self, kind: u64, result: Result<Vec<STrack>>) {
        self.c_PendingPlaylists.remove(&kind);
        match result {
            Ok(tracks) => {
                self.c_PlaylistTracks.insert(kind, tracks);
            }
            Err(error) => {
                self.c_PlaylistErrors.insert(kind, error.to_string());
            }
        }
    }

    pub(super) fn clear_playlists(&mut self) {
        self.c_Playlists.clear();
        self.c_PlaylistTracks.clear();
        self.c_PendingPlaylists.clear();
        self.c_PlaylistErrors.clear();
        self.c_PlaylistsError = None;
        self.c_ArePlaylistsPending = false;
        if matches!(self.c_Page, EPage::YandexPlaylist(_)) {
            self.go(EPage::Playlists);
        }
    }
}
