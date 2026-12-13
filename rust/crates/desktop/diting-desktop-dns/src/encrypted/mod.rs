pub mod client_id;
mod doh;
mod dot;
pub mod realip;

use std::net::{IpAddr, SocketAddr};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use diting_desktop_core::cert::CertManager;
use tokio::sync::watch;
use tokio::task::JoinHandle;

use crate::server::DnsServer;

pub use client_id::{client_id_from_path, client_id_from_server_name, normalize_doh_path};
pub use realip::{real_client_ip, ReverseProxyConfig};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EncryptedConfig {
    pub listen_address: String,
    pub dot_enabled: bool,
    pub doh_enabled: bool,
    pub dot_port: u16,
    pub doh_port: u16,
    pub doh_path: String,
    pub server_name: String,
    pub reverse_proxy: ReverseProxyConfig,
}

impl Default for EncryptedConfig {
    fn default() -> Self {
        Self {
            listen_address: "0.0.0.0".to_string(),
            dot_enabled: false,
            doh_enabled: false,
            dot_port: 853,
            doh_port: 443,
            doh_path: "/dns-query".to_string(),
            server_name: "dns.lan".to_string(),
            reverse_proxy: ReverseProxyConfig::default(),
        }
    }
}

pub struct EncryptedListeners {
    shutdown: watch::Sender<bool>,
    tasks: Mutex<Vec<JoinHandle<()>>>,
    addresses: Vec<String>,
    dot_address: Option<String>,
    doh_address: Option<String>,
    enabled: AtomicBool,
}

impl EncryptedListeners {
    pub async fn start(
        server: Arc<DnsServer>,
        cert: Arc<CertManager>,
        config: EncryptedConfig,
    ) -> Result<Self, String> {
        let (shutdown, receiver) = watch::channel(false);
        let config = Arc::new(config);
        let mut tasks = Vec::new();
        let mut addresses = Vec::new();
        let mut dot_address = None;
        let mut doh_address = None;
        let mut requested = 0usize;
        let mut started = 0usize;

        if config.dot_enabled {
            requested += 1;
            match dot::start(server.clone(), &cert, config.clone(), receiver.clone()).await {
                Ok((address, task)) => {
                    started += 1;
                    addresses.push(address.clone());
                    dot_address = Some(address);
                    tasks.push(task);
                }
                Err(error) => eprintln!("[加密DNS] DoT 监听器启动失败: {error}"),
            }
        }

        if config.doh_enabled {
            requested += 1;
            match doh::start(server.clone(), &cert, config.clone(), receiver.clone()).await {
                Ok((address, task)) => {
                    started += 1;
                    addresses.push(address.clone());
                    doh_address = Some(address);
                    tasks.push(task);
                }
                Err(error) => eprintln!("[加密DNS] DoH 监听器启动失败: {error}"),
            }
        }

        if requested > 0 && started == 0 {
            return Err("所有加密 DNS 监听器均启动失败".to_string());
        }

        Ok(Self {
            shutdown,
            tasks: Mutex::new(tasks),
            addresses,
            dot_address,
            doh_address,
            enabled: AtomicBool::new(started > 0),
        })
    }

    pub async fn shutdown(&self) {
        if !self.enabled.swap(false, Ordering::SeqCst) {
            return;
        }
        let _ = self.shutdown.send(true);

        tokio::time::sleep(Duration::from_millis(100)).await;
        let mut tasks = {
            let mut guard = self.tasks.lock().unwrap_or_else(|error| error.into_inner());
            std::mem::take(&mut *guard)
        };
        for task in tasks.drain(..) {
            task.abort();
        }
        tokio::task::yield_now().await;
    }

    pub fn enabled(&self) -> bool {
        self.enabled.load(Ordering::SeqCst)
    }

    pub fn addresses(&self) -> Vec<String> {
        self.addresses.clone()
    }

    pub fn dot_address(&self) -> Option<&str> {
        self.dot_address.as_deref()
    }

    pub fn doh_address(&self) -> Option<&str> {
        self.doh_address.as_deref()
    }
}

pub(crate) fn socket_address(host: &str, port: u16) -> Result<String, String> {
    let host = host.trim();
    let host = if host.is_empty() { "0.0.0.0" } else { host };
    let bare = host.trim_start_matches('[').trim_end_matches(']');
    let ip = bare
        .parse::<IpAddr>()
        .map_err(|error| format!("监听地址 {host} 不是合法 IP: {error}"))?;
    Ok(SocketAddr::new(ip, port).to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn addresses_expand_wildcards_and_bracket_ipv6() {
        assert_eq!(socket_address("", 853).unwrap(), "0.0.0.0:853");
        assert_eq!(socket_address("127.0.0.1", 0).unwrap(), "127.0.0.1:0");
        assert_eq!(socket_address("[::]", 853).unwrap(), "[::]:853");
        assert_eq!(socket_address("::1", 853).unwrap(), "[::1]:853");
        assert!(socket_address("localhost", 853).is_err());
    }

    #[test]
    fn default_path_and_ports_are_the_rfc_defaults() {
        let config = EncryptedConfig::default();
        assert_eq!(config.doh_path, "/dns-query");
        assert_eq!(config.dot_port, 853);
        assert_eq!(config.doh_port, 443);
        assert!(!config.reverse_proxy.enabled);
    }

    #[tokio::test]
    async fn shutdown_recovers_from_a_poisoned_task_lock() {
        let (shutdown, _receiver) = watch::channel(false);
        let listeners = EncryptedListeners {
            shutdown,
            tasks: Mutex::new(Vec::new()),
            addresses: Vec::new(),
            dot_address: None,
            doh_address: None,
            enabled: AtomicBool::new(true),
        };

        let poisoned = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            let _guard = listeners.tasks.lock().expect("lock the task list");
            panic!("poison the task list");
        }));
        assert!(poisoned.is_err());
        assert!(listeners.tasks.is_poisoned());

        listeners.shutdown().await;
        assert!(
            !listeners.enabled(),
            "shutdown must survive the poisoned lock"
        );
    }
}
