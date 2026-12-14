//! Android integration crate for the platform-neutral Diting runtime.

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
