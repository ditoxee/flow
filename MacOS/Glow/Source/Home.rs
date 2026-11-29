use crate::{
    contracts::STrack,
    signal,
    state::{CGlow, EPage},
    style::*,
    views,
};
use rune::{El, col, el, row};

const WAVE_HEIGHT: f32 = 310.0;
const WAVE_BUTTON_SIZE: f32 = 68.0;
const TRACK_PREVIEW_LIMIT: usize = 5;
const PLAYLIST_PREVIEW_LIMIT: usize = 4;

pub fn home(state: &CGlow) -> El {
    let favorites = state
        .c_Library
        .yandex_likes
        .iter()
        .chain(&state.c_Library.likes)
        .take(TRACK_PREVIEW_LIMIT);
    col()
        .w_full()
        .gap(21.0)
        .child(wave(state))
        .child(
            row()
                .w_full()
                .gap(24.0)
                .items_start()
                .child(track_section(
                    state,
                    EPage::Recents,
                    state.c_Recent.iter().take(TRACK_PREVIEW_LIMIT),
                    "Здесь появятся прослушанные треки",
                ))
                .child(track_section(
                    state,
                    EPage::Favorites,
                    favorites,
                    "Отметьте трек сердечком, чтобы сохранить его",
                )),
        )
        .child(playlists(state))
}

fn wave(state: &CGlow) -> El {
    el().key("personal-wave")
        .w_full()
        .h(WAVE_HEIGHT)
        .child(signal::hero_pattern(state))
        .child(
            col()
                .w_full()
                .h_full()
                .center()
                .gap(13.0)
                .child(wave_control(state))
                .child(label("Моя волна", 32.0, 650.0, PRIMARY)),
        )
}

fn wave_control(state: &CGlow) -> El {
    let (title, symbol) = if state.c_Account.is_none() {
        ("Подключить Яндекс Музыку", EIcon::Play)
    } else if state.is_personal_wave_loading() {
        ("Подбираем треки", EIcon::Wave)
    } else if state.is_personal_wave_playing() && state.c_IsPlaying {
        ("Приостановить Мою волну", EIcon::Pause)
    } else {
        ("Включить Мою волну", EIcon::Play)
    };
    action("start-personal-wave", title)
        .size(WAVE_BUTTON_SIZE, WAVE_BUTTON_SIZE)
        .radius(WAVE_BUTTON_SIZE / 2.0)
        .fill(color(WHITE_BUTTON))
        .hover_fill(color(PRIMARY))
        .child(icon(symbol, 31.0, GRAPHITE))
        .on_press(CGlow::toggle_personal_wave)
}

fn track_section<'a>(
    state: &CGlow,
    page: EPage,
    tracks: impl Iterator<Item = &'a STrack>,
    empty: &str,
) -> El {
    let mut tracks = tracks.peekable();
    let section = col().grow(1.0).min_w(0.0).gap(7.0).child(heading(page));
    if tracks.peek().is_none() {
        return section.child(label(empty, 12.0, 470.0, MUTED).wrap());
    }
    section.children(tracks.map(|track| views::track_row(state, track, true)))
}

fn playlists(state: &CGlow) -> El {
    let section = col().w_full().gap(7.0).child(heading(EPage::Playlists));
    if state.c_Playlists.is_empty() && state.c_Lists.is_empty() {
        let status = if state.c_ArePlaylistsPending {
            "Загружаем плейлисты…"
        } else {
            "Здесь появятся ваши плейлисты"
        };
        return section.child(label(status, 12.0, 470.0, MUTED));
    }
    section
        .children(
            state
                .c_Lists
                .iter()
                .take(PLAYLIST_PREVIEW_LIMIT)
                .map(|(name, tracks)| views::user_playlist(name, tracks.len(), false)),
        )
        .children(
            state
                .c_Playlists
                .iter()
                .take(PLAYLIST_PREVIEW_LIMIT)
                .map(|playlist| views::yandex_playlist_row(state, playlist)),
        )
}

fn heading(page: EPage) -> El {
    let key = match page {
        EPage::Recents => "open-recents",
        EPage::Favorites => "open-favorites",
        _ => "open-playlists",
    };
    row()
        .w_full()
        .h(28.0)
        .items_center()
        .justify_between()
        .child(label(page.title(), 18.0, 640.0, PRIMARY))
        .child(
            action(key, "Смотреть всё")
                .h(25.0)
                .px(5.0)
                .on_press(move |state: &mut CGlow| state.go(page.clone()))
                .child(label("Смотреть всё", 11.0, 510.0, SECONDARY)),
        )
}
