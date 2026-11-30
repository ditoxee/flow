#![allow(non_snake_case)] // Префиксы полей соответствуют соглашению проекта.
#![cfg_attr(
    all(target_os = "windows", not(debug_assertions), not(test)),
    windows_subsystem = "windows"
)]

#[cfg(target_os = "macos")]
#[path = "AudioMeter.rs"]
mod audio_meter;
#[path = "Backend.rs"]
mod backend;
#[allow(dead_code)]
#[path = "../../Source/Domain/Contracts.rs"]
mod contracts;
#[cfg_attr(target_os = "macos", path = "Credentials.rs")]
#[cfg_attr(target_os = "windows", path = "Windows/Credentials.rs")]
mod credentials;
#[path = "../../Source/Integrations/HttpClient.rs"]
mod http_client;
#[allow(dead_code)]
#[path = "../../Source/Services/Library.rs"]
mod library;
#[path = "Originals.rs"]
mod originals;
#[cfg_attr(target_os = "macos", path = "../../Source/Services/Playback.rs")]
#[cfg_attr(target_os = "windows", path = "Windows/Playback.rs")]
mod playback;
#[path = "State.rs"]
mod state;
#[cfg_attr(target_os = "macos", path = "../../Source/Integrations/SystemProxy.rs")]
#[cfg_attr(target_os = "windows", path = "Windows/SystemProxy.rs")]
mod system_proxy;
#[cfg(target_os = "windows")]
#[path = "Windows/WinRt.rs"]
mod win_rt;
#[allow(dead_code)]
#[path = "../../Source/Integrations/Yandex.rs"]
mod yandex;
#[allow(dead_code)]
#[path = "../../Source/Integrations/YouTube.rs"]
mod youtube;

#[path = "Home.rs"]
mod home;
#[path = "PlayerView.rs"]
mod player_view;
#[path = "Shell.rs"]
mod shell;
#[path = "Signal.rs"]
mod signal;
#[path = "Style.rs"]
mod style;
#[path = "Views.rs"]
mod views;

use rune::{App, AppSpec, Chrome, ColorScheme};
use state::CGlow;

fn main() {
    #[cfg(target_os = "macos")]
    if let Some(result) = state::update::mac_update::run_helper() {
        if let Err(error) = result {
            eprintln!("Не удалось завершить обновление Glow: {error:#}");
            std::process::exit(1);
        }
        return;
    }

    App::new(AppSpec::<CGlow> {
        min_size: Some((1100., 740.)),
        setup: Some(CGlow::setup),
        poll: Some(CGlow::poll),
        on_key: Some(state::keyboard),
        ..AppSpec::new("Glow", (1280., 880.), CGlow::default, render)
    })
    .chrome(chrome())
    .color_scheme(ColorScheme::Dark)
    .run();
}

fn chrome() -> Chrome {
    Chrome {
        full_size_content: cfg!(target_os = "macos"),
        traffic_lights: cfg!(target_os = "macos").then_some((13., 11.)),
        drag_regions: cfg!(target_os = "macos"),
    }
}

fn render(state: &CGlow, _: &mut rune::Cx<CGlow>) -> rune::El {
    shell::view(state)
}
