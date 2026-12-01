pub mod attribution;
pub mod cache;
pub mod dns;
pub mod engine;
pub mod jni;
pub mod mitm;
pub mod netstack;
pub mod panic_log;
pub mod pause;
pub mod policy;
pub mod privacy;
pub mod stage3;
pub mod standalone;
pub mod stats;
pub mod tunnel;

// The resolver, config, logging and egress core is platform-neutral and shared with the desktop
// service. Re-exporting it keeps the engine's historical `crate::config` / `crate::resolver` paths
// and its public API (`diting_engine::resolver::...`) working unchanged.
pub use diting_engine_core::error::EngineError;
pub use diting_engine_core::{config, connection_limit, error, logs, outbound, protect, resolver};

pub use engine::Engine;
