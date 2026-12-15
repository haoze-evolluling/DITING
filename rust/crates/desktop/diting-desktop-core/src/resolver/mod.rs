pub mod settings;
pub mod trust;

use std::collections::HashMap;
use std::sync::{Arc, OnceLock, RwLock};
use std::time::Duration;

use diting_config_core::protocol::Protocol;
use diting_dns_cache_core::policy::Config as CacheConfig;
use diting_dns_core::block::BlockConfig;
use diting_engine_core::config::{
    BootstrapIpJson, BootstrapJson, DnsConfig, PrivacyPolicy, Provider as EngineProvider,
};
use diting_engine_core::protect::ProtectorHandle;
use diting_engine_core::resolver::{Bootstrap, Resolver, ResolverDeps, StatsStore, UpstreamTrust};
use diting_go_compat::netaddr::{join_host_port_text, split_host_port};
use diting_runtime::Engine as RuntimeEngine;

pub use settings::{
    BootstrapServerSettings, BootstrapSettings, ProviderSettings, ResolverSettings,
    DEFAULT_FALLBACK_RCODES, DEFAULT_FALLBACK_TIMEOUT_MS,
};
pub use trust::os_trust;

pub fn validate_pin(text: &str) -> Result<(), String> {
    diting_engine_core::resolver::pin::parse_pin(text).map(|_| ())
}

const BOOTSTRAP_FALLBACK_TIMEOUT: Duration = Duration::from_secs(2);

pub struct ResolverSet {
    primary: Resolver,
    fallback: Option<Resolver>,
    bootstrap_fallback: Option<Resolver>,
    routes: Vec<(String, Resolver)>,
    groups: HashMap<String, Resolver>,
    fallback_timeout: Option<Duration>,
    fallback_rcodes: Vec<i32>,
    fallback_on_error: bool,
    skipped: Vec<String>,
    provider_count: usize,
}

impl ResolverSet {
    pub fn skipped(&self) -> &[String] {
        &self.skipped
    }

    pub fn provider_count(&self) -> usize {
        self.provider_count
    }

    pub fn provider_stats(&self) -> Vec<(String, diting_resolver_core::stats::Snapshot)> {
        self.primary.provider_stats()
    }

    pub async fn resolve(&self, query: &[u8], group: &str) -> Result<Vec<u8>, String> {
        self.resolve_attributed(query, group).await.0
    }

    pub async fn resolve_attributed(
        &self,
        query: &[u8],
        group: &str,
    ) -> (Result<Vec<u8>, String>, Option<String>) {
        let resolver = self.select(query, group);
        let (mut outcome, mut provider) = match self.fallback_timeout {
            Some(timeout) => match tokio::time::timeout(timeout, resolver.resolve(query)).await {
                Ok((result, event)) => (result, event_provider(event)),
                Err(_) => (
                    Err("primary resolver timed out".to_string()),
                    Some("primary timeout".to_string()),
                ),
            },
            None => {
                let (result, event) = resolver.resolve(query).await;
                (result, event_provider(event))
            }
        };

        let should_fallback = match &outcome {
            Ok(response) => self
                .fallback_rcodes
                .iter()
                .any(|code| response_rcode(response) == Some(*code)),
            Err(_) => self.fallback_on_error,
        };
        if should_fallback {
            if let Some(fallback) = &self.fallback {
                let (result, event) = fallback.resolve(query).await;
                if result.is_ok() {
                    return (result, event_provider(event).or(provider));
                }
                outcome = result;
                provider = event_provider(event).or(provider);
            }
        }

        if outcome.is_err() {
            if let Some(fallback) = &self.bootstrap_fallback {
                if let Ok((result, event)) =
                    tokio::time::timeout(BOOTSTRAP_FALLBACK_TIMEOUT, fallback.resolve(query)).await
                {
                    if result.is_ok() {
                        return (
                            result,
                            event_provider(event).or_else(|| Some("Bootstrap DNS".to_string())),
                        );
                    }
                }
            }
        }
        (outcome, provider)
    }

