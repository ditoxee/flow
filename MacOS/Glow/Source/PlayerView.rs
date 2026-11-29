use crate::{
    contracts::{ESource, STrack, time_label},
    signal,
    state::{CGlow, EPage, ERepeat, ESide},
    style::*,
    views,
};
use rune::{El, Shape, col, el, row};

const SIDE_WIDTH: f32 = 254.0;
const EXPANDED_SIDE_WIDTH: f32 = 316.0;
const EXPANDED_COVER_SIZE: f32 = 324.0;
const EXPANDED_CONTENT_WIDTH: f32 = 440.0;
const PLAYER_HEIGHT: f32 = 83.0;
const FULL_LENGTH: f64 = 100.0;

#[derive(Clone, Copy, PartialEq, Eq)]
enum ERange {
    Position,
    Volume,
}

pub fn side_panel_button(state: &CGlow) -> El {
    let title = if state.c_IsSideHidden {
        "Показать очередь и текст"
    } else {
        "Скрыть очередь и текст"
    };
    glyph(
        "toggle-side-panel",
        title,
        EIcon::Sidebar,
        !state.c_IsSideHidden,
    )
    .on_press(CGlow::toggle_side_panel)
}

pub fn right(state: &CGlow) -> El {
    let track = state.track();
    let is_expanded = state.c_Page == EPage::Track;
    if state.c_IsSideHidden || !state.has_side_content() {
        return el();
    }
    let panel = col()
        .key("now-playing")
        .w(if is_expanded {
            EXPANDED_SIDE_WIDTH
        } else {
            SIDE_WIDTH
        })
        .h_full()
        .min_h(0.0)
        .pl(12.0)
        .pr(17.0)
        .pt(11.0)
        .gap(11.0);
    let panel = if let Some(track) = track.filter(|_| !is_expanded) {
        panel
            .child(album(state, track))
            .child(track_identity(state, track))
            .child(signal::small_signal(state))
    } else {
        panel
    };
    panel.child(side_tabs(state)).child(side_body(state))
}

pub fn expanded(state: &CGlow) -> El {
    let Some(track) = state.track() else {
        return label(
            "Запустите трек, чтобы открыть плеер",
            14.0,
            470.0,
            SECONDARY,
        );
    };
    col()
        .key("expanded-player")
        .w_full()
        .items_center()
        .gap(12.0)
        .pt(2.0)
        .child(expanded_header(state, track))
        .child(
            picture(state, track.cover.as_deref(), 21.0)
                .size(EXPANDED_COVER_SIZE, EXPANDED_COVER_SIZE),
        )
        .child(
            col()
                .w_full()
                .max_w(EXPANDED_CONTENT_WIDTH)
                .gap(9.0)
                .child(expanded_identity(state, track))
                .child(signal::wide_signal(state))
                .child(expanded_timeline(state))
                .child(col().w_full().items_center().child(transport(state, 52.0)))
                .child(expanded_actions(state, track)),
        )
}

fn expanded_header(state: &CGlow, track: &STrack) -> El {
    let menu = track.clone();
    row()
        .w_full()
        .max_w(EXPANDED_CONTENT_WIDTH)
        .items_center()
        .justify_between()
        .child(
            glyph("collapse-player", "Свернуть плеер", EIcon::Chevron, false).on_press(CGlow::back),
        )
        .child(
            col()
                .items_center()
                .gap(2.0)
                .child(label("Сейчас играет", 13.0, 620.0, PRIMARY))
                .child(
                    label(
                        state.playback_context().unwrap_or(track.source.label()),
                        11.0,
                        470.0,
                        MUTED,
                    )
                    .max_w(300.0)
                    .truncate(),
                ),
        )
        .child(views::track_menu_button("expanded-menu", menu, false))
}

fn expanded_identity(state: &CGlow, track: &STrack) -> El {
    let artist = track.clone();
    row()
        .w_full()
        .gap(8.0)
        .items_center()
        .child(
            col()
                .grow(1.0)
                .min_w(0.0)
                .gap(3.0)
                .child(views::track_title(state, track, 30.0, 670.0))
                .child(
                    action("expanded-artist", "Исполнитель")
                        .h(22.0)
                        .w_full()
                        .items_start()
                        .on_press(move |state: &mut CGlow| state.open_artist(artist.clone()))
                        .child(label(track.artist.clone(), 14.0, 500.0, SECONDARY).truncate()),
                ),
        )
        .child(heart(state, track, "expanded-heart").size(36.0, 36.0))
}

