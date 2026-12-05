use std::collections::HashMap;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use diting_desktop_api::config::{
    default_bootstrap_servers, BootstrapConfig, ProviderConfig, ResolverConfig,
};
use diting_desktop_core::resolver::{
    BootstrapServerSettings, BootstrapSettings, DesktopResolver, ProviderSettings, ResolverSettings,
};

use crate::controller::ControllerError;
use crate::AppRuntime;

#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConfigureUpstreamRequest {
    #[serde(default)]
    pub mode: String,
    #[serde(default)]
    pub providers: Option<Vec<ProviderConfig>>,
    #[serde(default)]
    pub bootstrap: Option<BootstrapConfig>,
    #[serde(default)]
    pub conditional_routes: Option<HashMap<String, String>>,
    #[serde(default)]
    pub fallback_providers: Option<Vec<ProviderConfig>>,
    #[serde(default)]
    pub fallback_timeout_ms: Option<i32>,
    #[serde(default)]
    pub fallback_on_rcode: Option<Vec<i32>>,
    #[serde(default)]
    pub fallback_on_error: Option<bool>,
}

#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ConfigureBootstrapRequest {
    #[serde(default)]
    pub enabled: Option<bool>,
    #[serde(default)]
    pub servers: Vec<diting_desktop_api::config::BootstrapServer>,
}

#[derive(Debug, Clone, Default, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TestUpstreamRequest {
    #[serde(default)]
    pub protocol: String,
    #[serde(default)]
    pub server: String,
    #[serde(default)]
    pub url: String,
    #[serde(default)]
    pub pin: String,
    #[serde(default)]
    pub domain: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TestUpstreamResponse {
    pub success: bool,
    pub latency_ms: f64,
    #[serde(skip_serializing_if = "String::is_empty")]
    pub error: String,
}

fn valid_mode(mode: &str) -> bool {
    matches!(
        mode,
        "single" | "primary_backup" | "parallel_race" | "smart_prediction"
    )
}

fn normalize_route_suffix(pattern: &str) -> String {
    pattern
        .trim()
        .trim_start_matches('*')
        .trim_matches('.')
        .to_ascii_lowercase()
}

fn validate_conditional_routes(
    routes: HashMap<String, String>,
) -> Result<HashMap<String, String>, String> {
    let mut out = HashMap::with_capacity(routes.len());
    for (pattern, upstream) in routes {
        let suffix = normalize_route_suffix(&pattern);
        if suffix.is_empty() {
            return Err("条件分流的匹配域名不能为空".to_string());
        }
        if suffix.contains('/')
            || suffix.contains(':')
            || suffix.contains('*')
            || suffix.chars().any(char::is_whitespace)
        {
            return Err(format!("条件分流匹配域名不合法: {pattern}"));
        }
        let upstream = upstream.trim();
        if upstream.is_empty() {
            return Err(format!("条件分流 {suffix} 缺少目标 DNS 地址"));
        }
        if upstream.starts_with("quic://") || upstream.starts_with("doq://") {
            return Err(format!("条件分流 {suffix} 不支持 DoQ 目标"));
        }
        if out.insert(suffix.clone(), upstream.to_string()).is_some() {
            return Err(format!("条件分流匹配域名重复: {suffix}"));
        }
    }
    Ok(out)
}

/// 校验传统 DNS / DoT 的 `host[:port]` 服务器地址。
fn validate_host_port(server: &str) -> Result<(), String> {
    let value = server.trim();
    if value.is_empty() {
        return Err("缺少服务器地址".to_string());
    }
    if value.contains("://") {
        return Err(format!("服务器地址不应包含协议前缀: {value}"));
    }
    if value.contains('/') || value.chars().any(char::is_whitespace) {
        return Err(format!("服务器地址不合法: {value}"));
    }
    let host = if let Some(rest) = value.strip_prefix('[') {
        rest.split(']').next().unwrap_or("")
    } else {
        value.split(':').next().unwrap_or("")
    };
    if host.is_empty() {
        return Err(format!("服务器地址缺少主机名: {value}"));
    }
    Ok(())
}