    fn select(&self, query: &[u8], group: &str) -> &Resolver {
        if !group.is_empty() && group != "default" {
            if let Some(resolver) = self.groups.get(group) {
                return resolver;
            }
        }
        if let Some(domain) = query_domain(query) {
            if let Some(resolver) = self.match_route(&domain) {
                return resolver;
            }
        }
        &self.primary
    }

    fn match_route(&self, domain: &str) -> Option<&Resolver> {
        if self.routes.is_empty() {
            return None;
        }
        let cleaned = domain.trim_end_matches('.').to_ascii_lowercase();
        let mut current = cleaned.as_str();
        loop {
            if let Some((_, resolver)) = self.routes.iter().find(|(suffix, _)| suffix == current) {
                return Some(resolver);
            }
            let index = current.find('.')?;
            current = &current[index + 1..];
        }
    }

    pub fn shutdown(&self) {
        self.primary.shutdown();
        if let Some(fallback) = &self.fallback {
            fallback.shutdown();
        }
        if let Some(fallback) = &self.bootstrap_fallback {
            fallback.shutdown();
        }
        for (_, resolver) in &self.routes {
            resolver.shutdown();
        }
        for resolver in self.groups.values() {
            resolver.shutdown();
        }
    }
}

pub struct DesktopResolver {
    current: RwLock<Arc<ResolverSet>>,
    runtime: RuntimeEngine,
    trust: OnceLock<Arc<UpstreamTrust>>,
    empty_trust: Arc<UpstreamTrust>,
    stats: Arc<StatsStore>,
    bootstrap: Arc<Bootstrap>,
    protector: ProtectorHandle,
}

impl DesktopResolver {
    pub fn new() -> Self {
        let runtime = RuntimeEngine::new();
        let protector = runtime.protector();
        let bootstrap = runtime.bootstrap();
        let stats = runtime.stats();
        let empty_trust = Arc::new(UpstreamTrust::empty());
        Self {
            current: RwLock::new(Arc::new(ResolverSet {
                primary: Resolver::empty(ResolverDeps {
                    trust: Arc::clone(&empty_trust),
                    bootstrap: Arc::clone(&bootstrap),
                    stats: Arc::clone(&stats),
                    protector: protector.clone(),
                    outbound: None,
                    system_dns: Default::default(),
                }),
                fallback: None,
                bootstrap_fallback: None,
                routes: Vec::new(),
                groups: HashMap::new(),
                fallback_timeout: None,
                fallback_rcodes: DEFAULT_FALLBACK_RCODES.to_vec(),
                fallback_on_error: true,
                skipped: Vec::new(),
                provider_count: 0,
            })),
            runtime,
            trust: OnceLock::new(),
            empty_trust,
            stats,
            bootstrap,
            protector,
        }
    }

    fn platform_trust(&self) -> Arc<UpstreamTrust> {
        Arc::clone(self.trust.get_or_init(os_trust))
    }

    pub fn current(&self) -> Arc<ResolverSet> {
        self.current
            .read()
            .unwrap_or_else(|error| error.into_inner())
            .clone()
    }

