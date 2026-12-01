pub mod dns64;
pub mod flight;
pub mod forward;
pub mod negative;

use std::sync::Arc;
use std::time::Instant;

use diting_dns_core::message::{query_info, TYPE_A, TYPE_AAAA};
use diting_dns_core::{reply, ReplyPlan};
use diting_telemetry_core::LogItem;

use crate::engine::Engine;

pub const LOCAL_ASSET_HOST: &str = "local.pwhs.app";
pub const APP_NAME: &str = "RootProxy";
const DDR_HOST: &str = "_dns.resolver.arpa";
const DDR_SUFFIX: &str = ".dns.resolver.arpa";

/// 独立 DNS 服务看到的客户端信息；隧道场景留空。
#[derive(Debug, Clone, Default)]
pub struct ClientMeta {
    pub ip: String,
    pub protocol: String,
}

pub async fn serve(engine: &Arc<Engine>, query: &[u8], client: &ClientMeta) -> Option<Vec<u8>> {
    serve_for_client(engine, query, APP_NAME, client).await
}

pub async fn serve_for_app(engine: &Arc<Engine>, query: &[u8], app_name: &str) -> Option<Vec<u8>> {
    serve_for_client(engine, query, app_name, &ClientMeta::default()).await
}

pub async fn serve_for_client(
    engine: &Arc<Engine>,
    query: &[u8],
    app_name: &str,
    client: &ClientMeta,
) -> Option<Vec<u8>> {
    let started = Instant::now();
    let info = query_info(query);
    if !info.valid {
        return None;
    }
    let domain = info.name;
    let qtype = info.qtype;

    if domain == LOCAL_ASSET_HOST {
        let plan = reply::local_asset(query)?;
        engine.note_query(false);
        return reply::render(query, &plan);
    }

    if domain == DDR_HOST || domain.ends_with(DDR_SUFFIX) {
        let plan = reply::ddr(query)?;
        engine.note_query(true);
        engine.log_row(|| {
            row(&domain, true, qtype, started, app_name, client).blocked_by("ddr_blocked")
        });
        return reply::render(query, &plan);
    }

    if let Some(entry) = engine.rewrites().lookup(&domain) {
        if qtype == TYPE_A || qtype == TYPE_AAAA {
            let ip = if qtype == TYPE_A {
                entry.ip4.clone()
            } else {
                entry.ip6.clone()
            };
            if !ip.is_empty() {
                if let Some(plan) = reply::rewrite_ip(query, &ip) {
                    engine.note_query(false);
                    engine.log_row(|| {
                        row(&domain, false, qtype, started, app_name, client)
                            .resolved_ips(ip.clone())
                            .blocked_by(format!("rewrite={ip}"))
                    });
                    return reply::render(query, &plan);
                }
            }
        }
        if !entry.cname.is_empty() {
            if let Some(response) = standalone_rewrite(
                engine,
                query,
                &domain,
                &entry.cname,
                qtype,
                started,
                app_name,
                client,
            )
            .await
            {
                return Some(response);
            }
        }
    }

    if engine.block_ipv6() && qtype == TYPE_AAAA {
        let plan = reply::block(query, reply::RESPONSE_NO_DATA)?;
        engine.note_query(false);
        engine.log_row(|| {
            row(&domain, false, qtype, started, app_name, client)
                .blocked_by("ipv6_disabled".to_string())
        });
        return reply::render(query, &plan);
    }

    if engine.records_blocked(qtype) {
        let plan = reply::block(query, reply::RESPONSE_NO_DATA)?;
        engine.note_query(true);
        engine.log_row(|| {
            row(&domain, true, qtype, started, app_name, client)
                .blocked_by("record_type_blocked".to_string())
        });
        return reply::render(query, &plan);
    }

    if engine.prefer_ipv6() && qtype == TYPE_A && domain_has_aaaa(engine, &domain).await {
        let plan = reply::block(query, reply::RESPONSE_NO_DATA)?;
        engine.note_query(false);
        engine.log_row(|| {
            row(&domain, false, qtype, started, app_name, client)
                .blocked_by("ipv6_preferred".to_string())
        });
        return reply::render(query, &plan);
    }

    if !engine.filter_dns() {
        return forward::forward(engine, query, &domain, qtype, started, app_name, client).await;
    }

    if engine.policy().is_active() && engine.policy().has_rules() {
        if let Some(verdict) = engine.policy().evaluate(&domain, app_name, qtype) {
            if let Some(reason) = crate::pause::effective_block(
                verdict.blocked,
                &verdict.reason,
                engine.block_paused(),
                engine.allowlist_only(),
            ) {
                return block(
                    engine, query, &domain, qtype, &reason, started, app_name, client,
                );
            }
        }
    }

    forward::forward(engine, query, &domain, qtype, started, app_name, client).await
}

