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