/// 校验并规范化 DoH URL：必须是带主机名的绝对 http(s) 地址。
/// 路径为空或为 `/` 时补成 `/dns-query`，与运行期实际请求保持一致。
fn normalize_doh_url(url: &str) -> Result<String, String> {
    let value = url.trim();
    if value.is_empty() {
        return Err("DoH 上游必须填写 DoH URL".to_string());
    }
    let (scheme, rest) = if let Some(rest) = value.strip_prefix("https://") {
        (&value[.."https://".len()], rest)
    } else if let Some(rest) = value.strip_prefix("http://") {
        (&value[.."http://".len()], rest)
    } else {
        return Err(format!("DoH URL 必须以 http:// 或 https:// 开头: {value}"));
    };
    let authority_end = rest.find(['/', '?', '#']).unwrap_or(rest.len());
    let authority = &rest[..authority_end];
    let host_port = authority.rsplit('@').next().unwrap_or(authority);
    let host = if let Some(stripped) = host_port.strip_prefix('[') {
        stripped.split(']').next().unwrap_or("")
    } else {
        host_port.split(':').next().unwrap_or("")
    };
    if host.is_empty() {
        return Err(format!("DoH URL 缺少主机名: {value}"));
    }
    let tail = &rest[authority_end..];
    let path_end = tail.find(['?', '#']).unwrap_or(tail.len());
    let path = &tail[..path_end];
    if path.is_empty() || path == "/" {
        Ok(format!(
            "{scheme}{authority}/dns-query{}",
            &tail[path_end..]
        ))
    } else {
        Ok(value.to_string())
    }
}

/// 规范化单个上游配置；校验失败时返回带前缀的提示。
fn normalize_provider(provider: &ProviderConfig, prefix: &str) -> Result<ProviderConfig, String> {
    let id = provider.id.trim().to_string();
    if id.is_empty() {
        return Err(format!("{prefix}上游名称不能为空"));
    }
    let protocol = provider.protocol.trim().to_ascii_uppercase();
    let protocol = match protocol.as_str() {
        "PLAIN" | "DOH" | "DOT" => protocol,
        "DOH3" | "H3" => "DOH".to_string(),
        "DOQ" | "QUIC" => {
            return Err(format!("{prefix}上游 {id} 使用了不再支持的 DoQ 协议"));
        }
        _ => return Err(format!("不支持的上游协议: {}", provider.protocol)),
    };
    let server = provider.server.trim().to_string();
    let url = provider.url.trim().to_string();
    // 运行期按协议只读取其中一个字段：DoH 用 URL，DoT/PLAIN 用服务器地址。
    let url = if protocol == "DOH" {
        normalize_doh_url(&url).map_err(|error| format!("{prefix}上游 {id}: {error}"))?
    } else {
        validate_host_port(&server).map_err(|error| format!("{prefix}上游 {id}: {error}"))?;
        url
    };
    let pin = provider.pin.trim().to_string();
    if !pin.is_empty() {
        diting_desktop_core::resolver::validate_pin(&pin)
            .map_err(|error| format!("{prefix}上游 {id} 的证书指纹无效: {error}"))?;
    }
    Ok(ProviderConfig {
        id,
        protocol,
        server,
        url,
        weight: provider.weight,
        pin,
    })
}

fn validate_providers(
    providers: &[ProviderConfig],
    seen: &mut std::collections::HashSet<String>,
    prefix: &str,
    allow_empty: bool,
) -> Result<Vec<ProviderConfig>, String> {
    if providers.is_empty() {
        if allow_empty {
            return Ok(Vec::new());
        }
        return Err("至少需要配置一个上游 DNS 服务器".to_string());
    }
    let mut out = Vec::with_capacity(providers.len());
    for provider in providers {
        let next = normalize_provider(provider, prefix)?;
        if !seen.insert(next.id.clone()) {
            return Err(format!("上游名称重复: {}", next.id));
        }
        out.push(next);
    }
    Ok(out)
}

