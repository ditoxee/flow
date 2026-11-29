use crate::{
    state::CGlow,
    style::{PRIMARY, color},
};
use rune::{El, LoopSpec, Shape, col, el, row};
use std::f32::consts::TAU;

const LOGO_ORDER: [usize; 9] = [0, 1, 3, 2, 4, 6, 5, 7, 8];
const HERO_ROWS: usize = 25;
const TRACK_ROWS: usize = 11;

pub fn logo(state: &CGlow) -> El {
    col()
        .key("glow-mark")
        .size(24.0, 24.0)
        .gap(3.0)
        .center()
        .children((0..3).map(|line| {
            row().gap(3.0).children((0..3).map(move |column| {
                let index = line * 3 + column;
                let lamp = el()
                    .key(format!("lamp-{index}"))
                    .size(4.0, 4.0)
                    .radius(2.0)
                    .fill(color(PRIMARY));
                if state.c_IsReducedMotion {
                    return lamp.opacity(if index == 4 { 1.0 } else { 0.64 });
                }
                let lamp = lamp.looping(LoopSpec::opacity(
                    3.0,
                    LOGO_ORDER[index] as f64 * 0.09,
                    0.45,
                    1.0,
                ));
                if state.c_IsPlaying {
                    lamp
                } else {
                    lamp.loop_times(2)
                }
            }))
        }))
}

pub fn hero_pattern(state: &CGlow) -> El {
    let meter = SMeter::from(state);
    el().key("hero-dots")
        .absolute(0.0, 0.0)
        .w_full()
        .h_full()
        .shape_with(move |extent, _| hero_raster(extent, meter))
}

pub fn small_signal(state: &CGlow) -> El {
    track_signal("track-signal", 36.0, state)
}

pub fn wide_signal(state: &CGlow) -> El {
    track_signal("expanded-signal", 62.0, state)
}

fn track_signal(key: &str, height: f32, state: &CGlow) -> El {
    let meter = SMeter::from(state);
    el().key(key)
        .w_full()
        .h(height)
        .shape_with(move |extent, _| track_raster(extent, meter))
}

#[derive(Clone, Copy)]
struct SMeter {
    s_Phase: f32,
    s_Level: f32,
}

impl From<&CGlow> for SMeter {
    fn from(state: &CGlow) -> Self {
        Self {
            s_Phase: state.c_Phase,
            s_Level: state.c_AudioLevel,
        }
    }
}

fn hero_raster([width, height]: [f32; 2], meter: SMeter) -> Shape {
    let columns = (width / 9.0).round().clamp(22.0, 106.0) as usize;
    let span = 0.11 + meter.s_Level * 0.19;
    let motion = meter.s_Phase * 2.1;
    let mut shape = Shape::new();
    for column in 0..columns {
        let x = column as f32 / (columns - 1) as f32;
        let drift = (x * TAU * 1.65 - motion).sin() * span;
        let screen_edge = fade(x, 0.21);
        for line in 0..HERO_ROWS {
            let y = line as f32 / (HERO_ROWS - 1) as f32;
            let center = 0.45 + drift * (0.64 + 0.36 * (x * TAU).cos());
            let first = bell((y - center) / (0.078 + meter.s_Level * 0.08));
            let second = bell((y - (0.47 - drift)) / 0.14) * 0.41;
            let glow = first.max(second) * (0.42 + meter.s_Level * 0.50);
            let alpha = screen_edge * fade(y, 0.22) * glow;
            shape = dot(
                shape,
                [x * width, 0.10 * height + y * 0.74 * height],
                0.85 + glow * 1.18,
                alpha,
            );
        }
    }
    shape
}

fn track_raster([width, height]: [f32; 2], meter: SMeter) -> Shape {
    let columns = (width / 7.0).round().clamp(12.0, 72.0) as usize;
    let mut shape = Shape::new();
    for column in 0..columns {
        let x = column as f32 / (columns - 1) as f32;
        let scale =
            0.10 + 0.16 * meter.s_Level * (0.55 + 0.45 * (x * 21.0 - meter.s_Phase * 3.0).sin());
        let center =
            0.50 + (x * TAU * 1.35 - meter.s_Phase * 2.5).sin() * (0.09 + 0.18 * meter.s_Level);
        let edge = fade(x, 0.24);
        for line in 0..TRACK_ROWS {
            let y = line as f32 / (TRACK_ROWS - 1) as f32;
            let ridge = bell((y - center) / scale);
            let alpha = edge * fade(y, 0.20) * ridge * (0.42 + 0.54 * meter.s_Level);
            shape = dot(shape, [x * width, y * height], 0.72 + ridge * 0.56, alpha);
        }
    }
    shape
}

fn fade(position: f32, inset: f32) -> f32 {
    let amount = (position.min(1.0 - position) / inset).clamp(0.0, 1.0);
    amount * amount * (3.0 - 2.0 * amount)
}

fn bell(value: f32) -> f32 {
    (-value * value).exp()
}

fn dot(shape: Shape, [x, y]: [f32; 2], radius: f32, alpha: f32) -> Shape {
    if alpha <= 0.02 {
        return shape;
    }
    shape.rounded_rect(
        [x - radius, y - radius, radius * 2.0, radius * 2.0],
        radius,
        color(PRIMARY).alpha(alpha),
    )
}
