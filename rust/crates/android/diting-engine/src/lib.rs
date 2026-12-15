//! Android integration crate for the platform-neutral Diting runtime.
//!
//! Breaking API change from the runtime split: the fd-based `Engine::start_full`
//! and `Engine::restart_full` methods were removed. Android callers open
//! [`tunnel::TunFd`] and pass it to `Engine::start_full_with_link` or
//! `Engine::restart_full_with_link` instead.

pub mod jni;
pub mod panic_log;

/// Android packet descriptor support layered over the portable packet link API.
pub mod tunnel {
    pub mod fd;

    pub use diting_runtime::tunnel::{
        dnsflow, gate, link, queue, relay, session, stats, writeback, Inbound, LinkFault,
        MemoryLink, PacketLink, Session, TunnelCounters,
    };
    pub use fd::TunFd;
}

pub use diting_engine_core::{config, connection_limit, error, logs, outbound, protect, resolver};
pub use diting_runtime::Engine;
pub use diting_runtime::{
    attribution, cache, dns, engine, mitm, netstack, pause, policy, privacy, standalone, stats,
    EngineError,
};
