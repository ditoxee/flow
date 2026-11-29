use crate::state::CGlow;
use rune::{Color, Curve, Easing, El, LineCap, Shape, SurfaceFit, TextStyle, col, el, text};

// Один цвет для окна и всех его областей, включая панель управления.
pub const GRAPHITE: u32 = 0x181a1f;
pub const CONTROL: u32 = 0x23262d;
pub const HOVER: u32 = 0x2c3038;
pub const SELECTED: u32 = 0x353943;
pub const EDGE: u32 = 0x383c45;
pub const PRIMARY: u32 = 0xf0f1f4;
pub const SECONDARY: u32 = 0xb2b5c0;
pub const MUTED: u32 = 0x9599a6;
pub const WHITE_BUTTON: u32 = 0xe4e7ec;
// Цветовые метки сервисов помогают различать источники в длинных списках.
pub const YANDEX_INK: u32 = 0xe3a500;
pub const YOUTUBE_INK: u32 = 0xff536b;

pub fn color(rgb: u32) -> Color {
    let channel = |shift: u32| rune::color::srgb_decode(((rgb >> shift) & 0xff) as f32 / 255.0);
    Color {
        r: channel(16),
        g: channel(8),
        b: channel(0),
        a: 1.0,
    }
}

pub fn label(content: impl Into<String>, size: f32, weight: f32, ink: u32) -> El {
    text(content.into())
        .font(TextStyle::new(size, weight))
        .color(color(ink))
}

pub fn time(content: impl Into<String>, ink: u32) -> El {
    label(content, 11.0, 510.0, ink).font(TextStyle::new(11.0, 510.0).features("'tnum' 1"))
}

pub fn picture(state: &CGlow, address: Option<&str>, radius: f32) -> El {
    let base = el().radius(radius).fill(color(CONTROL));
    match address.and_then(|address| state.c_Images.get(address)) {
        Some(image) => base.pixels_fit(image.pixels(), SurfaceFit::Fill),
        None => base.child(
            el().w_full()
                .h_full()
                .center()
                .child(icon(EIcon::Music, 22.0, MUTED)),
        ),
    }
}

pub fn action(key: &str, title: &str) -> El {
    col()
        .key(key)
        .role("button")
        .label(title)
        .help(title)
        .focusable(true)
        .hit()
        .center()
        .radius(8.0)
        .hover_fill(color(HOVER))
        .focus_ring(1.0, 1.0, color(MUTED))
        .press_scale(0.97)
        .press_motion(
            Curve::tween(0.1, Easing::EASE_OUT),
            Curve::tween(0.16, Easing::EASE_OUT),
        )
}

pub fn glyph(key: &str, name: &str, icon_name: EIcon, selected: bool) -> El {
    action(key, name)
        .size(32.0, 32.0)
        .fill(if selected {
            color(SELECTED)
        } else {
            Color::TRANSPARENT
        })
        .child(icon(
            icon_name,
            18.0,
            if selected { PRIMARY } else { SECONDARY },
        ))
}

#[derive(Clone, Copy)]
pub enum EIcon {
    Home,
    Search,
    Library,
    Heart,
    Download,
    Queue,
    Volume,
    Wave,
    Close,
    Back,
    Forward,
    Account,
    Album,
    More,
    Plus,
    Shuffle,
    Repeat,
    RepeatOne,
    Play,
    Pause,
    Previous,
    Next,
    HeartFilled,
    Bell,
    Music,
    Chevron,
    Check,
    Yandex,
    YouTube,
    Original,
    OriginalUnavailable,
    Sidebar,
    File,
}

