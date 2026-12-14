# Diting Runtime

`diting-runtime` is the embeddable Rust network runtime. It owns DNS and proxy
processing, configuration state, tunnel sessions, and service lifecycle. It does
not depend on JNI or a platform TUN descriptor.

Add it to a Rust application with a workspace path dependency:

```toml
[dependencies]
diting-runtime = { path = "../diting-runtime" }
```

Start and stop the standalone DNS service through `Engine`:

```rust,no_run
use diting_runtime::Engine;
use std::sync::Arc;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let engine = Arc::new(Engine::new());
    engine.start_standalone(0)?;
    if let Some(port) = engine.standalone_port() {
        println!("DNS service listening on port {port}");
    }
    engine.stop();
    Ok(())
}
```

Applications that process routed packets implement `PacketLink` for their own
TUN, TAP, or virtual device and pass it to `Engine::start_full_with_link`. The
link is the only packet-device boundary: the runtime owns the network stack and
flow processing while the application owns device creation and permissions.

Platform services such as socket protection, UID lookup, and event delivery are
provided through runtime callback traits. Android keeps those adapters in
`diting-engine`; other applications can supply implementations for their host.

Host-controlled capabilities use individual runtime APIs:

| Capability | Runtime entry point | Default or host responsibility |
| --- | --- | --- |
| Packet device | `PacketLink` and `Engine::start_full_with_link` | Host creates and owns the TUN/TAP device and its permissions. |
| Socket routing | `Engine::protector()` with `protect::Protector` | Optional. Install before starting DNS or packet services when sockets need VPN exclusion or host binding. |
| Flow identity | `Engine::attribution()` with `UidResolver` and `AppUidResolver` | Optional. Without resolvers, UID and package attribution stay unknown. |
| System DNS | `Engine::set_system_dns` | Host supplies resolver addresses when system DNS should be used as fallback. |
| Upstream TLS roots | `Engine::set_upstream_trust` with `resolver::trust::UpstreamTrust` | Defaults to bundled ISRG roots and reads no host files. Install host roots before applying DNS config or starting MITM. |
| Events, traffic, proxy status, HTTP requests | `Engine::set_event_sink`, `set_traffic_sink`, outbound status sink, and `MitmSettings::set_http_log` | Optional host callbacks. |
| MITM certificate and blacklist persistence | `MitmState::start(cert_dir, ...)` | Host selects and provides a writable directory. The runtime owns files within that directory. |
| DNS configuration and rules | `apply_dns_config`, `apply_rule_snapshot`, and related setters | Host owns fetching, storage, and lifecycle; the runtime accepts in-memory data. |

Android's JNI adapter explicitly installs Android system roots using
`UpstreamTrust::platform()`. That compatibility loader reads Android Conscrypt and
system certificate directories. General purpose hosts can keep the bundled
default or construct an `UpstreamTrust` from their own root store. The desktop
resolver already loads native OS roots in `diting-desktop-core`.

The independent host example exercises standalone DNS, a custom `PacketLink`,
socket protection, and UID/package callbacks against a local DNS server:

~~~sh
cargo run -p diting-runtime --example host
cargo test -p diting-runtime --example host
~~~

It needs no JNI or Android application crate. This crate currently uses workspace
path dependencies and remains `publish = false`, so it is ready for workspace or
repository integrations; external consumers need the dependency graph to be
published or vendored before a standalone Cargo dependency can be provided.