fn expanded_actions(state: &CGlow, track: &STrack) -> El {
    let album = track.clone();
    let mut controls = row().w_full().gap(6.0).items_center().child(
        glyph("track-album", "Альбом", EIcon::Album, false)
            .on_press(move |state: &mut CGlow| state.open_album(album.clone())),
    );
    if track.source == ESource::Yandex {
        controls = controls.child(
            glyph(
                "wave-track",
                "Моя волна по этому треку",
                EIcon::Wave,
                state.is_wave_armed(),
            )
            .on_press(|state: &mut CGlow| state.start_wave(true)),
        );
    }
    controls
        .child(el().grow(1.0))
        .child(icon(EIcon::Volume, 20.0, SECONDARY))
        .child(slider("volume", "Громкость", state.c_Volume, ERange::Volume).w(108.0))
}

fn album(state: &CGlow, track: &STrack) -> El {
    let song = track.clone();
    el().w_full()
        .h(203.0)
        .child(
            action("right-cover", "Открыть трек")
                .w_full()
                .h_full()
                .radius(10.0)
                .child(
                    picture(state, song.cover.as_deref(), 10.0)
                        .w_full()
                        .h_full(),
                )
                .on_press(|state: &mut CGlow| state.go(EPage::Track)),
        )
        .child(
            views::track_menu_button("right-menu", song, true)
                .pin(None, Some(8.0), Some(8.0), None)
                .size(27.0, 27.0),
        )
}

fn track_identity(state: &CGlow, track: &STrack) -> El {
    let artist = track.clone();
    row()
        .w_full()
        .items_center()
        .gap(8.0)
        .child(
            col()
                .grow(1.0)
                .min_w(0.0)
                .gap(3.0)
                .child(views::track_title(state, track, 17.0, 640.0))
                .child(
                    action("current-artist", "Исполнитель")
                        .h(20.0)
                        .w_full()
                        .items_start()
                        .on_press(move |state: &mut CGlow| state.open_artist(artist.clone()))
                        .child(label(track.artist.clone(), 12.0, 480.0, SECONDARY).truncate()),
                ),
        )
        .child(heart(state, track, "right-heart"))
}

fn heart(state: &CGlow, track: &STrack, key: &str) -> El {
    let track = track.clone();
    let icon = if state.is_liked(&track) {
        EIcon::HeartFilled
    } else {
        EIcon::Heart
    };
    glyph(key, "Любимые", icon, false)
        .on_press(move |state: &mut CGlow| state.toggle_like(track.clone()))
}

fn side_tabs(state: &CGlow) -> El {
    row()
        .w_full()
        .h(34.0)
        .padding(3.0)
        .gap(2.0)
        .radius(9.0)
        .fill(color(CONTROL))
        .border(1.0, color(EDGE))
        .children(
            [
                (ESide::Queue, "Очередь", "tab-queue"),
                (ESide::Lyrics, "Текст", "tab-lyrics"),
            ]
            .map(|(side, title, key)| {
                let selected = side == state.c_Side;
                action(key, title)
                    .grow(1.0)
                    .h(26.0)
                    .radius(7.0)
                    .fill(if selected {
                        color(SELECTED)
                    } else {
                        rune::Color::TRANSPARENT
                    })
                    .on_press(move |state: &mut CGlow| state.set_side(side))
                    .child(label(
                        title,
                        12.0,
                        if selected { 620.0 } else { 470.0 },
                        if selected { PRIMARY } else { SECONDARY },
                    ))
            }),
        )
}

fn side_body(state: &CGlow) -> El {
    let page = if state.c_Side == ESide::Queue {
        queue(state)
    } else {
        lyrics(state)
    };
    col()
        .key("right-scroll")
        .w_full()
        .grow(1.0)
        .min_h(0.0)
        .scroll(rune::ScrollSpec::default())
        .child(page)
}

fn queue(state: &CGlow) -> El {
    let entries = state
        .c_Queue
        .iter()
        .enumerate()
        .skip(state.c_Index + 1)
        .take(64);
    let mut content = col().w_full().gap(3.0);
    if !state.c_ManualQueue.is_empty() {
        content = content.child(manual_queue(state));
    }
    if state.c_Index + 1 >= state.c_Queue.len() && state.c_ManualQueue.is_empty() {
        return content.child(label("Очередь закончилась", 12.0, 450.0, MUTED));
    }
    if state.c_Index + 1 >= state.c_Queue.len() {
        return content;
    }
    content
        .child(label("Далее", 13.0, 630.0, PRIMARY))
        .children(entries.map(|(index, track)| views::queue_line(state, index, track)))
}