/// Resolves AAAA internally to decide whether suppressing A is safe.
/// Failures count as "no AAAA" so IPv4-only names keep working.
async fn domain_has_aaaa(engine: &Arc<Engine>, domain: &str) -> bool {
    let query = crate::resolver::build_query(domain, TYPE_AAAA);
    if let Some(hit) = engine.cache().get(&query) {
        if !hit.stale {
            if let Some(extracted) = diting_dns_core::message::extract(&hit.wire) {
                return extracted.ips.iter().any(|ip| has_usable_aaaa(ip));
            }
        }
    }
    let Ok((response, _, _)) = flight::resolve(engine, &query).await else {
        return false;
    };
    let Some(extracted) = diting_dns_core::message::extract(&response) else {
        return false;
    };
    extracted.ips.iter().any(|ip| has_usable_aaaa(ip))
}

fn has_usable_aaaa(text: &str) -> bool {
    let Ok(std::net::IpAddr::V6(address)) = text.trim().parse::<std::net::IpAddr>() else {
        return false;
    };
    if address.is_unspecified() || address.is_loopback() || address.is_multicast() {
        return false;
    }
    let octets = address.octets();
    let link_local = octets[0] == 0xfe && (octets[1] & 0xc0) == 0x80;
    !link_local
}

#[allow(clippy::too_many_arguments)]
async fn standalone_rewrite(
    engine: &Arc<Engine>,
    query: &[u8],
    domain: &str,
    target: &str,
    qtype: u16,
    started: Instant,
    app_name: &str,
    client: &ClientMeta,
) -> Option<Vec<u8>> {
    if qtype != TYPE_A && qtype != TYPE_AAAA {
        return None;
    }
    let resolver = engine.resolver();
    if resolver.is_empty() {
        return None;
    }

    let target_query = crate::resolver::build_query(target, qtype);
    let response = match resolver.resolve(&target_query).await.0 {
        Ok(response) => response,
        Err(error) => {
            engine.log_error(&format!(
                "Rewrite target resolve failed for {target}: {error}"
            ));
            return None;
        }
    };

    let plan = reply::rewrite_cname(query, target, &response)?;
    if plan.is_not_applicable() {
        return None;
    }
    let wire = reply::render(query, &plan)?;
    engine.note_query(false);
    let resolved = first_address_text(&plan, qtype);
    engine.log_row(|| {
        row(domain, false, qtype, started, app_name, client)
            .resolved_ips(resolved)
            .blocked_by(format!("rewrite={target}"))
    });
    Some(wire)
}

#[allow(clippy::too_many_arguments)]
pub fn block(
    engine: &Arc<Engine>,
    query: &[u8],
    domain: &str,
    qtype: u16,
    blocked_by: &str,
    started: Instant,
    app_name: &str,
    client: &ClientMeta,
) -> Option<Vec<u8>> {
    let mode = engine.effective_block_response(domain);
    let plan = reply::block(query, mode as u8)?;
    let wire = reply::render(query, &plan)?;
    engine.note_query(true);
    engine.log_row(|| {
        row(domain, true, qtype, started, app_name, client)
            .blocked_by(blocked_by.to_string())
            .rcode(rcode_of_block(mode as u8))
    });
    Some(wire)
}

