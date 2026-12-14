//! Embeddable network runtime independent of application frameworks and device handles.
//!
//! Use [`Engine`] for DNS service and packet processing. Applications provide a
//! [`PacketLink`] for packet I/O and install callbacks for platform services.

pub mod attribution;
pub mod cache;
pub mod dns;
pub mod engine;
pub mod mitm;
pub mod netstack;
pub mod pause;
pub mod policy;
pub mod privacy;
pub mod standalone;
pub mod stats;
pub mod tunnel;

#[cfg(test)]
#[allow(dead_code)]
#[path = "../tests/support/wire.rs"]
mod test_wire;

pub use diting_engine_core::error::EngineError;
pub use diting_engine_core::{config, connection_limit, error, logs, outbound, protect, resolver};

pub use engine::Engine;
pub use tunnel::{LinkFault, MemoryLink, PacketLink};