fn manual_queue(state: &CGlow) -> El {
    col()
        .w_full()
        .gap(3.0)
        .pb(8.0)
        .child(
            row()
                .w_full()
                .items_center()
                .justify_between()
                .child(label("Добавлено в очередь", 13.0, 630.0, PRIMARY))
                .child(
                    action("clear-manual-queue", "Очистить ручную очередь")
                        .px(5.0)
                        .h(26.0)
                        .child(label("Очистить", 11.0, 510.0, SECONDARY))
                        .on_press(|state: &mut CGlow| state.c_ManualQueue.clear()),
                ),
        )
        .children(
            state
                .c_ManualQueue
                .iter()
                .enumerate()
                .map(|(index, track)| views::manual_line(state, index, track)),
        )
}

fn lyrics(state: &CGlow) -> El {
    if state.c_AreLyricsPending {
        return label("Ищем текст песни…", 13.0, 460.0, MUTED);
    }
    if let Some(error) = &state.c_LyricsError {
        return col()
            .w_full()
            .gap(8.0)
            .child(
                label(
                    format!("Не удалось загрузить текст. {error}"),
                    13.0,
                    460.0,
                    MUTED,
                )
                .wrap(),
            )
            .child(
                views::pill("retry-lyrics", "Повторить", EIcon::Repeat)
                    .on_press(CGlow::request_lyrics),
            );
    }
    let Some(lyrics) = &state.c_Lyrics else {
        return label("Текст песни не найден", 13.0, 460.0, MUTED);
    };
    let active = lyrics.active_line(state.c_Position);
    if let Some(active) = active {
        let start = active.saturating_sub(2);
        let end = (active + 7).min(lyrics.lines.len());
        return col()
            .gap(6.0)
            .children((start..end).map(|index| lyric_line(state, index)));
    }
    col().gap(6.0).children(
        lyrics
            .lines
            .iter()
            .map(|line| label(line.text.clone(), 14.0, 500.0, PRIMARY).wrap()),
    )
}

fn lyric_line(state: &CGlow, index: usize) -> El {
    let Some(lyrics) = &state.c_Lyrics else {
        return el();
    };
    let line = &lyrics.lines[index];
    let active = lyrics.active_line(state.c_Position) == Some(index);
    let time = line.seconds.unwrap_or_default();
    action(&format!("lyric-{index}"), &line.text)
        .w_full()
        .min_h(27.0)
        .items_start()
        .on_press(move |state: &mut CGlow| {
            if state.c_Duration > 0.0 {
                state.seek((time / state.c_Duration) as f32);
            }
        })
        .child(
            label(
                line.text.clone(),
                if active { 17.0 } else { 13.0 },
                if active { 630.0 } else { 500.0 },
                if active { PRIMARY } else { MUTED },
            )
            .wrap(),
        )
}

pub fn bottom(state: &CGlow) -> El {
    let Some(track) = state.track().filter(|_| state.c_Page != EPage::Track) else {
        return el();
    };
    row()
        .key("player-bar")
        .w_full()
        .h(PLAYER_HEIGHT)
        .px(20.0)
        .gap(12.0)
        .items_center()
        .child(mini(state, track))
        .child(
            col()
                .grow(1.0)
                .min_w(0.0)
                .items_center()
                .gap(6.0)
                .child(transport(state, 36.0))
                .child(timeline(state)),
        )
        .child(extra(state))
}

fn mini(state: &CGlow, track: &STrack) -> El {
    let menu = track.clone();
    row()
        .w(278.0)
        .gap(5.0)
        .items_center()
        .child(
            action("mini-track", "Открыть трек")
                .h(58.0)
                .grow(1.0)
                .min_w(0.0)
                .on_press(|state: &mut CGlow| state.go(EPage::Track))
                .child(
                    row()
                        .w_full()
                        .gap(9.0)
                        .items_center()
                        .child(picture(state, track.cover.as_deref(), 7.0).size(55.0, 55.0))
                        .child(
                            col()
                                .grow(1.0)
                                .min_w(0.0)
                                .gap(4.0)
                                .child(views::track_title(state, track, 14.0, 610.0))
                                .child(
                                    label(track.artist.clone(), 12.0, 460.0, SECONDARY).truncate(),
                                ),
                        ),
                ),
        )
        .child(heart(state, track, "mini-heart"))
        .child(views::track_menu_button("mini-menu", menu, false))
}