#[allow(clippy::too_many_arguments)]
pub fn servfail(
    engine: &Arc<Engine>,
    query: &[u8],
    domain: &str,
    qtype: u16,
    started: Instant,
    error: &str,
    app_name: &str,
    client: &ClientMeta,
) -> Option<Vec<u8>> {
    let plan = reply::servfail(query)?;
    let wire = reply::render(query, &plan)?;
    engine.note_query(false);
    engine.log_row(|| {
        row(domain, false, qtype, started, app_name, client)
            .error_message(error.to_string())
            .rcode("SERVFAIL")
    });
    Some(wire)
}

pub fn rcode_text(code: u16) -> String {
    match code {
        0 => "NOERROR",
        1 => "FORMERR",
        2 => "SERVFAIL",
        3 => "NXDOMAIN",
        4 => "NOTIMP",
        5 => "REFUSED",
        _ => "RCODE",
    }
    .to_string()
}

/// 盾响应类型：0 自定义 IP、1 NXDOMAIN、2 REFUSED、3 NODATA。
pub fn rcode_of_block(mode: u8) -> String {
    match mode {
        1 => "NXDOMAIN",
        2 => "REFUSED",
        _ => "NOERROR",
    }
    .to_string()
}

fn row(
    domain: &str,
    blocked: bool,
    qtype: u16,
    started: Instant,
    app_name: &str,
    client: &ClientMeta,
) -> LogRow {
    LogRow {
        domain: domain.to_string(),
        blocked,
        query_type: qtype,
        response_time_ms: started.elapsed().as_millis() as i64,
        app_name: app_name.to_string(),
        resolved_ips: String::new(),
        blocked_by: String::new(),
        error_message: String::new(),
        cached: false,
        ttl: 0,
        client_ip: client.ip.clone(),
        client_name: String::new(),
        protocol: client.protocol.clone(),
        upstream_provider: String::new(),
        rcode: String::new(),
        cache_hit: String::new(),
    }
}

pub struct LogRow {
    domain: String,
    blocked: bool,
    query_type: u16,
    response_time_ms: i64,
    app_name: String,
    resolved_ips: String,
    blocked_by: String,
    error_message: String,
    cached: bool,
    ttl: i64,
    client_ip: String,
    client_name: String,
    protocol: String,
    upstream_provider: String,
    rcode: String,
    cache_hit: String,
}

impl LogRow {
    pub fn resolved_ips(mut self, ips: impl Into<String>) -> Self {
        self.resolved_ips = ips.into();
        self
    }

    pub fn blocked_by(mut self, reason: impl Into<String>) -> Self {
        self.blocked_by = reason.into();
        self
    }

    pub fn error_message(mut self, message: impl Into<String>) -> Self {
        self.error_message = message.into();
        self
    }

    pub fn cached(mut self, cached: bool) -> Self {
        self.cached = cached;
        self
    }

    pub fn ttl(mut self, ttl: i64) -> Self {
        self.ttl = ttl;
        self
    }

    pub fn upstream(mut self, provider: impl Into<String>) -> Self {
        self.upstream_provider = provider.into();
        self
    }

    pub fn rcode(mut self, rcode: impl Into<String>) -> Self {
        self.rcode = rcode.into();
        self
    }

    pub fn cache_hit(mut self, hit: impl Into<String>) -> Self {
        self.cache_hit = hit.into();
        self
    }

    pub fn error_row(message: &str, timestamp_ms: i64) -> LogItem {
        LogItem {
            domain: String::new(),
            blocked: false,
            query_type: 0,
            response_time_ms: 0,
            app_name: String::new(),
            resolved_ips: String::new(),
            blocked_by: String::new(),
            error_message: message.to_string(),
            cached: false,
            timestamp_ms,
            ttl: 0,
            client_ip: String::new(),
            client_name: String::new(),
            protocol: String::new(),
            upstream_provider: String::new(),
            rcode: String::new(),
            cache_hit: String::new(),
        }
    }