impl AppRuntime {
    pub fn upstream_config(&self) -> ResolverConfig {
        self.config().upstream
    }

    pub fn configure_upstream(
        &self,
        request: ConfigureUpstreamRequest,
    ) -> Result<(), ControllerError> {
        let has_field = !request.mode.is_empty()
            || request.providers.is_some()
            || request.bootstrap.is_some()
            || request.conditional_routes.is_some()
            || request.fallback_providers.is_some()
            || request.fallback_timeout_ms.is_some()
            || request.fallback_on_rcode.is_some()
            || request.fallback_on_error.is_some();
        if !has_field {
            return Err(ControllerError::new("未包含任何有效的上游配置项"));
        }

        self.with_config_update(|config| {
            let mut upstream = config.upstream.clone();

            if !request.mode.is_empty() {
                if !valid_mode(&request.mode) {
                    return Err(format!("不支持的上游调度模式: {}", request.mode));
                }
                upstream.mode = request.mode;
            }

            let set_providers = request.providers.is_some();
            let mut seen = std::collections::HashSet::new();
            if let Some(providers) = request.providers {
                upstream.providers = validate_providers(&providers, &mut seen, "", false)?;
            } else {
                for provider in &upstream.providers {
                    seen.insert(provider.id.trim().to_string());
                }
            }

            if let Some(providers) = request.fallback_providers {
                let validated = validate_providers(&providers, &mut seen, "回退", true)?;
                upstream.fallback_providers = validated;
            } else if set_providers {
                // 只更新主链路时，仍要保证回退链路没有与新的主链路上游同名。
                if let Some(conflict) = upstream
                    .fallback_providers
                    .iter()
                    .find(|provider| seen.contains(provider.id.trim()))
                {
                    return Err(format!("回退上游与主链路上游同名: {}", conflict.id));
                }
            }
            if let Some(timeout) = request.fallback_timeout_ms {
                if timeout != 0 && !(100..=30000).contains(&timeout) {
                    return Err("主链路独立超时需为 0 或 100–30000 毫秒".to_string());
                }
                upstream.fallback_timeout_ms = timeout;
            }
            if let Some(rcodes) = request.fallback_on_rcode {
                upstream.fallback_on_rcode = Some(rcodes);
            }
            if let Some(on_error) = request.fallback_on_error {
                upstream.fallback_on_error = Some(on_error);
            }
            if let Some(bootstrap) = request.bootstrap {
                if bootstrap.enabled && bootstrap.servers.is_empty() {
                    return Err("Bootstrap DNS 服务器列表不能为空".to_string());
                }
                upstream.bootstrap = bootstrap;
            }
            if let Some(routes) = request.conditional_routes {
                upstream.conditional_routes = validate_conditional_routes(routes)?;
            }

            upstream.normalize();
            config.upstream = upstream;
            config.normalize();
            Ok(())
        })
        .map_err(ControllerError::new)
    }

    pub fn configure_bootstrap(
        &self,
        request: ConfigureBootstrapRequest,
    ) -> Result<(), ControllerError> {
        let enabled = request.enabled.unwrap_or(true);
        if enabled && request.servers.is_empty() {
            return Err(ControllerError::new("Bootstrap DNS 服务器列表不能为空"));
        }
        self.update_config(|config| {
            config.upstream.bootstrap = BootstrapConfig {
                enabled,
                servers: request.servers,
            };
        })
        .map(|_| ())
        .map_err(ControllerError::new)
    }