    pub fn configure(
        &self,
        settings: &ResolverSettings,
        groups: &[(String, Vec<String>)],
    ) -> Arc<ResolverSet> {
        let pins: Vec<(String, [u8; 32])> = settings
            .providers
            .iter()
            .chain(settings.fallback_providers.iter())
            .filter_map(|provider| {
                let host = provider_host(provider)?;
                let pin = diting_engine_core::resolver::pin::parse_pin(&provider.pin).ok()?;
                Some((host, pin))
            })
            .collect();
        let needs_tls = !pins.is_empty()
            || settings
                .providers
                .iter()
                .chain(settings.fallback_providers.iter())
                .any(provider_uses_tls)
            || settings
                .conditional_routes
                .values()
                .any(|upstream| route_uses_tls(upstream));
        let trust = if !needs_tls {
            Arc::clone(&self.empty_trust)
        } else if pins.is_empty() {
            self.platform_trust()
        } else {
            Arc::new(self.platform_trust().with_pin_hashes(pins))
        };

        let primary_config = dns_config(settings, &settings.providers);
        self.runtime.set_upstream_trust(Arc::clone(&trust));
        let mut skipped = primary_config.skipped.clone();
        let use_direct_resolver = primary_config.providers.is_empty()
            || (primary_config.mode == "single" && primary_config.providers.len() > 1);
        let primary = if use_direct_resolver {
            let primary = Resolver::configured(&primary_config, self.deps(&trust));
            extend_unique_skipped(&mut skipped, primary.skipped());
            primary
        } else {
            let runtime_config = runtime_config_json(&primary_config);
            match self.runtime.apply_dns_config(&runtime_config) {
                Ok(()) => {
                    let primary = self.runtime.resolver().as_ref().clone();
                    extend_unique_skipped(&mut skipped, primary.skipped());
                    primary
                }
                Err(error) => {
                    skipped.push(format!("runtime DNS config: {error}"));
                    let primary = Resolver::configured(&primary_config, self.deps(&trust));
                    extend_unique_skipped(&mut skipped, primary.skipped());
                    primary
                }
            }
        };
        let fallback = (!settings.fallback_providers.is_empty()).then(|| {
            let config = dns_config(settings, &settings.fallback_providers);
            Resolver::configured(&config, self.deps(&trust))
        });
        let bootstrap_fallback = if settings.bootstrap_fallback {
            bootstrap_fallback_resolver(settings, self.deps(&trust))
        } else {
            None
        };

        let mut routes: Vec<(String, Resolver)> = settings
            .conditional_routes
            .iter()
            .filter_map(|(pattern, upstream)| {
                let provider = parse_route(upstream, pattern)?;
                let config = dns_config(settings, std::slice::from_ref(&provider));
                Some((
                    clean_suffix(pattern),
                    Resolver::configured(&config, self.deps(&trust)),
                ))
            })
            .collect();
        routes.sort_by_key(|route| std::cmp::Reverse(route.0.len()));

        let group_resolvers = groups
            .iter()
            .filter(|(_, ids)| !ids.is_empty())
            .filter_map(|(group, ids)| {
                let providers: Vec<ProviderSettings> = ids
                    .iter()
                    .filter_map(|id| {
                        settings
                            .providers
                            .iter()
                            .find(|provider| &provider.id == id)
                            .cloned()
                    })
                    .collect();
                if providers.is_empty() {
                    return None;
                }
                let config = dns_config(settings, &providers);
                Some((
                    group.clone(),
                    Resolver::configured(&config, self.deps(&trust)),
                ))
            })
            .collect();

        let set = Arc::new(ResolverSet {
            skipped,
            provider_count: primary.provider_count(),
            fallback_timeout: settings.effective_timeout(),
            fallback_rcodes: settings.effective_rcodes(),
            fallback_on_error: settings.fallback_on_error(),
            primary,
            fallback,
            bootstrap_fallback,
            routes,
            groups: group_resolvers,
        });
        let previous = {
            let mut guard = self
                .current
                .write()
                .unwrap_or_else(|error| error.into_inner());
            std::mem::replace(&mut *guard, Arc::clone(&set))
        };
        previous.shutdown();
        set
    }

    pub async fn resolve(&self, query: &[u8], group: &str) -> Result<Vec<u8>, String> {
        self.current().resolve(query, group).await
    }

    pub async fn resolve_attributed(
        &self,
        query: &[u8],
        group: &str,
    ) -> (Result<Vec<u8>, String>, Option<String>) {
        self.current().resolve_attributed(query, group).await
    }

    pub fn provider_stats(&self) -> Vec<(String, diting_resolver_core::stats::Snapshot)> {
        self.current().provider_stats()
    }

    pub fn skipped(&self) -> Vec<String> {
        self.current().skipped().to_vec()
    }

