use objc2_cf_network::{
    CFNetworkCopyProxiesForURL, CFNetworkCopySystemProxySettings, kCFProxyHostNameKey,
    kCFProxyPortNumberKey, kCFProxyTypeHTTP, kCFProxyTypeHTTPS, kCFProxyTypeKey, kCFProxyTypeSOCKS,
};
use objc2_core_foundation::{CFDictionary, CFNumber, CFString, CFType, CFURL};
use url::Url;

pub fn system_proxy(url: &Url) -> Option<Url> {
    let address = CFURL::from_string(None, &CFString::from_str(url.as_str()), None)?;
    // CFNetwork возвращает системные настройки и список словарей с прокси для конкретного URL.
    let settings = unsafe { CFNetworkCopySystemProxySettings() }?;
    let proxies = unsafe { CFNetworkCopyProxiesForURL(&address, &settings) };
    let dictionaries = unsafe { proxies.cast_unchecked::<CFDictionary>() };
    let first = dictionaries.get(0)?;
    proxy_address(&first)
}

fn proxy_address(proxy: &CFDictionary) -> Option<Url> {
    // Ключи CFNetwork — строки, значения проверяются по их фактическим типам.
    let proxy = unsafe { proxy.cast_unchecked::<CFString, CFType>() };
    let kind = proxy.get(unsafe { kCFProxyTypeKey })?;
    let kind = kind.downcast_ref::<CFString>()?;
    let scheme = unsafe {
        if kind == kCFProxyTypeHTTP || kind == kCFProxyTypeHTTPS {
            "http"
        } else if kind == kCFProxyTypeSOCKS {
            "socks5"
        } else {
            return None;
        }
    };
    let host = proxy.get(unsafe { kCFProxyHostNameKey })?;
    let host = host.downcast_ref::<CFString>()?.to_string();
    let port = proxy.get(unsafe { kCFProxyPortNumberKey })?;
    let port = u16::try_from(port.downcast_ref::<CFNumber>()?.as_i32()?).ok()?;
    let mut result = Url::parse(&format!("{scheme}://localhost")).ok()?;
    result.set_host(Some(&host)).ok()?;
    result.set_port(Some(port)).ok()?;
    Some(result)
}
