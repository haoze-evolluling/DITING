use std::collections::HashMap;
use std::sync::{Arc, Mutex};

use diting_cert_core::ca::{CertAuthority, IssuedLeaf};
use rustls::crypto::ring;
use rustls::pki_types::{CertificateDer, PrivateKeyDer};
use rustls::server::{ClientHello, ResolvesServerCert};
use rustls::sign::CertifiedKey;
use rustls::ServerConfig;

pub const ALPN: &[u8] = b"http/1.1";
pub const RENEW_MARGIN_SECS: i64 = 5 * 60;
pub const MAX_CACHED_LEAVES: usize = 256;

struct CachedLeaf {
    key: Arc<CertifiedKey>,
    not_after_unix: i64,
}

pub struct CertStore {
    authority: CertAuthority,
    leaves: Mutex<HashMap<String, CachedLeaf>>,
    minted: Mutex<u64>,
}

impl CertStore {
    pub fn new(authority: CertAuthority) -> CertStore {
        CertStore {
            authority,
            leaves: Mutex::new(HashMap::new()),
            minted: Mutex::new(0),
        }
    }

    pub fn authority(&self) -> &CertAuthority {
        &self.authority
    }

    pub fn cached_len(&self) -> usize {
        self.lock().len()
    }

    pub fn minted_count(&self) -> u64 {
        *self.minted.lock().unwrap_or_else(|err| err.into_inner())
    }

    pub fn leaf_for(&self, host: &str, now_unix: i64) -> Result<Arc<CertifiedKey>, String> {
        if host.trim().is_empty() {
            return Err("cannot mint a certificate for an empty host".to_string());
        }
        let mut cache = self.lock();
        if let Some(cached) = cache.get(host) {
            if now_unix < cached.not_after_unix - RENEW_MARGIN_SECS {
                return Ok(cached.key.clone());
            }
            cache.remove(host);
        }

        let issued = self.authority.issue(host, now_unix)?;
        let not_after_unix = issued.not_after_unix;
        let key = Arc::new(certified_key(&issued)?);
        if cache.len() >= MAX_CACHED_LEAVES {
            let now = now_unix;
            cache.retain(|_, leaf| now < leaf.not_after_unix - RENEW_MARGIN_SECS);
            if cache.len() >= MAX_CACHED_LEAVES {
                cache.clear();
            }
        }
        cache.insert(
            host.to_string(),
            CachedLeaf {
                key: key.clone(),
                not_after_unix,
            },
        );
        *self.minted.lock().unwrap_or_else(|err| err.into_inner()) += 1;
        Ok(key)
    }

    pub fn server_config(self: &Arc<Self>, default_host: Option<&str>) -> ServerConfig {
        let mut config = ServerConfig::builder_with_provider(crate::provider())
            .with_safe_default_protocol_versions()
            .expect("the ring provider supports the default TLS versions")
            .with_no_client_auth()
            .with_cert_resolver(Arc::new(HostResolver {
                store: self.clone(),
                default_host: default_host.map(str::to_string),
            }));
        config.alpn_protocols = vec![ALPN.to_vec()];
        config
    }

    fn lock(&self) -> std::sync::MutexGuard<'_, HashMap<String, CachedLeaf>> {
        self.leaves.lock().unwrap_or_else(|err| err.into_inner())
    }
}

struct HostResolver {
    store: Arc<CertStore>,
    default_host: Option<String>,
}

impl std::fmt::Debug for HostResolver {
    fn fmt(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        formatter
            .debug_struct("HostResolver")
            .field("default_host", &self.default_host)
            .field("cached", &self.store.cached_len())
            .finish()
    }
}

impl ResolvesServerCert for HostResolver {
    fn resolve(&self, hello: ClientHello<'_>) -> Option<Arc<CertifiedKey>> {
        let host = match hello.server_name() {
            Some(name) => name.to_string(),
            None => self.default_host.clone()?,
        };
        match self.store.leaf_for(&host, crate::now_unix()) {
            Ok(key) => Some(key),
            Err(err) => {
                eprintln!("MITM: cannot mint a certificate for '{host}': {err}");
                None
            }
        }
    }
}

fn certified_key(issued: &IssuedLeaf) -> Result<CertifiedKey, String> {
    let chain = parse_certs(&issued.chain_pem)?;
    if chain.is_empty() {
        return Err("minted chain is empty".to_string());
    }
    let key = parse_key(&issued.key_pem)?;
    let signing = ring::sign::any_ecdsa_type(&key)
        .map_err(|err| format!("minted leaf key is not usable for signing: {err}"))?;
    Ok(CertifiedKey::new(chain, signing))
}

fn parse_certs(pem: &str) -> Result<Vec<CertificateDer<'static>>, String> {
    let certs: Vec<CertificateDer<'static>> =
        rustls_pemfile::certs(&mut std::io::BufReader::new(pem.as_bytes()))
            .filter_map(Result::ok)
            .collect();
    if certs.is_empty() {
        return Err("no CERTIFICATE block in the minted chain".to_string());
    }
    Ok(certs)
}

fn parse_key(pem: &str) -> Result<PrivateKeyDer<'static>, String> {
    rustls_pemfile::private_key(&mut std::io::BufReader::new(pem.as_bytes()))
        .map_err(|err| format!("cannot read the minted leaf key: {err}"))?
        .ok_or_else(|| "no PRIVATE KEY block in the minted leaf".to_string())
}
