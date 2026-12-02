use std::collections::HashMap;
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::Duration;

use diting_upstream_core::framing::{dot_response_length, encode_length_prefixed, DotLength};
use diting_upstream_core::pool::{Acquired, DotPool};
use diting_upstream_core::tuning::TUNING;
use rustls::pki_types::ServerName;
use rustls::ClientConfig;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;
use tokio::time::timeout;
use tokio_rustls::client::TlsStream;
use tokio_rustls::TlsConnector;

use crate::resolver::dial::Dialer;

const DOT_RETRY_LIMIT: u32 = 1;

#[derive(Default)]
struct Pooled {
    streams: HashMap<u64, TlsStream<TcpStream>>,
    next_id: u64,
}

pub struct DotClient {
    config: Arc<ClientConfig>,
    pool: DotPool,
    pooled: Mutex<Pooled>,
}

impl DotClient {
    pub fn new(trust: &crate::resolver::trust::UpstreamTrust) -> Self {
        Self {
            config: trust.client_config(&crate::resolver::trust::DOT_ALPN),
            pool: DotPool::new(),
            pooled: Mutex::new(Pooled::default()),
        }
    }

    pub async fn query(
        &self,
        dialer: &Dialer,
        host: &str,
        port: &str,
        query: &[u8],
    ) -> Result<Vec<u8>, String> {
        let target = dialer.resolve(host, port).await?;
        let key = target.to_string();

        if let Some((id, mut stream)) = self.take(&key) {
            let probe = Duration::from_nanos(TUNING.dot_probe_timeout_ns.max(1) as u64);
            match timeout(probe, exchange(&mut stream, query)).await {
                Ok(Ok(response)) => {
                    self.put(&key, id, stream);
                    return Ok(response);
                }
                _ => drop(stream),
            }
        }

        // DoT 服务器或中间网络偶发在握手后直接关闭连接，重试一次即可恢复；
        // 证书校验、DNS 报文错误等确定性失败不重试。
        let mut last_error = String::new();
        for attempt in 0..=DOT_RETRY_LIMIT {
            let outcome = match self.dial(dialer, host, port).await {
                Ok(stream) => self.exchange_within(&key, stream, query).await,
                Err(error) => Err(error),
            };
            match outcome {
                Ok(response) => return Ok(response),
                Err(error) => {
                    let retry = attempt < DOT_RETRY_LIMIT && retryable_transport(&error);
                    last_error = error;
                    if !retry {
                        break;
                    }
                }
            }
        }
        Err(last_error)
    }

    async fn dial(
        &self,
        dialer: &Dialer,
        host: &str,
        port: &str,
    ) -> Result<TlsStream<TcpStream>, String> {
        let tcp = dialer
            .connect_tcp(host, port)
            .await
            .map_err(|error| format!("DoT dial: {error}"))?;
        let name = ServerName::try_from(host.to_string())
            .map_err(|error| format!("DoT TLS handshake: {error}"))?;
        let budget = Duration::from_nanos(TUNING.query_timeout_dot_ns.max(1) as u64);
        match timeout(
            budget,
            TlsConnector::from(self.config.clone()).connect(name, tcp),
        )
        .await
        {
            Ok(Ok(stream)) => Ok(stream),
            Ok(Err(error)) => Err(format!("DoT TLS handshake: {error}")),
            Err(_) => Err("DoT TLS handshake: timed out".to_string()),
        }
    }

    async fn exchange_within(
        &self,
        key: &str,
        mut stream: TlsStream<TcpStream>,
        query: &[u8],
    ) -> Result<Vec<u8>, String> {
        let budget = Duration::from_nanos(TUNING.query_timeout_dot_ns.max(1) as u64);
        let outcome = timeout(budget, exchange(&mut stream, query)).await;
        match outcome {
            Ok(Ok(response)) => {
                let id = self.register();
                self.put(key, id, stream);
                Ok(response)
            }
            Ok(Err(error)) => Err(error),
            Err(_) => Err("DoT read response: timed out".to_string()),
        }
    }

    fn take(&self, key: &str) -> Option<(u64, TlsStream<TcpStream>)> {
        let mut pooled = self.lock();
        loop {
            match self.pool.acquire(key, crate::resolver::now_ms())? {
                Acquired::Idle(id) => {
                    if let Some(stream) = pooled.streams.remove(&id) {
                        return Some((id, stream));
                    }
                }
                Acquired::Expired(id) => {
                    pooled.streams.remove(&id);
                }
            }
        }
    }

    fn put(&self, key: &str, id: u64, stream: TlsStream<TcpStream>) {
        let mut pooled = self.lock();
        if self.pool.release(key, id, crate::resolver::now_ms()) {
            pooled.streams.insert(id, stream);
        }
    }

    fn register(&self) -> u64 {
        let mut pooled = self.lock();
        pooled.next_id += 1;
        pooled.next_id
    }

    pub fn close_all(&self) {
        {
            let mut pooled = self.lock();
            pooled.streams.clear();
        }
        self.pool.close_all();
    }

    pub fn idle(&self, key: &str) -> u32 {
        self.pool.len(key)
    }

    fn lock(&self) -> MutexGuard<'_, Pooled> {
        self.pooled
            .lock()
            .unwrap_or_else(|error| error.into_inner())
    }
}

/// DoT 服务器或中间网络偶发在握手后直接关闭连接时的可重试错误。
fn retryable_transport(error: &str) -> bool {
    let error = error.to_ascii_lowercase();
    [
        "early eof",
        "unexpected end of file",
        "connection reset",
        "connection aborted",
        "broken pipe",
        "os error 10053",
        "os error 10054",
        "os error 104",
        "os error 32",
    ]
    .iter()
    .any(|marker| error.contains(marker))
}

async fn exchange(stream: &mut TlsStream<TcpStream>, query: &[u8]) -> Result<Vec<u8>, String> {
    let framed = encode_length_prefixed(query);
    stream
        .write_all(&framed)
        .await
        .map_err(|error| format!("DoT write: {error}"))?;

    let mut header = [0u8; 2];
    stream
        .read_exact(&mut header)
        .await
        .map_err(|error| format!("DoT read length: {error}"))?;
    match dot_response_length(&header) {
        Some(DotLength::Valid(length)) => {
            let mut response = vec![0u8; length];
            stream
                .read_exact(&mut response)
                .await
                .map_err(|error| format!("DoT read response: {error}"))?;
            Ok(response)
        }
        Some(DotLength::Invalid(length)) => Err(format!("DoT invalid response length: {length}")),
        None => Err("DoT read length: unreadable header".to_string()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn transient_transport_failures_are_retryable() {
        assert!(retryable_transport("DoT read length: early eof"));
        assert!(retryable_transport(
            "DoT read response: Connection reset by peer (os error 104)"
        ));
        assert!(retryable_transport(
            "DoT write: An existing connection was forcibly closed by the remote host. (os error 10054)"
        ));
    }

    #[test]
    fn deterministic_failures_are_not_retried() {
        assert!(!retryable_transport(
            "DoT TLS handshake: invalid peer certificate: UnknownIssuer"
        ));
        assert!(!retryable_transport("DoT read response: timed out"));
        assert!(!retryable_transport("DoT invalid response length: 3"));
    }
}