    fn deps(&self, trust: &Arc<diting_engine_core::resolver::UpstreamTrust>) -> ResolverDeps {
        ResolverDeps {
            trust: Arc::clone(trust),
            bootstrap: Arc::clone(&self.bootstrap),
            stats: Arc::clone(&self.stats),
            protector: self.protector.clone(),
            outbound: None,
            system_dns: Default::default(),
        }
    }
}

fn extend_unique_skipped(skipped: &mut Vec<String>, more: &[String]) {
    for reason in more {
        if !skipped.contains(reason) {
            skipped.push(reason.clone());
        }
    }
}

fn runtime_server(provider: &EngineProvider) -> String {
    let default_port = match provider.protocol {
        Protocol::Plain => "53",
        Protocol::Dot => "853",
        Protocol::Doh => return provider.server.clone(),
    };
    match split_host_port(&provider.server) {
        Ok((host, port)) => join_host_port_text(host, port),
        Err(_) => join_host_port_text(&provider.server, default_port),
    }
}

fn runtime_url(provider: &EngineProvider) -> String {
    if provider.protocol == Protocol::Doh {
        if let Some(rest) = provider.url.strip_prefix("http://") {
            return format!("https://{rest}");
        }
    }
    provider.url.clone()
}

fn runtime_config_json(config: &DnsConfig) -> String {
    serde_json::json!({
        "mode": config.mode,
        "providers": config.providers.iter().map(|provider| serde_json::json!({
            "id": provider.id,
            "protocol": provider.protocol.name(),
            "server": runtime_server(provider),
            "url": runtime_url(provider),
            "weight": provider.weight,
            "pin": provider.pin,
        })).collect::<Vec<_>>(),
        "bootstrap": {
            "enabled": config.bootstrap.enabled,
            "ips": config.bootstrap.ips.iter().map(|server| serde_json::json!({
                "id": server.id,
                "name": server.name,
                "ip": server.ip,
                "weight": server.weight,
            })).collect::<Vec<_>>(),
        },
        "raceMaxParallel": config.race_max_parallel,
    })
    .to_string()
}

impl Default for DesktopResolver {
    fn default() -> Self {
        Self::new()
    }
}

impl Drop for DesktopResolver {
    fn drop(&mut self) {
        self.current().shutdown();
    }
}

fn bootstrap_fallback_resolver(
    settings: &ResolverSettings,
    deps: ResolverDeps,
) -> Option<Resolver> {
    let providers = bootstrap_plain_providers(&settings.bootstrap);
    if providers.is_empty() {
        return None;
    }
    let fallback_settings = ResolverSettings {
        mode: "primary_backup".to_string(),
        providers,
        bootstrap: settings.bootstrap.clone(),
        ..ResolverSettings::default()
    };
    let config = dns_config(&fallback_settings, &fallback_settings.providers);
    Some(Resolver::configured(&config, deps))
}

fn bootstrap_plain_providers(bootstrap: &BootstrapSettings) -> Vec<ProviderSettings> {
    if !bootstrap.enabled {
        return Vec::new();
    }
    bootstrap
        .servers
        .iter()
        .filter_map(|server| {
            let address = server.address.trim();
            if address.is_empty() {
                return None;
            }
            let name = server.name.trim();
            let label = if name.is_empty() {
                format!("Bootstrap {address}")
            } else {
                format!("{name} (Bootstrap)")
            };
            Some(ProviderSettings {
                id: label,
                protocol: "PLAIN".to_string(),
                server: address.to_string(),
                weight: 1,
                ..ProviderSettings::default()
            })
        })
        .collect()
}