    pub async fn test_upstream(&self, request: TestUpstreamRequest) -> TestUpstreamResponse {
        // 测试必须走与实际配置相同的规范化与校验，否则会出现“测试通过、保存后失效”。
        let config = ProviderConfig {
            id: "upstream-test".to_string(),
            protocol: if request.protocol.trim().is_empty() {
                "PLAIN".to_string()
            } else {
                request.protocol.clone()
            },
            server: request.server.clone(),
            url: request.url.clone(),
            weight: 1,
            pin: request.pin.clone(),
        };
        let config = match normalize_provider(&config, "") {
            Ok(config) => config,
            Err(error) => return failed(error, 0.0),
        };
        let provider = match probe_provider(&config) {
            Ok(provider) => provider,
            Err(error) => return failed(error, 0.0),
        };
        let protocol = config.protocol;

        // 连通性测试不能依赖系统 DNS：桌面端接管后系统 DNS 指向本机自身，
        // 未配置 Bootstrap 时探测 DoT/DoH 会陷入解析死锁（os error 11001）。
        let bootstrap = self.with_config(|config| probe_bootstrap(&config.upstream.bootstrap));
        let resolver = DesktopResolver::new();
        resolver.configure(
            &ResolverSettings {
                mode: "single".to_string(),
                providers: vec![provider],
                bootstrap,
                ..ResolverSettings::default()
            },
            &[],
        );
        if resolver.current().provider_count() == 0 {
            return failed(format!("{protocol} 地址无效，无法建立上游连接"), 0.0);
        }

        let domain = if request.domain.trim().is_empty() {
            "dns.alidns.com"
        } else {
            request.domain.trim()
        };
        let query = plain_query(domain, 1);
        let started = Instant::now();
        let result =
            tokio::time::timeout(Duration::from_secs(3), resolver.resolve(&query, "")).await;
        let latency = started.elapsed().as_secs_f64() * 1000.0;
        drop(resolver);
        match result {
            Ok(Ok(_)) => TestUpstreamResponse {
                success: true,
                latency_ms: latency,
                error: String::new(),
            },
            Ok(Err(error)) => failed(error, latency),
            Err(_) => failed("请求超时".to_string(), latency),
        }
    }
}

/// 探测用的 Bootstrap 始终启用：优先使用当前配置，未配置时回退到内置服务器。
fn probe_bootstrap(config: &BootstrapConfig) -> BootstrapSettings {
    let servers = if config.enabled && !config.servers.is_empty() {
        config.servers.clone()
    } else {
        default_bootstrap_servers()
    };
    BootstrapSettings {
        enabled: true,
        servers: servers
            .into_iter()
            .map(|server| BootstrapServerSettings {
                id: server.id,
                name: server.name,
                address: server.address,
                weight: server.weight,
            })
            .collect(),
    }
}

fn failed(message: impl Into<String>, latency_ms: f64) -> TestUpstreamResponse {
    TestUpstreamResponse {
        success: false,
        latency_ms,
        error: message.into(),
    }
}

fn probe_provider(config: &ProviderConfig) -> Result<ProviderSettings, String> {
    Ok(ProviderSettings {
        id: "upstream-test".to_string(),
        protocol: config.protocol.clone(),
        server: config.server.clone(),
        url: config.url.clone(),
        weight: 1,
        pin: config.pin.clone(),
    })
}

