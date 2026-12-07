pub use diting_dns64_core as dns64;
pub use diting_ratelimit_core as ratelimit;
pub use diting_safebrowsing_core as safebrowsing;

pub const LINKED_KERNELS: [(&str, u32); 3] = [
    ("safebrowsing", diting_safebrowsing_core::ABI_VERSION),
    ("dns64", diting_dns64_core::ABI_VERSION),
    ("ratelimit", diting_ratelimit_core::ABI_VERSION),
];

pub fn safebrowsing_engine(cache_size: i64, cache_ttl_ms: i64) -> diting_safebrowsing_core::Engine {
    diting_safebrowsing_core::Engine::new(cache_size, cache_ttl_ms)
}
