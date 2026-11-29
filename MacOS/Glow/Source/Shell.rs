use crate::{
    player_view, signal,
    state::{CGlow, EPage},
    style::*,
    views,
};
use rune::{El, ScrollSpec, TextStyle, col, el, row, text_input};

const NAV_WIDTH: f32 = 207.0;
const NAV: [(EPage, EIcon, &str); 7] = [
    (EPage::Home, EIcon::Home, "nav-home"),
    (EPage::Search, EIcon::Search, "nav-search"),
    (EPage::Library, EIcon::Library, "nav-library"),
    (EPage::Playlists, EIcon::Music, "nav-playlists"),
    (EPage::Favorites, EIcon::Heart, "nav-favorites"),
    (EPage::Albums, EIcon::Album, "nav-albums"),
    (EPage::Artists, EIcon::Account, "nav-artists"),
];

pub fn view(state: &CGlow) -> El {
    let layout = col()
        .key("glow-window")
        .w_full()
        .h_full()
        .fill(color(GRAPHITE))
        .child(header(state))
        .children(crate::state::update::banner(state))
        .child(body(state))
        .child(player_view::bottom(state));
    let mut root = el().w_full().h_full().fill(color(GRAPHITE)).child(layout);
    if state.c_IsTrackMenuOpen {
        root = root.child(views::menu_overlay(state));
    }
    if let Some(status) = &state.c_Status {
        root = root.child(
            el().key("status")
                .pin(None, None, Some(19.0), Some(90.0))
                .max_w(320.0)
                .padding(12.0)
                .radius(10.0)
                .fill(color(CONTROL))
                .border(1.0, color(EDGE))
                .child(label(status.clone(), 12.0, 500.0, PRIMARY).wrap()),
        );
    }
    root
}

fn header(state: &CGlow) -> El {
    let mut controls = row().items_center().gap(6.0);
    if state.has_side_content() {
        controls = controls.child(player_view::side_panel_button(state));
    }
    col()
        .w_full()
        .child(el().w_full().h(23.0).window_drag())
        .child(
            row()
                .key("header")
                .w_full()
                .h(45.0)
                .gap(10.0)
                .items_center()
                .pr(16.0)
                .child(brand(state))
                .child(arrows(state))
                .child(el().w(20.0))
                .child(search(state))
                .child(el().grow(1.0))
                .child(
                    glyph("notifications", "Уведомления", EIcon::Bell, false).on_press(
                        |state: &mut CGlow| {
                            if state.c_Status.is_none() {
                                state.status("Новых уведомлений нет");
                            }
                        },
                    ),
                )
                .child(controls.child(account(state))),
        )
}

fn brand(state: &CGlow) -> El {
    row()
        .w(NAV_WIDTH)
        .h(39.0)
        .px(19.0)
        .gap(9.0)
        .items_center()
        .window_drag()
        .child(signal::logo(state))
        .child(label("Glow", 18.0, 675.0, PRIMARY))
}

fn arrows(state: &CGlow) -> El {
    row()
        .gap(5.0)
        .child(
            action("navigation-back", "Назад")
                .size(31.0, 31.0)
                .fill(color(CONTROL))
                .on_press(CGlow::back)
                .opacity(if state.can_back() { 1.0 } else { 0.62 })
                .child(icon(EIcon::Back, 17.0, PRIMARY)),
        )
        .child(
            action("navigation-forward", "Вперёд")
                .size(31.0, 31.0)
                .fill(color(CONTROL))
                .on_press(CGlow::forward)
                .opacity(if state.can_forward() { 1.0 } else { 0.62 })
                .child(icon(EIcon::Forward, 17.0, PRIMARY)),
        )
}

fn search(state: &CGlow) -> El {
    row()
        .key("header-search")
        .w_frac(0.57)
        .min_w(0.0)
        .h(35.0)
        .px(8.0)
        .gap(5.0)
        .radius(10.0)
        .fill(color(CONTROL))
        .border(1.0, color(EDGE))
        .items_center()
        .child(
            glyph("submit-search", "Найти музыку", EIcon::Search, false)
                .size(25.0, 25.0)
                .on_press(CGlow::search),
        )
        .child(
            text_input(&state.c_Search, TextStyle::new(12.5, 500.0))
                .key("search")
                .label("Поиск музыки")
                .single_line()
                .h(29.0)
                .pt(6.0)
                .grow(1.0)
                .min_w(0.0)
                .color(color(PRIMARY))
                .placeholder("Поиск треков и исполнителей", color(SECONDARY))
                .on_edit(|state: &mut CGlow| &mut state.c_Search)
                .on_submit(|state: &mut CGlow, _| state.search()),
        )
        .child(
            el().h(20.0)
                .px(5.0)
                .radius(5.0)
                .center()
                .fill(color(HOVER))
                .child(label("⌘ K", 10.5, 480.0, MUTED)),
        )
}

