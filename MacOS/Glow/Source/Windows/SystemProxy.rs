use crate::win_rt::CWinRt;
use url::Url;
use windows::{
    Foundation::Uri, Networking::Connectivity::NetworkInformation,
    Win32::System::WinRT::RO_INIT_MULTITHREADED, core::HSTRING,
};

/// Определяет системный прокси для конкретного адреса в фоновом потоке.
pub fn system_proxy(url: &Url) -> Option<Url> {
    let _runtime = CWinRt::initialize(RO_INIT_MULTITHREADED).ok()?;
    let address = Uri::CreateUri(&HSTRING::from(url.as_str())).ok()?;
    let configuration = NetworkInformation::GetProxyConfigurationAsync(&address)
        .ok()?
        .join()
        .ok()?;
    configuration
        .ProxyUris()
        .ok()?
        .into_iter()
        .find_map(|proxy| {
            let candidate = Url::parse(&proxy.AbsoluteUri().ok()?.to_string()).ok()?;
            matches!(
                candidate.scheme(),
                "http" | "https" | "socks4" | "socks5" | "socks5h"
            )
            .then_some(candidate)
        })
}
