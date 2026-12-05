use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::time::Duration;

use futures_util::StreamExt;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;

use diting_desktop_api::config::{store, Config};
use diting_desktop_app::runtime::PlatformHandles;
use diting_desktop_core::querylog::Record;
use diting_desktop_ipc::ws::Event;
use diting_desktop_ipc::{AppRuntime, Server};

fn temp_root(tag: &str) -> PathBuf {
    std::env::temp_dir().join(format!(
        "diting-ipc-{tag}-{}-{}",
        std::process::id(),
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|duration| duration.as_nanos())
            .unwrap_or(0)
    ))
}

fn test_config(root: &Path) -> Config {
    let mut config = Config::default();
    config.ipc.listen_address = "127.0.0.1:0".to_string();
    config.ipc.auth_token = String::new();
    config.dns.udp_addresses = vec!["127.0.0.1:0".to_string()];
    config.dns.tcp_addresses = vec!["127.0.0.1:0".to_string()];
    config.query_log.file_enabled = false;
    config.query_log.data_dir = root.join("querylog").to_string_lossy().into_owned();
    config.filter.data_dir = root.join("filters").to_string_lossy().into_owned();
    config.cache.persist_enabled = false;
    config
}

async fn start(tag: &str, config: Config) -> (Arc<Server>, PathBuf) {
    let root = temp_root(tag);
    std::fs::create_dir_all(&root).unwrap();
    let path = root.join("config.json");
    let runtime = Arc::new(AppRuntime::with_platform(
        config,
        path.clone(),
        PlatformHandles::default(),
    ));
    let server = Arc::new(Server::new(runtime));
    server.start().await.unwrap();
    (server, root)
}

async fn send(addr: std::net::SocketAddr, request: String) -> (u16, String) {
    let mut stream = TcpStream::connect(addr).await.unwrap();
    let _ = stream.write_all(request.as_bytes()).await;
    let mut response = Vec::new();
    let _ = tokio::time::timeout(Duration::from_secs(5), stream.read_to_end(&mut response)).await;
    let text = String::from_utf8_lossy(&response).into_owned();
    let status = text
        .lines()
        .next()
        .and_then(|line| line.split_whitespace().nth(1))
        .and_then(|code| code.parse().ok())
        .unwrap_or(0);
    (status, text)
}

fn get(addr: std::net::SocketAddr, path: &str) -> impl std::future::Future<Output = (u16, String)> {
    send(
        addr,
        format!("GET {path} HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n"),
    )
}

