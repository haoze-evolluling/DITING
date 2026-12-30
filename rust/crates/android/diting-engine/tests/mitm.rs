mod support;

use std::sync::{Arc, Mutex};

use diting_engine::mitm::limits::{MemoryPressure, MitmLimits};
use diting_engine::mitm::{HttpLogSink, MitmSettings};
use diting_engine::resolver::trust::{add_pem_roots, UpstreamTrust};
use diting_engine::tunnel::stats::TunnelCounters;
use diting_engine::Engine;
use rustls::RootCertStore;

use support::mitm::{
    spawn_flow, spawn_mtls_origin, spawn_origin, spawn_plain_origin, Client, H2Client, HOST, PAGE,
};

const APP: &str = "com.test.app";
const UID: i32 = 10123;

const COSMETIC_RULES: &str = r##"{"globalHide":["#ad"],"globalException":[],"domains":{}}"##;

fn scratch(label: &str) -> String {
    let dir = std::env::temp_dir().join(format!(
        "diting-engine-mitm-{label}-{}-{}",
        std::process::id(),
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|elapsed| elapsed.as_micros())
            .unwrap_or(0)
    ));
    dir.to_string_lossy().into_owned()
}

fn engine_with_mitm(label: &str, origin_ca: Option<&str>) -> (Arc<Engine>, String, String) {
    let engine = Arc::new(Engine::new());
    let roots = match origin_ca {
        Some(pem) => {
            let mut roots = RootCertStore::empty();
            assert_eq!(add_pem_roots(&mut roots, &[pem]), 1, "the origin CA loads");
            roots
        }
        None => RootCertStore::empty(),
    };
    engine.set_upstream_trust(Arc::new(UpstreamTrust::from_roots(roots)));
    let dir = scratch(label);
    let (pem, messages) = engine.mitm_state().start(&dir, &engine.upstream_trust());
    assert!(!pem.is_empty(), "MITM started: {messages:?}");
    (engine, pem, dir)
}

fn counters() -> Arc<TunnelCounters> {
    Arc::new(TunnelCounters::default())
}

#[derive(Clone)]
struct HttpLog {
    rows: Arc<Mutex<Vec<Row>>>,
}

#[derive(Clone, Debug, PartialEq, Eq)]
struct Row {
    package: String,
    authority: String,
    protocol: String,
    outcome: String,
    rule: String,
}

impl HttpLog {
    fn install(engine: &Arc<Engine>) -> HttpLog {
        let log = HttpLog {
            rows: Arc::new(Mutex::new(Vec::new())),
        };
        engine
            .mitm_state()
            .settings()
            .set_http_log(Some(Arc::new(log.clone())));
        log
    }

    fn rows(&self) -> Vec<Row> {
        self.rows.lock().expect("rows").clone()
    }

    fn outcomes(&self) -> Vec<String> {
        self.rows().into_iter().map(|row| row.outcome).collect()
    }
}

impl HttpLogSink for HttpLog {
    fn event(&self, package: &str, authority: &str, protocol: &str, outcome: &str, rule: &str) {
        self.rows.lock().expect("rows").push(Row {
            package: package.to_string(),
            authority: authority.to_string(),
            protocol: protocol.to_string(),
            outcome: outcome.to_string(),
            rule: rule.to_string(),
        });
    }
}

fn settings(engine: &Arc<Engine>) -> &MitmSettings {
    engine.mitm_state().settings()
}