fn dns_config(settings: &ResolverSettings, providers: &[ProviderSettings]) -> DnsConfig {
    let mode = match settings.mode.trim().to_ascii_lowercase().as_str() {
        "single" => "single",
        "parallel_race" | "race" | "brute_force_parallel" => "parallel_race",
        "smart_prediction" | "prediction" => "smart_prediction",
        _ => "primary_backup",
    };
    let mut skipped = Vec::new();
    let providers = providers
        .iter()
        .filter_map(|provider| engine_provider(provider, &mut skipped))
        .collect();
    DnsConfig {
        mode,
        providers,
        skipped,
        block_response: 0,
        dynamic_response: BlockConfig {
            enabled: false,
            request_threshold: 0,
            window_ns: 0,
            nx_domain_ns: 0,
        },
        cache: CacheConfig::default(),
        cache_max_entries: 0,
        bootstrap: BootstrapJson {
            enabled: settings.bootstrap.enabled,
            ips: settings
                .bootstrap
                .servers
                .iter()
                .map(|server| BootstrapIpJson {
                    id: server.id.clone(),
                    name: server.name.clone(),
                    ip: server.address.clone(),
                    weight: server.weight,
                })
                .collect(),
        },
        privacy: PrivacyPolicy::default(),
        dns64: false,
        rate_limit: diting_ratelimit_core::Config::default(),
        connection_rate_limit: diting_engine_core::connection_limit::Config::default(),
        race_max_parallel: settings.race_max_parallel,
    }
}

fn provider_uses_tls(provider: &ProviderSettings) -> bool {
    matches!(
        provider.protocol.trim().to_ascii_uppercase().as_str(),
        "DOH" | "DOH3" | "H3" | "DOT" | "TLS"
    )
}

fn route_uses_tls(upstream: &str) -> bool {
    let trimmed = upstream.trim();
    trimmed.starts_with("https://")
        || trimmed.starts_with("h3://")
        || trimmed.starts_with("tls://")
        || trimmed.starts_with("dot://")
}

fn engine_provider(
    provider: &ProviderSettings,
    skipped: &mut Vec<String>,
) -> Option<EngineProvider> {
    let upper = provider.protocol.trim().to_ascii_uppercase();
    let protocol = match upper.as_str() {
        "DOH3" | "H3" | "DOH" => Protocol::Doh,
        "DOT" | "TLS" => Protocol::Dot,
        "DOQ" | "QUIC" => {
            skipped.push(format!(
                "provider {}: DoQ is no longer supported",
                provider.id
            ));
            return None;
        }
        _ => Protocol::Plain,
    };
    let missing = match protocol {
        Protocol::Doh => provider.url.trim().is_empty(),
        _ => provider.server.trim().is_empty(),
    };
    if missing {
        let field = if protocol == Protocol::Doh {
            "DoH URL"
        } else {
            "服务器地址"
        };
        skipped.push(format!("provider {}: 缺少{field}", provider.id));
        return None;
    }
    Some(EngineProvider {
        id: provider.id.clone(),
        protocol,
        server: provider.server.clone(),
        url: provider.url.clone(),
        weight: provider.weight,
        pin: provider.pin.clone(),
    })
}

fn parse_route(upstream: &str, pattern: &str) -> Option<ProviderSettings> {
    let upstream = upstream.trim();
    if upstream.is_empty() {
        return None;
    }
    let mut provider = ProviderSettings {
        id: format!("conditional-{pattern}"),
        ..ProviderSettings::default()
    };
    if let Some(rest) = upstream.strip_prefix("h3://") {
        provider.protocol = "DOH".to_string();
        provider.url = format!("https://{rest}");
    } else if upstream.starts_with("https://") || upstream.starts_with("http://") {
        provider.protocol = "DOH".to_string();
        provider.url = upstream.to_string();
    } else if let Some(rest) = upstream
        .strip_prefix("tls://")
        .or_else(|| upstream.strip_prefix("dot://"))
    {
        provider.protocol = "DOT".to_string();
        provider.server = rest.to_string();
    } else if upstream.starts_with("quic://") || upstream.starts_with("doq://") {
        return None;
    } else {
        provider.protocol = "PLAIN".to_string();
        provider.server = upstream.to_string();
    }
    Some(provider)
}

fn provider_host(provider: &ProviderSettings) -> Option<String> {
    let upper = provider.protocol.trim().to_ascii_uppercase();
    match upper.as_str() {
        "DOH" | "DOH3" | "H3" => {
            host_of_url(&provider.url).or_else(|| host_of_target(&provider.server))
        }
        _ => host_of_target(&provider.server),
    }
}