    pub fn build(self, timestamp_ms: i64) -> LogItem {
        LogItem {
            domain: self.domain,
            blocked: self.blocked,
            query_type: self.query_type as i32,
            response_time_ms: self.response_time_ms,
            app_name: self.app_name,
            resolved_ips: self.resolved_ips,
            blocked_by: self.blocked_by,
            error_message: self.error_message,
            cached: self.cached,
            timestamp_ms,
            ttl: self.ttl,
            client_ip: self.client_ip,
            client_name: self.client_name,
            protocol: self.protocol,
            upstream_provider: self.upstream_provider,
            rcode: self.rcode,
            cache_hit: self.cache_hit,
        }
    }
}

fn first_address_text(plan: &ReplyPlan, qtype: u16) -> String {
    for record in &plan.answers {
        if record.rrtype != qtype {
            continue;
        }
        match record.rdata.len() {
            4 => return diting_dns_wire::format_ipv4(&record.rdata),
            16 => return diting_dns_wire::format_ipv6(&record.rdata),
            _ => {}
        }
    }
    String::new()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn aaaa_is_nodata_when_ipv6_is_blocked() {
        let engine = Arc::new(Engine::new());
        engine.set_block_ipv6(true);
        let query = crate::resolver::build_query("example.com", TYPE_AAAA);

        let response = engine
            .runtime()
            .block_on(serve_for_app(&engine, &query, "test"))
            .expect("an AAAA query must still get a reply");

        assert_eq!(response[3] & 0x0f, 0, "rcode must be NOERROR");
        assert_eq!(
            u16::from_be_bytes([response[6], response[7]]),
            0,
            "NODATA carries no answer records"
        );
    }

    #[test]
    fn usable_aaaa_ignores_null_loopback_link_local_and_multicast() {
        assert!(has_usable_aaaa("2001:db8::1"));
        assert!(!has_usable_aaaa("::"));
        assert!(!has_usable_aaaa("::1"));
        assert!(!has_usable_aaaa("fe80::1"));
        assert!(!has_usable_aaaa("ff02::1"));
        assert!(!has_usable_aaaa("192.0.2.1"));
        assert!(!has_usable_aaaa("not-an-ip"));
    }

    #[test]
    fn prefer_ipv6_can_be_toggled_independently_of_blocking() {
        let engine = Engine::new();
        assert!(!engine.prefer_ipv6());
        engine.set_prefer_ipv6(true);
        assert!(engine.prefer_ipv6());
        assert!(!engine.block_ipv6());
    }

    #[test]
    fn https_is_nodata_when_record_type_blocked() {
        let engine = Arc::new(Engine::new());
        let payload = r#"{"mode":"single","providers":[{"id":"p1","protocol":"PLAIN","server":"8.8.8.8:53","url":"","weight":1}],"blockResponse":"NXDOMAIN","privacy":{"blockRecordTypes":["HTTPS","SVCB"]}}"#;
        engine.apply_dns_config(payload).expect("config");
        let query = crate::resolver::build_query("example.com", 65);

        let response = engine
            .runtime()
            .block_on(serve_for_app(&engine, &query, "test"))
            .expect("a blocked record type still gets a reply");
        assert_eq!(response[3] & 0x0f, 0, "rcode must be NOERROR");
        assert_eq!(
            u16::from_be_bytes([response[6], response[7]]),
            0,
            "NODATA carries no answer records"
        );
        assert_eq!(engine.blocked_queries(), 1);
    }

    #[test]
    fn app_scoped_block_uses_the_flow_app_name() {
        let engine = Arc::new(Engine::new());
        engine.set_filter_dns(true);
        let error = engine.apply_rule_snapshot(
            r#"{"filterEnabled":true,"globalBlock":[],"appRules":{"com.example.app":{"block":["blocked.test"]}}}"#,
        );
        assert!(error.is_empty(), "{error}");
        let query = crate::resolver::build_query("blocked.test", TYPE_A);

        engine
            .runtime()
            .block_on(serve_for_app(&engine, &query, "com.example.app"))
            .expect("a blocked query answers without an upstream");
        assert_eq!(engine.blocked_queries(), 1, "the rule applies to its app");

        engine
            .runtime()
            .block_on(serve_for_app(&engine, &query, "com.other"))
            .expect("a forwarded query still answers");
        assert_eq!(engine.blocked_queries(), 1, "the rule is app-scoped");
    }
}
