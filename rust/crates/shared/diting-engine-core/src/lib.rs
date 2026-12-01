//! The platform-neutral half of the DNS engine.
//!
//! Both data planes build on this crate: the Android tunnel engine (`diting-engine`) and the
//! desktop service (`diting-desktop-core`). It owns the resolver and its four upstream transports,
//! bootstrap, the config documents, the protect hook, the structured event log and the egress
//! dialers. Nothing here knows about JNI, TUN devices or Android VpnService.

pub mod config;
pub mod connection_limit;
pub mod error;
pub mod logs;
pub mod outbound;
pub mod protect;
pub mod resolver;

pub use error::EngineError;