fn host_of_url(url: &str) -> Option<String> {
    let rest = url.split_once("://").map(|(_, rest)| rest).unwrap_or(url);
    let authority = rest.split(['/', '?', '#']).next()?;
    let authority = authority.rsplit('@').next()?;
    if let Some(stripped) = authority.strip_prefix('[') {
        let end = stripped.find(']')?;
        return Some(stripped[..end].to_string());
    }
    Some(authority.split(':').next()?.to_string())
}

fn host_of_target(target: &str) -> Option<String> {
    let target = target.trim();
    if target.is_empty() {
        return None;
    }
    if let Some(stripped) = target.strip_prefix('[') {
        let end = stripped.find(']')?;
        return Some(stripped[..end].to_string());
    }
    Some(target.split(':').next()?.to_string())
}

fn clean_suffix(pattern: &str) -> String {
    pattern
        .trim()
        .trim_start_matches('*')
        .trim_matches('.')
        .to_ascii_lowercase()
}

fn query_domain(query: &[u8]) -> Option<String> {
    diting_dns_wire::parse_question(query, 12, false).map(|(question, _)| question.name)
}

fn response_rcode(response: &[u8]) -> Option<i32> {
    diting_dns_wire::parse_response(response).map(|meta| i32::from(meta.rcode))
}