pub fn icon(name: EIcon, size: f32, ink: u32) -> El {
    let ink = color(ink);
    let shape = match name {
        EIcon::Home => Shape::new().stroke_svg("M3,10.5L12,3L21,10.5V20A1,1 0 0,1 20,21H15V14H9V21H4A1,1 0 0,1 3,20Z", 1.6, LineCap::Round, ink),
        EIcon::Search => Shape::new().stroke_svg("M18,11A7,7 0 1,1 4,11A7,7 0 1,1 18,11ZM16,16L21,21", 1.6, LineCap::Round, ink),
        EIcon::Library => Shape::new().stroke_svg("M5,3H19A2,2 0 0,1 21,5V19A2,2 0 0,1 19,21H5A2,2 0 0,1 3,19V5A2,2 0 0,1 5,3ZM14,15V7L16.5,8M14,15A2,2 0 1,1 10,15A2,2 0 1,1 14,15Z", 1.6, LineCap::Round, ink),
        EIcon::Heart => Shape::new().stroke_svg("M12,20.5C12,20.5 3,15 3,8.9C3,6.2 5.1,4 7.7,4C9.4,4 11,5 12,6.4C13,5 14.6,4 16.3,4C18.9,4 21,6.2 21,8.9C21,15 12,20.5 12,20.5Z", 1.6, LineCap::Round, ink),
        EIcon::Download => Shape::new().stroke_svg("M21,12A9,9 0 1,1 3,12A9,9 0 1,1 21,12ZM12,7.5V16M8.5,12.5L12,16L15.5,12.5", 1.6, LineCap::Round, ink),
        EIcon::Queue => Shape::new().stroke_svg("M3,6H15M3,12H15M3,18H11M19,16V5L22,6.5", 1.6, LineCap::Round, ink).stroke_svg("M19,16A2,2 0 1,1 15,16A2,2 0 1,1 19,16Z", 1.6, LineCap::Round, ink),
        EIcon::Volume => Shape::new().stroke_svg("M3 9v6h4l5 4V5L7 9H3Zm12 0a4 4 0 0 1 0 6m2-9a8 8 0 0 1 0 12", 1.6, LineCap::Round, ink),
        EIcon::Wave => Shape::new().stroke_svg("M2 12h3l3-6 4 12 4-12 3 6h3", 1.6, LineCap::Round, ink),
        EIcon::Close => Shape::new().stroke_svg("M6,6L18,18M18,6L6,18", 1.6, LineCap::Round, ink),
        EIcon::Back => Shape::new().stroke_svg("M15,18L9,12L15,6", 1.6, LineCap::Round, ink),
        EIcon::Forward => Shape::new().stroke_svg("m9 5 7 7-7 7", 1.6, LineCap::Round, ink),
        EIcon::Account => Shape::new().stroke_svg("M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM4 21v-2a4 4 0 0 1 4-4h8a4 4 0 0 1 4 4v2", 1.6, LineCap::Round, ink),
        EIcon::Album => Shape::new().stroke_svg("M21,12A9,9 0 1,1 3,12A9,9 0 1,1 21,12ZM14.5,12A2.5,2.5 0 1,1 9.5,12A2.5,2.5 0 1,1 14.5,12Z", 1.6, LineCap::Round, ink),
        EIcon::More => Shape::new().stroke_svg("M6.5,12A1.5,1.5 0 1,1 3.5,12A1.5,1.5 0 1,1 6.5,12ZM13.5,12A1.5,1.5 0 1,1 10.5,12A1.5,1.5 0 1,1 13.5,12ZM20.5,12A1.5,1.5 0 1,1 17.5,12A1.5,1.5 0 1,1 20.5,12Z", 1.6, LineCap::Round, ink),
        EIcon::Plus => Shape::new().stroke_svg("M3,6H14M3,11H14M3,16H10M18,13V21M14,17H22", 1.6, LineCap::Round, ink),
        EIcon::Shuffle => Shape::new().stroke_svg("M16,3H21V8M4,20L21,3M21,16V21H16M15,15L21,21M4,4L9,9", 1.6, LineCap::Round, ink),
        EIcon::Repeat => Shape::new().stroke_svg("M17,2L21,6L17,10M3,11V10A4,4 0 0,1 7,6H21M7,22L3,18L7,14M21,13V14A4,4 0 0,1 17,18H3", 1.6, LineCap::Round, ink),
        EIcon::RepeatOne => Shape::new().stroke_svg("M17,2L21,6L17,10M3,11V10A4,4 0 0,1 7,6H21M7,22L3,18L7,14M21,13V14A4,4 0 0,1 17,18H3M11,10.5L12.5,9.5V14.5", 1.6, LineCap::Round, ink),
        EIcon::Play => Shape::new().fill_svg("M8,5V19L19,12Z", ink),
        EIcon::Pause => Shape::new().fill_svg("M7,5H10.5V19H7ZM13.5,5H17V19H13.5Z", ink),
        EIcon::Previous => Shape::new().fill_svg("M5,6H7.5V18H5ZM19,6V18L9,12Z", ink),
        EIcon::Next => Shape::new().fill_svg("M16.5,6H19V18H16.5ZM5,6V18L15,12Z", ink),
        EIcon::HeartFilled => Shape::new().fill_svg("M12,20.5C12,20.5 3,15 3,8.9C3,6.2 5.1,4 7.7,4C9.4,4 11,5 12,6.4C13,5 14.6,4 16.3,4C18.9,4 21,6.2 21,8.9C21,15 12,20.5 12,20.5Z", ink),
        EIcon::Bell => Shape::new().stroke_svg("M5 17h14l-2-3V10a5 5 0 0 0-10 0v4zM10 20a2 2 0 0 0 4 0", 1.6, LineCap::Round, ink),
        EIcon::Music => Shape::new().stroke_svg("M9 17V6l11-2v11M9 17a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0m11-2a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0", 1.6, LineCap::Round, ink),
        EIcon::Chevron => Shape::new().stroke_svg("m6 9 6 6 6-6", 1.6, LineCap::Round, ink),
        EIcon::Check => Shape::new().stroke_svg("m5 12 4 4L19 6", 1.6, LineCap::Round, ink),
        EIcon::Yandex => Shape::new().fill_svg("M12.6,6.2L17.2,7.6V10.2L14.2,9.3V15.2A2.9,2.9 0 1,1 12.6,12.6Z", ink),
        EIcon::YouTube => Shape::new()
            .stroke_svg("M18,12A6,6 0 1,1 6,12A6,6 0 1,1 18,12Z", 1.5, LineCap::Round, ink)
            .fill_svg("M10.3,9.2L15,12L10.3,14.8Z", ink),
        EIcon::Original => Shape::new().stroke_svg("M12 3.75v16.5M4.8 7.875l14.4 8.25M4.8 16.125l14.4-8.25", 2.4, LineCap::Round, ink),
        EIcon::OriginalUnavailable => Shape::new()
            .stroke_svg("M12 3.75V8.5M12 15.5V20.25M4.8 7.875L6.5 8.85M17.5 15.15L19.2 16.125M4.8 16.125L9.1 13.66M14.9 10.34L19.2 7.875", 2.4, LineCap::Round, ink)
            .stroke_svg("M4 3.5L20 20.5", 1.9, LineCap::Round, ink),
        EIcon::Sidebar => Shape::new().stroke_svg("M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm11 0v16m3-12h1m-1 4h1", 1.5, LineCap::Round, ink),
        EIcon::File => Shape::new().stroke_svg("M14 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9m-6-6v6h6l-6-6Z", 1.65, LineCap::Round, ink),
    };
    el().size(size, size).shape(shape.view_box(24.0, 24.0))
}
