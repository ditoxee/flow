use anyhow::{Result, bail, ensure};
use serde_json::Value;
use std::time::Duration;
use std::{
    collections::HashMap,
    io::Read,
    sync::{Arc, Mutex},
};
use url::Url;

const TIMEOUT: Duration = Duration::from_secs(12);
const MAXIMUM_RESPONSE_BYTES: u64 = 24 * 1024 * 1024;
#[cfg(target_os = "macos")]
const USER_AGENT: &str = "YClient/0.1 (macOS)";
#[cfg(target_os = "windows")]
const USER_AGENT: &str = "YClient/0.1 (Windows)";

#[derive(Debug)]
pub struct SHttpStatus(pub u16);

impl std::fmt::Display for SHttpStatus {
    fn fmt(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        write!(formatter, "Сервис вернул HTTP {}", self.0)
    }
}

impl std::error::Error for SHttpStatus {}

type SProxyAgents = (ureq::Agent, ureq::Agent);

#[derive(Clone)]
pub struct CHttpClient {
    c_Public: ureq::Agent,
    c_Private: ureq::Agent,
    c_ProxyAgents: Arc<Mutex<HashMap<String, SProxyAgents>>>,
}

impl Default for CHttpClient {
    fn default() -> Self {
        Self {
            c_Public: Self::agent(4).build(),
            c_Private: Self::agent(0).build(),
            c_ProxyAgents: Arc::default(),
        }
    }
}

impl CHttpClient {
    fn agent(redirects: u32) -> ureq::AgentBuilder {
        ureq::AgentBuilder::new()
            .timeout(TIMEOUT)
            .redirects(redirects)
            .user_agent(USER_AGENT)
    }

    fn agents(&self, url: &Url) -> SProxyAgents {
        let direct = || (self.c_Public.clone(), self.c_Private.clone());
        // У Яндекс Музыки доступ зависит от региона исходящего соединения.
        // На этой сети её API отвечает напрямую, а через системный прокси возвращает 403.
        if matches!(
            url.host_str(),
            Some("api.music.yandex.net" | "oauth.yandex.ru")
        ) {
            return direct();
        }
        let Some(proxy) = crate::system_proxy::system_proxy(url) else {
            return direct();
        };
        let Ok(mut agents) = self.c_ProxyAgents.lock() else {
            return direct();
        };
        if let Some(current) = agents.get(proxy.as_str()) {
            return current.clone();
        }
        let Ok(proxy_config) = ureq::Proxy::new(proxy.as_str()) else {
            return direct();
        };
        let current = (
            Self::agent(4).proxy(proxy_config.clone()).build(),
            Self::agent(0).proxy(proxy_config).build(),
        );
        agents.insert(proxy.into(), current.clone());
        current
    }

    pub fn proxy_for_url(url: &Url) -> Option<Url> {
        crate::system_proxy::system_proxy(url)
    }

    pub fn get(&self, url: &Url) -> Result<ureq::Response> {
        self.get_with_timeout(url, TIMEOUT)
    }

    /// Запрашивает короткий префикс файла для определения контейнера.
    #[cfg(target_os = "macos")]
    #[allow(dead_code)] // Используется при подготовке оригинальных версий Glow.
    pub fn get_prefix(&self, url: &Url, length: usize) -> Result<ureq::Response> {
        ensure!(
            url.scheme() == "https" && length > 0,
            "Некорректный диапазон аудиофайла"
        );
        let range = format!("bytes=0-{}", length - 1);
        Self::check(
            self.agents(url)
                .0
                .get(url.as_str())
                .set("Range", &range)
                .call(),
        )
    }

    /// Позволяет отвести больше времени на загрузку большого файла.
    pub fn get_with_timeout(&self, url: &Url, timeout: Duration) -> Result<ureq::Response> {
        ensure!(
            url.scheme() == "https",
            "Поддерживаются только HTTPS-запросы"
        );
        let request = self.agents(url).0.get(url.as_str()).timeout(timeout);
        let response = request.clone().call();
        if matches!(
            &response,
            Err(ureq::Error::Status(502..=504, _) | ureq::Error::Transport(_))
        ) {
            return Self::check(request.call());
        }
        Self::check(response)
    }

    pub fn request(&self, method: &str, url: &Url, token: Option<&str>) -> Result<ureq::Request> {
        ensure!(
            url.scheme() == "https",
            "Поддерживаются только HTTPS-запросы"
        );
        let request = self
            .agents(url)
            .1
            .request(method, url.as_str())
            .set("Accept-Language", "ru");
        if let Some(token) = token {
            ensure!(
                url.host_str() == Some("api.music.yandex.net"),
                "Неверный адрес для авторизации"
            );
            return Ok(request.set("Authorization", &format!("OAuth {token}")));
        }
        Ok(request)
    }

    pub fn check(response: Result<ureq::Response, ureq::Error>) -> Result<ureq::Response> {
        match response {
            Ok(response) if (200..300).contains(&response.status()) => Ok(response),
            Ok(response) | Err(ureq::Error::Status(_, response)) => {
                Err(SHttpStatus(response.status()).into())
            }
            Err(ureq::Error::Transport(error)) => bail!("Ошибка сети ({:?})", error.kind()),
        }
    }

    pub fn bytes(response: ureq::Response) -> Result<Vec<u8>> {
        let mut bytes = Vec::new();
        response
            .into_reader()
            .take(MAXIMUM_RESPONSE_BYTES + 1)
            .read_to_end(&mut bytes)?;
        ensure!(
            bytes.len() as u64 <= MAXIMUM_RESPONSE_BYTES,
            "Ответ сервиса слишком большой"
        );
        Ok(bytes)
    }

    pub fn json(response: ureq::Response) -> Result<Value> {
        Ok(serde_json::from_slice(&Self::bytes(response)?)?)
    }
}