#[tokio::test]
async fn health_uses_the_success_envelope() {
    let (server, root) = start("health", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();
    let (status, text) = get(addr, "/api/v1/health").await;
    assert_eq!(status, 200);
    assert!(text.contains("\"success\":true"));
    assert!(text.contains("\"data\":\"ok\""));
    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn unknown_api_route_is_json_404_and_spa_routes_fall_back() {
    let (server, root) = start("routes", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    let (status, text) = get(addr, "/api/v1/does-not-exist").await;
    assert_eq!(status, 404);
    assert!(text.contains("api endpoint not found"));

    let (status, text) = get(addr, "/dashboard/settings").await;
    assert_eq!(status, 200);
    assert!(text.contains("DITING") || text.contains("谛听"));

    let (status, _) = get(addr, "/api/v1/dns/start").await;
    assert_eq!(status, 405);

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn configured_token_is_required_but_loopback_stays_trusted_when_empty() {
    let mut config = test_config(Path::new("."));
    config.ipc.auth_token = "secret".to_string();
    let (server, root) = start("auth", config).await;
    let addr = server.addr().await.unwrap();

    let (status, text) = get(addr, "/api/v1/status").await;
    assert_eq!(status, 401);
    assert!(text.contains("unauthorized"));

    let (status, _) = send(
        addr,
        "GET /api/v1/status HTTP/1.1\r\nHost: 127.0.0.1\r\nAuthorization: Bearer secret\r\nConnection: close\r\n\r\n"
            .to_string(),
    )
    .await;
    assert_eq!(status, 200);

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn loopback_password_reset_returns_a_session_and_replaces_credentials() {
    let mut config = test_config(Path::new("."));
    let (hash, salt) = diting_desktop_ipc::auth::hash_password("secret", "");
    config.web.password_hash = hash;
    config.web.salt = salt;
    let (server, root) = start("reset", config).await;
    let addr = server.addr().await.unwrap();

    let body = r#"{"newPassword":"new-secret"}"#;
    let (status, text) = send(
        addr,
        format!(
            "POST /api/v1/auth/reset-password HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        ),
    )
    .await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"token\""));
    assert!(server.auth().verify_password("new-secret"));
    assert!(!server.auth().verify_password("secret"));

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn query_log_export_returns_csv_and_json_files() {
    let (server, root) = start("queryexport", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();
    server.runtime().querylog.record(Record {
        timestamp: 1_700_000_000_000,
        domain: "example.com".to_string(),
        qtype: "A".to_string(),
        client_ip: "192.168.1.10".to_string(),
        duration_ms: 12.5,
        status: "allowed".to_string(),
        ..Record::default()
    });

    let (status, text) = get(addr, "/api/v1/querylog/export?format=csv").await;
    assert_eq!(status, 200, "{text}");
    let lower = text.to_ascii_lowercase();
    assert!(lower.contains("content-type: text/csv"));
    assert!(lower.contains("content-disposition: attachment; filename=\"diting-querylog-"));
    assert!(lower.contains("x-diting-export-count: 1"));
    assert!(text.contains("example.com"));

    let (status, text) = get(addr, "/api/v1/querylog/export?format=json").await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"exported\":1"));
    assert!(text.contains("\"entries\""));
    assert!(text.contains("example.com"));

    let (status, text) = get(addr, "/api/v1/querylog/export?format=xml").await;
    assert_eq!(status, 400, "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn config_backup_export_redacts_credentials_and_import_restores_fields() {
    let mut config = test_config(Path::new("."));
    config.cache.max_ttl_seconds = 900;
    config.web.password_hash = "local-hash".to_string();
    config.web.salt = "local-salt".to_string();
    let (server, root) = start("configbackup", config).await;
    let addr = server.addr().await.unwrap();

    let (status, text) = get(addr, "/api/v1/config/export").await;
    assert_eq!(status, 200, "{text}");
    let lower = text.to_ascii_lowercase();
    assert!(lower.contains("content-disposition: attachment; filename=\"diting-config-"));
    assert!(text.contains("\"format\": \"diting-desktop-backup\""));
    assert!(text.contains("\"maxTtlSeconds\": 900"));
    assert!(!text.contains("local-hash"));
    assert!(!text.contains("local-salt"));

    let content = serde_json::json!({
        "format": "diting-desktop-backup",
        "version": 1,
        "exportedAt": 1_700_000_000_000_i64,
        "data": { "cache": { "maxTtlSeconds": 777 } }
    })
    .to_string();
    let body = serde_json::json!({ "content": content }).to_string();
    let (status, text) = send(
        addr,
        format!(
            "POST /api/v1/config/import HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        ),
    )
    .await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"sections\":1"));
    assert_eq!(
        server
            .runtime()
            .with_config(|config| config.cache.max_ttl_seconds),
        777
    );
    assert_eq!(
        server
            .runtime()
            .with_config(|config| config.web.password_hash.clone()),
        "local-hash"
    );

    let (status, text) = send(
        addr,
        format!(
            "POST /api/v1/config/import HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
            "{\"content\":\"not json\"}".len(),
            "{\"content\":\"not json\"}"
        ),
    )
    .await;
    assert_eq!(status, 400, "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn body_cap_rejects_oversized_payloads() {
    let (server, root) = start("body", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();
    let size = diting_desktop_ipc::server::MAX_BODY_BYTES + 1024;
    let mut request = format!(
        "POST /api/v1/dns/hosts/configure HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {size}\r\nConnection: close\r\n\r\n"
    )
    .into_bytes();
    request.extend(std::iter::repeat_n(b' ', size));
    let (status, text) = send(addr, String::from_utf8_lossy(&request).into_owned()).await;
    assert_eq!(status, 400);
    assert!(text.contains("4 MiB"));
    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn representative_handler_persists_a_temporary_config() {
    let root = temp_root("persist");
    std::fs::create_dir_all(&root).unwrap();
    let path = root.join("config.json");
    let (server, _) = start("persist", test_config(&root)).await;
    let addr = server.addr().await.unwrap();

    let body = r#"{"ttl":123}"#;
    let (status, text) = send(
        addr,
        format!(
            "POST /api/v1/dns/hosts/configure HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        ),
    )
    .await;
    let runtime_path = server.runtime().config_path();
    assert_eq!(status, 200, "{text}");
    let saved = store::load_config(&runtime_path).unwrap();
    assert_eq!(saved.hosts.ttl, 123);

    server.shutdown().await;
    let _ = std::fs::remove_file(path);
    let _ = std::fs::remove_dir_all(root);
    if let Some(parent) = runtime_path.parent() {
        let _ = std::fs::remove_dir_all(parent);
    }
}

#[tokio::test]
async fn restart_rebinds_to_the_configured_address() {
    let (server, root) = start("webrebind", test_config(Path::new("."))).await;
    let before = server.addr().await.unwrap();

    let probe = std::net::TcpListener::bind("127.0.0.1:0").unwrap();
    let target = probe.local_addr().unwrap();
    drop(probe);
    server
        .runtime()
        .update_config_in_memory(|config| config.ipc.listen_address = target.to_string());
    let after = server.restart().await.unwrap();
    assert_eq!(after, target);
    assert_ne!(before, after);
    let (status, text) = get(after, "/api/v1/health").await;
    assert_eq!(status, 200, "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn websocket_handshake_receives_broadcast_events() {
    let (server, root) = start("ws", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();
    let url = format!("ws://{addr}/api/v1/events");
    let (mut socket, _) = tokio_tungstenite::connect_async(url).await.unwrap();

    server.hub().broadcast(&Event::new(
        "query",
        serde_json::json!({"domain": "example.com"}),
    ));

    let message = tokio::time::timeout(Duration::from_secs(2), socket.next())
        .await
        .ok()
        .flatten()
        .expect("websocket message")
        .unwrap();
    let text = message.into_text().unwrap();
    assert!(text.contains("\"type\":\"query\""));
    assert!(text.contains("example.com"));

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

/// 1×1 的最小 PNG，用于验证自定义图片的落盘与读取链路。
const TINY_PNG: &str = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg==";

fn post_json(
    addr: std::net::SocketAddr,
    path: &str,
    body: &str,
) -> impl std::future::Future<Output = (u16, String)> {
    send(
        addr,
        format!(
            "POST {path} HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
            body.len()
        ),
    )
}

#[tokio::test]
async fn app_background_defaults_to_preset_and_is_configurable() {
    let (server, root) = start("appbg", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    // 主界面背景只对已登录用户可见：回环地址在未配置 IPC token 时视为可信，
    // 因此这里用非回环来源验证未登录确实会被拒绝。
    let (status, _) = send(
        addr,
        "GET /api/v1/app/background HTTP/1.1\r\nHost: 127.0.0.1\r\nOrigin: http://192.168.1.50:15999\r\nConnection: close\r\n\r\n"
            .to_string(),
    )
    .await;
    assert_eq!(status, 401);

    // 全新配置下主界面默认使用内置图片
    let (status, text) = get(addr, "/api/v1/app/background").await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"type\":\"preset\""), "{text}");
    assert!(text.contains("/backgrounds/default.jpg"), "{text}");

    // 切到网络链接后应立即生效
    let body = r#"{"type":"url","url":"https://example.com/app.jpg","opacity":30,"blur":4}"#;
    let (status, text) = post_json(addr, "/api/v1/app/background", body).await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("https://example.com/app.jpg"), "{text}");

    // 关闭图片后回到纯色
    let (status, text) = send(
        addr,
        "DELETE /api/v1/app/background HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n"
            .to_string(),
    )
    .await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"type\":\"none\""), "{text}");
    let (status, text) = get(addr, "/api/v1/app/background").await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"type\":\"none\""), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn login_and_app_background_images_do_not_overwrite_each_other() {
    let (server, root) = start("bgscope", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    let login_body =
        format!(r#"{{"type":"custom","url":"{TINY_PNG}","opacity":40,"blur":0}}"#);
    let (status, text) = post_json(addr, "/api/v1/auth/background", &login_body).await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"type\":\"custom\""), "{text}");

    // 主界面沿用「已上传图片」时不应命中登录页的图片
    let app_body = r#"{"type":"custom","url":"/api/v1/app/background/image","opacity":50,"blur":0}"#;
    let (status, text) = post_json(addr, "/api/v1/app/background", app_body).await;
    assert_eq!(status, 400, "{text}");

    // 上传主界面自己的图片
    let app_upload =
        format!(r#"{{"type":"custom","url":"{TINY_PNG}","opacity":50,"blur":0}}"#);
    let (status, text) = post_json(addr, "/api/v1/app/background", &app_upload).await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("/api/v1/app/background/image"), "{text}");

    // 两个范围的图片都可读取，且互不覆盖
    let (status, _) = get(addr, "/api/v1/auth/background/image").await;
    assert_eq!(status, 200);
    let (status, _) = get(addr, "/api/v1/app/background/image").await;
    assert_eq!(status, 200);
    assert!(root.join("login_bg.png").is_file());
    assert!(root.join("app_bg.png").is_file());

    // 关闭主界面背景只清理它自己的文件
    let (status, _) = send(
        addr,
        "DELETE /api/v1/app/background HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n"
            .to_string(),
    )
    .await;
    assert_eq!(status, 200);
    assert!(!root.join("app_bg.png").exists());
    assert!(root.join("login_bg.png").is_file());

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn upstream_test_failure_returns_a_200_result_instead_of_an_error() {
    let (server, root) = start("upstream-test", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    // 缺少服务器地址的 DoT 上游无法探测：应返回 200 且携带 success=false 的结果。
    let body = r#"{"protocol":"DOT","server":"","url":"","pin":""}"#;
    let (status, text) = post_json(addr, "/api/v1/upstream/test", body).await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"success\":true"), "{text}");
    assert!(text.contains("\"success\":false"), "{text}");
    assert!(text.contains("服务器地址"), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn upstream_configure_rejects_protocol_field_mismatches() {
    let (server, root) = start("upstream-mismatch", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    let doh_without_url = serde_json::json!({
        "providers": [{ "id": "doh", "protocol": "DOH", "server": "dns.alidns.com:443", "url": "" }]
    })
    .to_string();
    let (status, text) = post_json(addr, "/api/v1/upstream/configure", &doh_without_url).await;
    assert_eq!(status, 400, "{text}");
    assert!(text.contains("DoH"), "{text}");

    let dot_without_server = serde_json::json!({
        "providers": [{ "id": "dot", "protocol": "DOT", "server": "", "url": "https://dns.alidns.com/dns-query" }]
    })
    .to_string();
    let (status, text) = post_json(addr, "/api/v1/upstream/configure", &dot_without_server).await;
    assert_eq!(status, 400, "{text}");
    assert!(text.contains("服务器地址"), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn upstream_configure_rejects_invalid_pin_and_timeout() {
    let (server, root) = start("upstream-invalid", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    let bad_pin = serde_json::json!({
        "providers": [{
            "id": "pinned",
            "protocol": "DOT",
            "server": "dns.alidns.com:853",
            "pin": "AA:BB:CC"
        }]
    })
    .to_string();
    let (status, text) = post_json(addr, "/api/v1/upstream/configure", &bad_pin).await;
    assert_eq!(status, 400, "{text}");
    assert!(text.contains("证书指纹"), "{text}");

    let bad_timeout = serde_json::json!({ "fallbackTimeoutMs": 50 }).to_string();
    let (status, text) = post_json(addr, "/api/v1/upstream/configure", &bad_timeout).await;
    assert_eq!(status, 400, "{text}");
    assert!(text.contains("超时"), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn upstream_configure_normalizes_doh_urls() {
    let (server, root) = start("upstream-doh", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    let body = serde_json::json!({
        "providers": [{ "id": "doh", "protocol": "DOH", "url": "https://dns.alidns.com" }]
    })
    .to_string();
    let (status, text) = post_json(addr, "/api/v1/upstream/configure", &body).await;
    assert_eq!(status, 200, "{text}");

    let (status, text) = get(addr, "/api/v1/upstream").await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("https://dns.alidns.com/dns-query"), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}

#[tokio::test]
async fn status_reports_upstreams_skipped_by_the_runtime() {
    let (server, root) = start("upstream-skip", test_config(Path::new("."))).await;
    let addr = server.addr().await.unwrap();

    // 绕过接口校验写入一条旧配置：DoH 有服务器地址但没有 URL。
    server.runtime().update_config_in_memory(|config| {
        config.upstream.providers = vec![diting_desktop_api::config::ProviderConfig {
            id: "legacy-doh".to_string(),
            protocol: "DOH".to_string(),
            server: "dns.alidns.com:443".to_string(),
            url: String::new(),
            weight: 1,
            pin: String::new(),
        }];
    });

    let (status, text) = get(addr, "/api/v1/status").await;
    assert_eq!(status, 200, "{text}");
    assert!(text.contains("\"skippedReason\""), "{text}");
    assert!(text.contains("缺少DoH URL"), "{text}");
    assert!(text.contains("\"active\":false"), "{text}");

    server.shutdown().await;
    let _ = std::fs::remove_dir_all(root);
}