fn event_provider(event: Option<diting_engine_core::logs::RaceEvent>) -> Option<String> {
    event.and_then(|event| {
        let id = if !event.winner_provider_id.is_empty() {
            event.winner_provider_id
        } else {
            event.selected_provider_id
        };
        (!id.is_empty()).then_some(id)
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bootstrap(enabled: bool, servers: &[(&str, &str)]) -> BootstrapSettings {
        BootstrapSettings {
            enabled,
            servers: servers
                .iter()
                .map(|(name, address)| BootstrapServerSettings {
                    id: (*name).to_string(),
                    name: (*name).to_string(),
                    address: (*address).to_string(),
                    weight: 1.0,
                })
                .collect(),
        }
    }

    #[test]
    fn bootstrap_servers_become_plain_providers() {
        let providers = bootstrap_plain_providers(&bootstrap(
            true,
            &[("AliDNS", "223.5.5.5:53"), ("DNSPod", "119.29.29.29:53")],
        ));
        assert_eq!(providers.len(), 2);
        assert_eq!(providers[0].protocol, "PLAIN");
        assert_eq!(providers[0].server, "223.5.5.5:53");
        assert_eq!(providers[0].id, "AliDNS (Bootstrap)");
    }

    #[test]
    fn a_disabled_or_empty_bootstrap_has_no_fallback() {
        assert!(
            bootstrap_plain_providers(&bootstrap(false, &[("AliDNS", "223.5.5.5:53")])).is_empty()
        );
        assert!(bootstrap_plain_providers(&bootstrap(true, &[])).is_empty());
        assert!(bootstrap_plain_providers(&bootstrap(true, &[("blank", "  ")])).is_empty());
    }

    #[test]
    fn the_runtime_primary_receives_desktop_system_trust_and_provider_config() {
        let resolver = DesktopResolver::new();
        let settings = ResolverSettings {
            providers: vec![ProviderSettings {
                id: "desktop-dot".to_string(),
                protocol: "DOT".to_string(),
                server: "dns.example:853".to_string(),
                ..ProviderSettings::default()
            }],
            ..ResolverSettings::default()
        };
        let desktop_trust = resolver.platform_trust();

        let current = resolver.configure(&settings, &[]);

        assert_eq!(current.provider_count(), 1);
        assert!(Arc::ptr_eq(
            &desktop_trust,
            &resolver.runtime.upstream_trust()
        ));
        assert!(Arc::ptr_eq(&resolver.stats, &resolver.runtime.stats()));
        assert!(Arc::ptr_eq(
            &resolver.bootstrap,
            &resolver.runtime.bootstrap()
        ));
    }

    #[test]
    fn runtime_config_normalizes_portless_and_http_doh_providers() {
        let resolver = DesktopResolver::new();
        let settings = ResolverSettings {
            providers: vec![
                ProviderSettings::plain("223.5.5.5"),
                ProviderSettings {
                    id: "dot".to_string(),
                    protocol: "DOT".to_string(),
                    server: "dns.example".to_string(),
                    ..ProviderSettings::default()
                },
                ProviderSettings {
                    id: "doh".to_string(),
                    protocol: "DOH".to_string(),
                    url: "http://dns.example/dns-query".to_string(),
                    ..ProviderSettings::default()
                },
            ],
            ..ResolverSettings::default()
        };

        let current = resolver.configure(&settings, &[]);

        assert_eq!(current.provider_count(), 3);
        assert!(current.skipped().is_empty());
    }

    #[test]
    fn single_mode_with_multiple_providers_keeps_them_usable() {
        let resolver = DesktopResolver::new();
        let settings = ResolverSettings {
            mode: "single".to_string(),
            providers: vec![
                ProviderSettings::plain("1.1.1.1"),
                ProviderSettings::plain("8.8.8.8"),
            ],
            ..ResolverSettings::default()
        };

        let current = resolver.configure(&settings, &[]);

        assert_eq!(current.provider_count(), 2);
        assert!(current.skipped().is_empty());
    }

    #[test]
    fn failed_runtime_config_replaces_stale_resolver() {
        let resolver = DesktopResolver::new();
        let first = ResolverSettings {
            mode: "single".to_string(),
            providers: vec![ProviderSettings {
                id: "first".to_string(),
                ..ProviderSettings::plain("1.1.1.1:53")
            }],
            ..ResolverSettings::default()
        };
        resolver.configure(&first, &[]);

        let second = ResolverSettings {
            mode: "single".to_string(),
            providers: vec![ProviderSettings {
                id: "second".to_string(),
                ..ProviderSettings::plain(":::")
            }],
            ..ResolverSettings::default()
        };
        let current = resolver.configure(&second, &[]);

        assert_eq!(current.provider_count(), 1);
        assert_eq!(current.provider_stats()[0].0, "second");
        assert!(current
            .skipped()
            .iter()
            .any(|reason| reason.contains("runtime DNS config")));
    }

    #[tokio::test]
    async fn a_failed_encrypted_upstream_falls_back_to_bootstrap_plain_dns() {
        let socket = tokio::net::UdpSocket::bind("127.0.0.1:0")
            .await
            .expect("bind responder");
        let responder_address = socket.local_addr().expect("responder address");
        let responder = tokio::spawn(async move {
            let mut buffer = [0u8; 512];
            let (read, peer) = socket.recv_from(&mut buffer).await.expect("receive query");
            let mut response = buffer[..read].to_vec();
            response[2] = 0x81;
            response[3] = 0x80;
            response[6] = 0;
            response[7] = 1;
            response.extend_from_slice(&[
                0xc0, 0x0c, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3c, 0x00, 0x04, 93, 184,
                216, 34,
            ]);
            let _ = socket.send_to(&response, peer).await;
        });

        let address = responder_address.to_string();
        let settings = ResolverSettings {
            mode: "single".to_string(),
            providers: vec![ProviderSettings {
                id: "dead-dot".to_string(),
                protocol: "DOT".to_string(),
                server: "127.0.0.1:1".to_string(),
                ..ProviderSettings::default()
            }],
            bootstrap: bootstrap(true, &[("Local", address.as_str())]),
            bootstrap_fallback: true,
            ..ResolverSettings::default()
        };
        let resolver = DesktopResolver::new();
        resolver.configure(&settings, &[]);
        let query =
            diting_engine_core::resolver::build_query("example.org", 1).expect("valid name");
        let result = resolver
            .resolve(&query, "")
            .await
            .expect("bootstrap plain fallback");
        assert!(result.len() > query.len());
        responder.abort();
    }
}