fn account(_: &CGlow) -> El {
    action("account", "Настройки и аккаунт")
        .w(63.0)
        .h(36.0)
        .radius(18.0)
        .on_press(|state: &mut CGlow| state.go(EPage::Settings))
        .child(
            row()
                .items_center()
                .gap(7.0)
                .child(icon(EIcon::Account, 19.0, SECONDARY))
                .child(icon(EIcon::Chevron, 12.0, PRIMARY)),
        )
}

fn body(state: &CGlow) -> El {
    row()
        .key("content")
        .w_full()
        .grow(1.0)
        .min_h(0.0)
        .items_start()
        .child(sidebar(state))
        .child(
            col()
                .key("main-scroll")
                .grow(1.0)
                .h_full()
                .min_w(0.0)
                .scroll(ScrollSpec::default())
                .child(
                    col()
                        .key(format!("main-{:?}", state.c_Page))
                        .w_full()
                        .px(16.0)
                        .pt(9.0)
                        .pb(7.0)
                        .transition(rune::Transition::none())
                        .child(views::page(state)),
                ),
        )
        .child(player_view::right(state))
}

fn sidebar(state: &CGlow) -> El {
    col()
        .key("sidebar")
        .w(NAV_WIDTH)
        .h_full()
        .min_h(0.0)
        .scroll(ScrollSpec::default())
        .child(
            col()
                .w_full()
                .px(12.0)
                .pt(10.0)
                .gap(4.0)
                .children(NAV.iter().map(|entry| nav_button(state, entry)))
                .child(el().h(12.0))
                .child(sidebar_lists(state)),
        )
}

fn nav_button(state: &CGlow, (page, symbol, key): &(EPage, EIcon, &str)) -> El {
    let target = page.clone();
    let is_selected = state.c_Page == *page;
    action(key, page.title())
        .w_full()
        .h(35.0)
        .radius(8.0)
        .px(12.0)
        .items_start()
        .fill(if is_selected {
            color(SELECTED)
        } else {
            rune::Color::TRANSPARENT
        })
        .hover_fill(color(if is_selected { SELECTED } else { HOVER }))
        .on_press(move |state: &mut CGlow| state.go(target.clone()))
        .child(
            row()
                .gap(10.0)
                .items_center()
                .child(icon(
                    *symbol,
                    18.0,
                    if is_selected { PRIMARY } else { SECONDARY },
                ))
                .child(label(
                    page.title(),
                    13.0,
                    if is_selected { 620.0 } else { 500.0 },
                    PRIMARY,
                )),
        )
}

fn sidebar_lists(state: &CGlow) -> El {
    col()
        .w_full()
        .px(5.0)
        .gap(3.0)
        .child(
            row()
                .h(30.0)
                .w_full()
                .justify_between()
                .items_center()
                .child(label("Плейлисты", 13.0, 600.0, SECONDARY))
                .child(
                    glyph("playlist-plus", "Создать плейлист", EIcon::Plus, false)
                        .size(24.0, 24.0)
                        .on_press(|state: &mut CGlow| {
                            state.go(EPage::Playlists);
                            state.c_IsListFormOpen = true;
                        }),
                ),
        )
        .children(
            state
                .c_Playlists
                .iter()
                .map(|playlist| views::yandex_playlist_row(state, playlist)),
        )
        .children(state.c_Lists.keys().map(|name| {
            let target = name.clone();
            action(&format!("rail-{name}"), name)
                .w_full()
                .h(33.0)
                .items_start()
                .px(5.0)
                .on_press(move |state: &mut CGlow| state.go(EPage::Playlist(target.clone())))
                .child(label(name, 12.5, 510.0, PRIMARY).truncate())
        }))
}