fn link_tag(host: &str) -> String {
    format!(r#"<link rel="stylesheet" href="https://local.pwhs.app/cosmetic.css?h={host}">"#)
}

fn page_with_link(host: &str) -> String {
    PAGE.replacen("<head>", &format!("<head>{}", link_tag(host)), 1)
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_tls_flow_is_decrypted_and_the_stylesheet_link_is_injected() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("decrypt", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("the client trusts the minted leaf");
    let (status, headers, body) = client
        .request(
            HOST,
            "/",
            &[("accept", "text/html,*/*"), ("accept-encoding", "gzip, br")],
        )
        .await;

    assert_eq!(status, 200);
    let text = String::from_utf8(body).expect("utf-8");
    assert_eq!(
        text,
        page_with_link(HOST),
        "the link is spliced into <head>"
    );
    assert!(
        headers.get("content-length").is_none() || headers.get("transfer-encoding").is_some(),
        "an injected body is re-framed: {headers:?}"
    );
    assert_eq!(
        origin.encoding_of(0),
        "",
        "the HTML request lost Accept-Encoding"
    );
    assert_eq!(origin.request_count(), 1);
    assert_eq!(
        origin.requests.lock().expect("requests")[0].0,
        format!("{HOST}:{}", origin.address.port()),
    );

    let session = engine.mitm_state().session().expect("the session is live");
    assert_eq!(client.peer_certificates.len(), 2, "leaf then root");
    assert_eq!(
        client.peer_certificates[1].as_ref(),
        session.certs().authority().ca_der(),
        "the root the client trusts is the engine's CA"
    );

    engine.mitm_state().stop();
    assert!(!engine.mitm_state().active());
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_gzipped_page_is_injected_and_the_connection_stays_usable() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("gzip", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, headers, body) = client.request(HOST, "/gzip", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(headers.get("content-encoding"), None, "the body is decoded");
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST)
    );

    let (status, _, body) = client.request(HOST, "/plain", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(body, b"not a page");
    assert_eq!(origin.request_count(), 2);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_plaintext_http_flow_is_relayed_and_injected() {
    let origin = spawn_plain_origin().await;
    let (engine, _, dir) = engine_with_mitm("http", None);
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_plain(bridge).await;
    let (status, _, body) = client.request(HOST, "/", &[("accept", "text/html")]).await;
    assert_eq!(status, 200);
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST)
    );
    assert_eq!(origin.request_count(), 1);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_local_asset_stylesheet_is_served_without_dialing_the_origin() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("assets", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(
        r##"{"globalHide":["#ad"],"globalException":[],
            "domains":{"upstream.test":{"hide":[".banner"],"exception":[]}}}"##,
    );
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, "local.pwhs.app", &ca_pem)
        .await
        .expect("the asset host's leaf is minted for it");
    let (status, headers, body) = client
        .request("local.pwhs.app", "/cosmetic.css?h=upstream.test", &[])
        .await;
    assert_eq!(status, 200);
    assert_eq!(
        headers
            .get("content-type")
            .and_then(|value| value.to_str().ok()),
        Some("text/css; charset=utf-8")
    );
    let css = String::from_utf8(body).expect("utf-8");
    assert!(css.contains("#ad { display: none !important; }"), "{css}");
    assert!(
        css.contains(".banner { display: none !important; }"),
        "{css}"
    );
    assert_eq!(
        origin.request_count(),
        0,
        "the asset never leaves the device"
    );

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_rewritten_host_answers_with_a_302_to_the_target() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("rewrite", Some(&origin.ca_pem));
    engine.set_rewrite_rules(r#"{"rewritten.test":"target.test"}"#);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, "rewritten.test", &ca_pem)
        .await
        .expect("handshake");
    let (status, headers, body) = client.request("rewritten.test", "/path?q=1", &[]).await;
    assert_eq!(status, 302);
    assert_eq!(
        headers
            .get("location")
            .and_then(|value| value.to_str().ok()),
        Some("https://target.test/path?q=1")
    );
    assert!(body.is_empty());
    assert_eq!(origin.request_count(), 0);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_bypassed_host_is_not_decrypted() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("bypass", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let session = engine.mitm_state().session().expect("the session is live");
    assert_eq!(session.filter().set_bypass_rules(HOST), 1);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("the passthrough relay keeps the handshake alive");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(body, PAGE.as_bytes(), "the page is not injected");
    assert_ne!(
        client.peer_certificates[1].as_ref(),
        session.certs().authority().ca_der(),
        "the client saw the origin's chain, not ours"
    );
    let _ = ca_pem;

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_blocked_host_is_dropped_before_the_handshake() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("blocked", Some(&origin.ca_pem));
    let log = HttpLog::install(&engine);
    assert_eq!(
        engine.apply_rule_snapshot(
            r#"{"filterEnabled":true,"globalBlock":["blocked.test"],
                "globalAllow":[],"globalImportant":[]}"#
        ),
        ""
    );
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let attempt = Client::connect_tls(bridge, "blocked.test", &ca_pem).await;
    assert!(attempt.is_err(), "the flow is dropped, not decrypted");
    assert_eq!(log.outcomes(), vec!["blocked".to_string()]);
    assert!(
        log.rows()[0].rule.contains("blocked.test"),
        "the matched rule is reported: {:?}",
        log.rows()[0]
    );
    assert_eq!(origin.request_count(), 0);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn an_mtls_upstream_is_blacklisted_and_relayed_transparently() {
    let origin = spawn_mtls_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("mtls", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let log = HttpLog::install(&engine);
    let session = engine.mitm_state().session().expect("the session is live");
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    // Upstream-first TLS sees the client-certificate request before the client
    // handshake, so the engine falls back to a transparent relay.
    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("the transparent relay keeps the origin handshake alive");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(
        body,
        PAGE.as_bytes(),
        "the page is relayed without injection"
    );
    assert_ne!(
        client.peer_certificates[1].as_ref(),
        session.certs().authority().ca_der(),
        "the client saw the origin's chain, not ours"
    );
    let _ = ca_pem;

    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    while std::time::Instant::now() < deadline && log.outcomes().is_empty() {
        std::thread::sleep(std::time::Duration::from_millis(20));
    }
    assert_eq!(log.outcomes(), vec!["handshake_failed".to_string()]);
    assert_eq!(log.rows()[0].rule, "client-certificate (mTLS) request");
    assert_eq!(
        session
            .filter()
            .blacklist_count(diting_engine::mitm::now_ms()),
        1
    );
    let file = std::fs::read_to_string(session.blacklist_path()).expect("the blacklist file");
    assert!(file.contains(HOST), "{file}");
    let diagnostics = engine
        .mitm_state()
        .diagnostics()
        .expect("the session is live");
    assert_eq!(
        diagnostics
            .failure_reasons
            .get("client-certificate (mtls) request"),
        Some(&1)
    );
    assert_eq!(
        diagnostics
            .blacklist_reasons
            .get("client-certificate (mtls) request"),
        Some(&1)
    );
    assert!(diagnostics
        .outcomes
        .keys()
        .any(|key| key.starts_with("handshake_failed:")));

    // A second connection is relayed straight from the persistent blacklist.
    let before = session.filter().stats().blacklist_hits;
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("a blacklisted host is relayed directly");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(body, PAGE.as_bytes());
    assert!(session.filter().stats().blacklist_hits > before);
    assert_eq!(origin.request_count(), 2);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_host_scope_narrows_interception_and_clears_to_the_default() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("scope", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let session = engine.mitm_state().session().expect("the session is live");

    let update = engine
        .mitm_state()
        .set_host_list_detailed("good.test\nbad host.test\n<all>")
        .expect("the session is live");
    assert_eq!(update.accepted, 1);
    assert_eq!(update.errors.len(), 2);

    let update = engine
        .mitm_state()
        .set_host_list_detailed("other.test")
        .expect("the session is live");
    assert_eq!(update.accepted, 1);
    assert!(update.errors.is_empty());
    assert!(session.filter().host_list_configured());
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("an out-of-scope host stays transparent");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(body, PAGE.as_bytes(), "out of scope is not injected");
    assert_eq!(session.filter().stats().intercepted, 0);

    let update = engine
        .mitm_state()
        .set_host_list_detailed(HOST)
        .expect("the session is live");
    assert_eq!(update.accepted, 1);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("an in-scope host is decrypted");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST)
    );
    assert_eq!(session.filter().stats().intercepted, 1);

    let update = engine
        .mitm_state()
        .set_host_list_detailed(&format!("-{HOST}\n*.test"))
        .expect("the session is live");
    assert_eq!(update.accepted, 2);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("an earlier exclusion wins over a wider include");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(body, PAGE.as_bytes());
    assert_eq!(session.filter().stats().intercepted, 1);

    let update = engine
        .mitm_state()
        .set_host_list_detailed("")
        .expect("the session is live");
    assert_eq!(update.accepted, 0);
    assert!(!session.filter().host_list_configured());
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("an empty scope restores the default interception");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST)
    );
    assert_eq!(session.filter().stats().intercepted, 2);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn mitm_limits_and_memory_pressure_apply_to_live_flows() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("limits", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);

    assert!(engine.mitm_state().set_limits_json("not json").is_err());
    assert!(engine
        .mitm_state()
        .set_limits_json(r#"{"maxSessions":0}"#)
        .is_err());
    assert_eq!(settings(&engine).limits(), MitmLimits::default());

    engine
        .mitm_state()
        .set_limits_json(r#"{"maxSessions":64,"maxResponseBodyBytes":1048576,"pressure":"high"}"#)
        .expect("valid limits");
    let limits = settings(&engine).limits();
    assert_eq!(limits.max_sessions, 64);
    assert_eq!(limits.max_response_body_bytes, 1_048_576);
    assert_eq!(limits.pressure, MemoryPressure::High);

    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(
        body,
        PAGE.as_bytes(),
        "high pressure skips injection but keeps forwarding"
    );

    engine
        .mitm_state()
        .set_memory_pressure(MemoryPressure::Normal);
    assert_eq!(settings(&engine).memory_pressure(), MemoryPressure::Normal);
    let (status, _, body) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST),
        "injection resumes at normal pressure"
    );

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn diagnostics_report_interception_outcomes_and_failures() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("diagnostics", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    let log = HttpLog::install(&engine);

    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, _, _) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    while std::time::Instant::now() < deadline && log.outcomes().is_empty() {
        std::thread::sleep(std::time::Duration::from_millis(20));
    }

    let diagnostics = engine
        .mitm_state()
        .diagnostics()
        .expect("the session is live");
    assert_eq!(diagnostics.stats.interception_checks, 1);
    assert_eq!(diagnostics.stats.intercepted, 1);
    assert_eq!(diagnostics.stats.bypassed, 0);
    assert_eq!(diagnostics.stats.blacklist_hits, 0);
    assert_eq!(diagnostics.stats.failures, 0);
    assert_eq!(diagnostics.outcomes.get("allowed"), Some(&1));
    assert!(diagnostics.failure_reasons.is_empty());
    assert!(diagnostics.blacklist_reasons.is_empty());
    assert_eq!(
        engine
            .mitm_state()
            .filter_stats()
            .expect("the session is live"),
        diagnostics.stats
    );

    let session = engine.mitm_state().session().expect("the session is live");
    assert_eq!(session.filter().set_bypass_rules(HOST), 1);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;
    let mut client = Client::connect_tls(bridge, HOST, &origin.ca_pem)
        .await
        .expect("bypassed host relays");
    let (status, _, _) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    while std::time::Instant::now() < deadline && log.outcomes().len() < 2 {
        std::thread::sleep(std::time::Duration::from_millis(20));
    }

    let diagnostics = engine
        .mitm_state()
        .diagnostics()
        .expect("the session is live");
    assert_eq!(diagnostics.stats.interception_checks, 2);
    assert_eq!(diagnostics.stats.intercepted, 1);
    assert_eq!(diagnostics.stats.bypassed, 1);
    assert_eq!(
        diagnostics.outcomes.get("passthrough:passthrough"),
        Some(&1)
    );

    engine.mitm_state().stop();
    assert!(engine.mitm_state().diagnostics().is_none());
    assert!(engine.mitm_state().filter_stats().is_none());
    assert!(engine.mitm_state().set_host_list_detailed(HOST).is_err());
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_default_alpn_offers_http2_to_the_client() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("h2", Some(&origin.ca_pem));
    settings(&engine).set_cosmetic_rules(COSMETIC_RULES);
    assert_eq!(
        settings(&engine).alpn_protocols(),
        vec![b"h2".to_vec(), b"http/1.1".to_vec()],
        "the default ALPN keeps HTTP/2 first"
    );
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = H2Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("the h2 client handshake");
    assert_eq!(client.alpn.as_deref(), Some(b"h2".as_slice()));
    assert_eq!(client.peer_certificates.len(), 2, "leaf then root");
    let (status, _, body) = client
        .request(HOST, "/", &[("accept", "text/html,*/*")])
        .await;
    assert_eq!(status, 200);
    assert_eq!(
        String::from_utf8(body).expect("utf-8"),
        page_with_link(HOST),
        "an h2 client gets the injected page"
    );
    assert_eq!(origin.request_count(), 1);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_client_that_rejects_the_leaf_records_a_handshake_failure() {
    let origin = spawn_origin().await;
    let (engine, _, dir) = engine_with_mitm("client_tls", Some(&origin.ca_pem));
    let log = HttpLog::install(&engine);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let other = spawn_origin().await;
    let refused = Client::connect_tls(bridge, HOST, &other.ca_pem).await;
    assert!(refused.is_err(), "the client rejects the minted leaf");
    assert_eq!(origin.request_count(), 0, "no upstream connection was made");

    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    while std::time::Instant::now() < deadline && log.outcomes().is_empty() {
        std::thread::sleep(std::time::Duration::from_millis(20));
    }
    assert_eq!(log.outcomes(), vec!["handshake_failed".to_string()]);
    assert_eq!(log.rows()[0].rule, "client_tls");

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn a_request_rule_answers_204_with_the_matched_pattern() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("request_rule", Some(&origin.ca_pem));
    let log = HttpLog::install(&engine);
    settings(&engine)
        .set_request_rules(r#"[{"pattern":"https://upstream.test/ads","kind":"block"}]"#)
        .expect("the rules parse");
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, _, body) = client.request(HOST, "/ads/banner.js", &[]).await;
    assert_eq!(status, 204);
    assert!(body.is_empty());
    assert_eq!(log.outcomes(), vec!["blocked".to_string()]);
    assert_eq!(log.rows()[0].rule, "https://upstream.test/ads");
    assert_eq!(origin.request_count(), 0);

    let (status, _, _) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);
    assert_eq!(origin.request_count(), 1);

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_http_log_rows_carry_the_package_and_protocol() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("http_log", Some(&origin.ca_pem));
    let log = HttpLog::install(&engine);
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, _, _) = client.request(HOST, "/", &[]).await;
    assert_eq!(status, 200);

    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    while std::time::Instant::now() < deadline && log.outcomes().is_empty() {
        std::thread::sleep(std::time::Duration::from_millis(20));
    }
    let rows = log.rows();
    assert_eq!(rows.len(), 1, "{rows:?}");
    assert_eq!(rows[0].package, APP);
    assert_eq!(rows[0].authority, HOST);
    assert_eq!(rows[0].protocol, "HTTPS");
    assert_eq!(rows[0].outcome, "allowed");

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_relay_counts_the_response_bytes_as_rx() {
    let origin = spawn_origin().await;
    let (engine, ca_pem, dir) = engine_with_mitm("traffic", Some(&origin.ca_pem));
    let bridge = spawn_flow(Arc::clone(&engine), counters(), origin.address, UID, APP).await;

    let mut client = Client::connect_tls(bridge, HOST, &ca_pem)
        .await
        .expect("handshake");
    let (status, _, _) = client.request(HOST, "/plain", &[]).await;
    assert_eq!(status, 200);

    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(5);
    let mut seen = 0u64;
    while std::time::Instant::now() < deadline && seen == 0 {
        std::thread::sleep(std::time::Duration::from_millis(20));
        seen = engine
            .traffic()
            .tick()
            .iter()
            .filter(|delta| delta.uid == UID)
            .map(|delta| delta.rx)
            .sum();
    }
    assert!(seen > 0, "the response bytes are counted for UID {UID}");

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[tokio::test(flavor = "multi_thread", worker_threads = 4)]
async fn the_ca_on_disk_survives_a_stop_and_start() {
    let origin = spawn_origin().await;
    let (engine, first_pem, dir) = engine_with_mitm("restart", Some(&origin.ca_pem));
    engine.mitm_state().stop();
    let (second_pem, messages) = engine.mitm_state().start(&dir, &engine.upstream_trust());
    assert_eq!(
        first_pem, second_pem,
        "the root is reloaded, not regenerated"
    );
    assert!(messages
        .iter()
        .any(|line| line.contains("loaded from disk")));
    assert!(std::path::Path::new(&dir).join("ca.crt").is_file());
    assert!(std::path::Path::new(&dir).join("ca.key").is_file());

    assert_eq!(diting_engine::mitm::ca_pem_from(&dir), first_pem);
    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}

#[test]
fn the_mitm_gate_only_intercepts_the_selected_apps_http_ports() {
    use diting_engine::netstack::TcpKey;
    use diting_engine::tunnel::gate::{admit_mitm_flow, FlowAction, FlowContext};
    use support::wire::endpoint_v4;

    let dir = scratch("gate");
    let engine = Arc::new(Engine::new());
    let (pem, messages) = engine.mitm_state().start(&dir, &engine.upstream_trust());
    assert!(!pem.is_empty(), "MITM started: {messages:?}");
    let session = engine.mitm_state().session().expect("the session is live");
    assert_eq!(session.filter().set_allowed_uids_csv(&UID.to_string()), 1);

    let context = FlowContext {
        uid: UID,
        app: APP.to_string(),
    };
    let app = endpoint_v4([10, 0, 0, 2], 40000);
    let https = TcpKey::new(endpoint_v4([93, 184, 216, 34], 443), app);
    let http = TcpKey::new(endpoint_v4([93, 184, 216, 34], 80), app);
    let mysql = TcpKey::new(endpoint_v4([93, 184, 216, 34], 3306), app);
    assert_eq!(
        admit_mitm_flow(&engine, &https, &context),
        FlowAction::Intercept
    );
    assert_eq!(
        admit_mitm_flow(&engine, &http, &context),
        FlowAction::Intercept
    );
    assert_eq!(
        admit_mitm_flow(&engine, &mysql, &context),
        FlowAction::Relay,
        "only :80 and :443 are intercepted"
    );
    let other = FlowContext {
        uid: UID + 1,
        app: "com.other.app".to_string(),
    };
    assert_eq!(
        admit_mitm_flow(&engine, &https, &other),
        FlowAction::Relay,
        "an app outside the allow list is relayed"
    );
    let private = TcpKey::new(endpoint_v4([192, 168, 1, 1], 443), app);
    assert_eq!(
        admit_mitm_flow(&engine, &private, &context),
        FlowAction::Relay
    );

    engine.mitm_state().stop();
    let _ = std::fs::remove_dir_all(dir);
}