fn transport(state: &CGlow, button_size: f32) -> El {
    let (title, symbol) = if state.c_IsPlaying {
        ("Пауза", EIcon::Pause)
    } else {
        ("Воспроизвести", EIcon::Play)
    };
    let repeat = if state.c_Repeat == ERepeat::One {
        EIcon::RepeatOne
    } else {
        EIcon::Repeat
    };
    row()
        .gap(12.0)
        .items_center()
        .child(
            glyph("shuffle", "Перемешать", EIcon::Shuffle, state.c_IsShuffle)
                .on_press(|state: &mut CGlow| state.c_IsShuffle = !state.c_IsShuffle),
        )
        .child(
            glyph("previous", "Предыдущий трек", EIcon::Previous, false).on_press(CGlow::previous),
        )
        .child(
            action("play", title)
                .size(button_size, button_size)
                .radius(button_size / 2.0)
                .fill(color(PRIMARY))
                .hover_fill(color(WHITE_BUTTON))
                .child(icon(symbol, button_size * 0.52, GRAPHITE))
                .on_press(CGlow::toggle_play),
        )
        .child(glyph("next", "Следующий трек", EIcon::Next, false).on_press(CGlow::next))
        .child(
            glyph("repeat", "Повтор", repeat, state.c_Repeat != ERepeat::Off)
                .on_press(CGlow::switch_repeat),
        )
}

fn progress(state: &CGlow) -> f32 {
    if state.c_Duration > 0.0 {
        (state.c_Position / state.c_Duration) as f32
    } else {
        0.0
    }
}

fn expanded_timeline(state: &CGlow) -> El {
    col()
        .w_full()
        .gap(2.0)
        .child(
            slider(
                "progress",
                "Позиция в треке",
                progress(state),
                ERange::Position,
            )
            .w_full(),
        )
        .child(
            row()
                .w_full()
                .justify_between()
                .child(time(time_label(state.c_Position), SECONDARY))
                .child(time(time_label(state.c_Duration), SECONDARY)),
        )
}

fn timeline(state: &CGlow) -> El {
    row()
        .w_full()
        .max_w(490.0)
        .gap(8.0)
        .items_center()
        .child(time(time_label(state.c_Position), SECONDARY))
        .child(
            slider(
                "progress",
                "Позиция в треке",
                progress(state),
                ERange::Position,
            )
            .grow(1.0),
        )
        .child(time(time_label(state.c_Duration), SECONDARY))
}

fn extra(state: &CGlow) -> El {
    row()
        .w(270.0)
        .gap(7.0)
        .items_center()
        .justify_end()
        .child(
            glyph("my-wave", "Моя волна", EIcon::Wave, state.is_wave_armed())
                .on_press(|state: &mut CGlow| state.start_wave(false)),
        )
        .child(
            glyph(
                "queue-button",
                "Очередь",
                EIcon::Queue,
                !state.c_IsSideHidden,
            )
            .on_press(CGlow::toggle_queue_panel),
        )
        .child(icon(EIcon::Volume, 20.0, SECONDARY))
        .child(slider("volume", "Громкость", state.c_Volume, ERange::Volume).w(108.0))
}

fn slider(key: &str, title: &str, fraction: f32, range: ERange) -> El {
    let update = match range {
        ERange::Position => CGlow::seek,
        ERange::Volume => CGlow::set_volume,
    };
    let fraction = fraction.clamp(0.0, 1.0);
    el().key(key)
        .role("slider")
        .label(title)
        .focusable(true)
        .hit()
        .h(18.0)
        .range_value(f64::from(fraction) * FULL_LENGTH, 0.0, FULL_LENGTH)
        .on_press_tx(move |state: &mut CGlow, tx| {
            if let Some(point) = tx.press_point() {
                update(state, point.x / point.w.max(1.0));
            }
            if range == ERange::Volume {
                state.save_library();
            }
        })
        .on_drag(move |state: &mut CGlow, drag, _| update(state, drag.x / drag.w.max(1.0)))
        .on_drag_end(move |state: &mut CGlow, _, _| {
            if range == ERange::Volume {
                state.save_library();
            }
        })
        .on_set_value(move |state: &mut CGlow, amount, _| {
            update(state, (amount / FULL_LENGTH) as f32);
        })
        .on_step(move |state: &mut CGlow, steps, _| update(state, fraction + 0.03 * steps as f32))
        .shape_with(move |[width, height], _| {
            let y = height * 0.5;
            let position = (width - 8.0).max(0.0) * fraction + 4.0;
            Shape::new()
                .rounded_rect([0.0, y - 1.25, width, 2.5], 1.25, color(EDGE))
                .rounded_rect([0.0, y - 1.25, position, 2.5], 1.25, color(WHITE_BUTTON))
                .rounded_rect(
                    [position - 4.0, y - 4.0, 8.0, 8.0],
                    4.0,
                    color(WHITE_BUTTON),
                )
        })
}
