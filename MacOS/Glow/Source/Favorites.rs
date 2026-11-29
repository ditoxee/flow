use super::*;
use anyhow::Result;

impl CGlow {
    pub fn is_liked(&self, track: &STrack) -> bool {
        self.c_LikedKeys.contains(&track.key())
    }

    pub fn favorite_source(&mut self, source: Option<ESource>) {
        if self.c_FavoriteSource != source {
            self.c_FavoriteSource = source;
            self.rebuild_favorites();
        }
    }

    pub(super) fn rebuild_favorites(&mut self) {
        let mut keys = HashSet::new();
        self.c_FavoriteRows = self
            .c_Library
            .yandex_likes
            .iter()
            .chain(&self.c_Library.likes)
            .filter(|track| {
                keys.insert(track.key())
                    && self
                        .c_FavoriteSource
                        .is_none_or(|source| track.source == source)
            })
            .cloned()
            .collect();
        self.c_LikedKeys = keys;
        self.c_FavoritesVersion += 1;
    }

    pub fn refresh_likes(&mut self) {
        let Some(account) = &self.c_Account else {
            return;
        };
        if self.c_AreLikesPending || !self.c_LikeRequests.is_empty() {
            return;
        }
        let request = self.c_AuthRequest;
        let uid = account.uid.clone();
        let yandex = self.c_Backend.c_Yandex.clone();
        self.c_AreLikesPending = true;
        self.c_LikesError = None;
        self.c_Backend
            .send(move || EEvent::Likes(request, yandex.likes(&uid)));
    }

    pub(super) fn receive_likes(&mut self, result: Result<Vec<STrack>>) {
        self.c_AreLikesPending = false;
        match result {
            Ok(likes) => {
                self.c_Library.yandex_likes = likes;
                self.rebuild_favorites();
                self.save_library();
            }
            Err(error) => self.c_LikesError = Some(error.to_string()),
        }
    }

    pub fn toggle_like(&mut self, track: STrack) {
        let should_like = !self.is_liked(&track);
        if track.source == ESource::Yandex
            && let Some(account) = &self.c_Account
        {
            if self.c_AreLikesPending {
                self.status("Подождите, пока обновятся любимые треки Яндекса");
                return;
            }
            if !self.c_LikeRequests.insert(track.key()) {
                return;
            }
            let request = self.c_AuthRequest;
            let uid = account.uid.clone();
            let yandex = self.c_Backend.c_Yandex.clone();
            self.c_Backend.send(move || {
                let result = yandex.set_like(&uid, &track.id, should_like);
                EEvent::Like(request, track, should_like, result)
            });
            return;
        }
        update_liked_tracks(&mut self.c_Library.likes, &track, should_like);
        if !should_like {
            update_liked_tracks(&mut self.c_Library.yandex_likes, &track, false);
        }
        self.rebuild_favorites();
        self.save_library();
    }

    pub(super) fn receive_like(&mut self, track: STrack, is_liked: bool, result: Result<()>) {
        self.c_LikeRequests.remove(&track.key());
        if let Err(error) = result {
            self.status(format!("Не удалось изменить любимые Яндекса: {error}"));
            return;
        }
        update_liked_tracks(&mut self.c_Library.likes, &track, false);
        update_liked_tracks(&mut self.c_Library.yandex_likes, &track, is_liked);
        self.rebuild_favorites();
        self.save_library();
    }
}

fn update_liked_tracks(tracks: &mut Vec<STrack>, track: &STrack, is_liked: bool) {
    tracks.retain(|candidate| !(candidate.source == track.source && candidate.id == track.id));
    if is_liked {
        tracks.insert(0, track.clone());
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn различает_источники_и_скрывает_дубли_яндекса() {
        let mut glow = CGlow::default();
        let yandex = STrack {
            id: "123".into(),
            source: ESource::Yandex,
            ..Default::default()
        };
        let youtube = STrack {
            source: ESource::YouTube,
            ..yandex.clone()
        };
        glow.c_Library.yandex_likes.push(yandex.clone());
        glow.c_Library.likes = vec![yandex.clone(), youtube.clone()];
        glow.rebuild_favorites();

        assert_eq!(glow.c_FavoriteRows.len(), 2);
        glow.favorite_source(Some(ESource::YouTube));
        assert_eq!(glow.c_FavoriteRows[0].key(), youtube.key());
        assert!(glow.is_liked(&yandex));
    }
}
