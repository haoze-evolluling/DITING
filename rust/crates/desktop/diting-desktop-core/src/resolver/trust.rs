use std::sync::Arc;

use diting_engine_core::resolver::trust::UpstreamTrust;
#[cfg(not(target_os = "android"))]
use diting_engine_core::resolver::trust::{add_pem_roots, BUNDLED_ROOTS};
#[cfg(not(target_os = "android"))]
use rustls::RootCertStore;

#[cfg(target_os = "android")]
pub fn os_trust() -> Arc<UpstreamTrust> {
    Arc::new(UpstreamTrust::platform())
}

#[cfg(not(target_os = "android"))]
pub fn os_trust() -> Arc<UpstreamTrust> {
    let mut roots = RootCertStore::empty();
    let native = rustls_native_certs::load_native_certs();
    let (accepted, _) = roots.add_parsable_certificates(native.certs);
    if accepted == 0 {
        eprintln!("[resolver] no operating-system CA certificates were loaded");
    }
    // rustls-native-certs 在 Windows 上只读取当前用户的 ROOT 库，系统库中的根证书
    // 以及尚未随系统更新下发的公共 CA（例如 GlobalSign ECC Root CA - R5）都会缺失，
    // 导致 dns.alidns.com 等 DoT 上游握手报 UnknownIssuer。用内置 Mozilla 根证书集
    // 兜底，保证离线与系统证书库不完整时公共 DoT/DoH 上游仍可校验通过。
    roots
        .roots
        .extend(webpki_roots::TLS_SERVER_ROOTS.iter().cloned());
    add_pem_roots(&mut roots, &BUNDLED_ROOTS);
    Arc::new(UpstreamTrust::from_roots(roots))
}

#[cfg(all(test, not(target_os = "android")))]
mod tests {
    #[test]
    fn os_trust_includes_the_bundled_public_roots() {
        let trust = super::os_trust();
        assert!(
            trust.roots().len() > 100,
            "expected the Mozilla root bundle, got {} roots",
            trust.roots().len()
        );
    }
}