fn plain_query(name: &str, qtype: u16) -> Vec<u8> {
    let id = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| (duration.subsec_nanos() & 0xffff) as u16)
        .unwrap_or(1);
    let mut out = Vec::with_capacity(64);
    out.extend_from_slice(&id.to_be_bytes());
    out.extend_from_slice(&0x0100u16.to_be_bytes());
    out.extend_from_slice(&1u16.to_be_bytes());
    out.extend_from_slice(&0u16.to_be_bytes());
    out.extend_from_slice(&0u16.to_be_bytes());
    out.extend_from_slice(&0u16.to_be_bytes());
    for label in name.trim_end_matches('.').split('.') {
        out.push(label.len() as u8);
        out.extend_from_slice(label.as_bytes());
    }
    out.push(0);
    out.extend_from_slice(&qtype.to_be_bytes());
    out.extend_from_slice(&1u16.to_be_bytes());
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn conditional_routes_are_normalized() {
        let mut routes = HashMap::new();
        routes.insert("*.Internal.".to_string(), " tls://192.168.1.1 ".to_string());
        let out = validate_conditional_routes(routes).unwrap();
        assert_eq!(
            out.get("internal").map(String::as_str),
            Some("tls://192.168.1.1")
        );
    }

    #[test]
    fn conditional_routes_reject_invalid_entries() {
        let mut duplicated = HashMap::new();
        duplicated.insert("*.internal".to_string(), "1.1.1.1:53".to_string());
        duplicated.insert("internal".to_string(), "8.8.8.8:53".to_string());
        assert!(validate_conditional_routes(duplicated).is_err());

        let mut doq = HashMap::new();
        doq.insert("internal".to_string(), "quic://1.1.1.1".to_string());
        assert!(validate_conditional_routes(doq).is_err());

        let mut blank = HashMap::new();
        blank.insert(" ".to_string(), "1.1.1.1:53".to_string());
        assert!(validate_conditional_routes(blank).is_err());
    }

    #[test]
    fn providers_are_validated_per_protocol() {
        let dot = normalize_provider(
            &ProviderConfig {
                id: "dot".to_string(),
                protocol: "DOT".to_string(),
                server: "dns.alidns.com:853".to_string(),
                ..ProviderConfig::default()
            },
            "",
        )
        .unwrap();
        assert_eq!(dot.server, "dns.alidns.com:853");

        // DoT/PLAIN 只认服务器地址，只填 URL 必须被拒绝。
        let dot_without_server = normalize_provider(
            &ProviderConfig {
                id: "dot".to_string(),
                protocol: "DOT".to_string(),
                url: "https://dns.alidns.com/dns-query".to_string(),
                ..ProviderConfig::default()
            },
            "",
        );
        assert!(dot_without_server.is_err());

        // DoH 只认 URL，只填服务器地址必须被拒绝（运行期会丢弃该上游）。
        let doh_without_url = normalize_provider(
            &ProviderConfig {
                id: "doh".to_string(),
                protocol: "DOH".to_string(),
                server: "dns.alidns.com:443".to_string(),
                ..ProviderConfig::default()
            },
            "",
        );
        assert!(doh_without_url.is_err());
    }

    #[test]
    fn invalid_certificate_pins_are_rejected() {
        let err = normalize_provider(
            &ProviderConfig {
                id: "pinned".to_string(),
                protocol: "DOT".to_string(),
                server: "dns.alidns.com:853".to_string(),
                pin: "AA:BB:CC".to_string(),
                ..ProviderConfig::default()
            },
            "",
        )
        .unwrap_err();
        assert!(err.contains("证书指纹"));
    }

    #[test]
    fn probes_use_the_configured_bootstrap_servers() {
        let config = BootstrapConfig {
            enabled: true,
            servers: vec![diting_desktop_api::config::BootstrapServer {
                id: "custom".to_string(),
                name: "Custom".to_string(),
                address: "192.0.2.53:53".to_string(),
                weight: 1.0,
            }],
        };
        let bootstrap = probe_bootstrap(&config);
        assert!(bootstrap.enabled);
        assert_eq!(bootstrap.servers.len(), 1);
        assert_eq!(bootstrap.servers[0].address, "192.0.2.53:53");
    }

    #[test]
    fn probes_fall_back_to_the_built_in_bootstrap() {
        let disabled = BootstrapConfig {
            enabled: false,
            servers: Vec::new(),
        };
        let bootstrap = probe_bootstrap(&disabled);
        assert!(bootstrap.enabled);
        assert_eq!(bootstrap.servers.len(), default_bootstrap_servers().len());
    }

    #[test]
    fn doh_urls_get_a_default_query_path() {
        assert_eq!(
            normalize_doh_url("https://dns.alidns.com").unwrap(),
            "https://dns.alidns.com/dns-query"
        );
        assert_eq!(
            normalize_doh_url("https://dns.alidns.com/").unwrap(),
            "https://dns.alidns.com/dns-query"
        );
        // 自定义路径按原样保留。
        assert_eq!(
            normalize_doh_url("https://example.com/resolve").unwrap(),
            "https://example.com/resolve"
        );
        assert_eq!(
            normalize_doh_url("https://example.com/dns-query").unwrap(),
            "https://example.com/dns-query"
        );
        assert!(normalize_doh_url("dns.alidns.com").is_err());
        assert!(normalize_doh_url("https://").is_err());
    }
}
