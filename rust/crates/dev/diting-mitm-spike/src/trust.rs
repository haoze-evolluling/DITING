use std::fs;
use std::path::{Path, PathBuf};

use der::Decode;
use rustls::RootCertStore;
use x509_cert::ext::pkix::certpolicy::CertificatePolicies;
use x509_cert::Certificate;

pub const ISRG_ROOT_X1_PEM: &str = include_str!("res/isrg-root-x1.pem");
pub const ISRG_ROOT_X2_PEM: &str = include_str!("res/isrg-root-x2.pem");

pub const BUNDLED_ROOTS: [&str; 2] = [ISRG_ROOT_X1_PEM, ISRG_ROOT_X2_PEM];

pub const ANDROID_CERT_DIRECTORIES: [&str; 2] = [
    "/system/etc/security/cacerts",
    "/apex/com.android.conscrypt/cacerts",
];

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub struct RootStoreReport {
    pub directories: usize,
    pub files: usize,
    pub system_certs: usize,
    pub bundled_certs: usize,
}

pub fn upstream_root_store() -> (RootCertStore, RootStoreReport) {
    let mut roots = RootCertStore::empty();
    let mut report = RootStoreReport::default();
    for directory in ANDROID_CERT_DIRECTORIES {
        let (files, certs) = load_directory(&mut roots, Path::new(directory));
        if files > 0 {
            report.directories += 1;
            report.files += files;
            report.system_certs += certs;
        }
    }
    report.bundled_certs = add_pem_roots(&mut roots, &BUNDLED_ROOTS);
    (roots, report)
}

pub fn add_pem_roots(roots: &mut RootCertStore, pems: &[&str]) -> usize {
    let mut added = 0;
    for pem in pems {
        let mut reader = std::io::BufReader::new(pem.as_bytes());
        let certs = rustls_pemfile::certs(&mut reader).filter_map(Result::ok);
        let (accepted, _) = roots.add_parsable_certificates(certs);
        added += accepted;
    }
    added
}

pub fn load_directory(roots: &mut RootCertStore, directory: &Path) -> (usize, usize) {
    let Ok(entries) = fs::read_dir(directory) else {
        return (0, 0);
    };
    let mut files = 0;
    let mut certs = 0;
    let mut paths: Vec<PathBuf> = entries
        .filter_map(Result::ok)
        .map(|entry| entry.path())
        .filter(|path| path.is_file())
        .collect();
    paths.sort();
    for path in paths {
        let Ok(bytes) = fs::read(&path) else {
            continue;
        };
        files += 1;
        let mut reader = std::io::BufReader::new(bytes.as_slice());
        let parsed = rustls_pemfile::certs(&mut reader).filter_map(Result::ok);
        let (accepted, _) = roots.add_parsable_certificates(parsed);
        certs += accepted;
    }
    (files, certs)
}

pub fn policy_identifiers(cert_der: &[u8]) -> Vec<String> {
    let Ok(cert) = Certificate::from_der(cert_der) else {
        return Vec::new();
    };
    let Some(extensions) = cert.tbs_certificate().extensions() else {
        return Vec::new();
    };
    let mut identifiers = Vec::new();
    for extension in extensions {
        if extension.extn_id != const_oid::db::rfc5912::ID_CE_CERTIFICATE_POLICIES {
            continue;
        }
        let Ok(policies) = CertificatePolicies::from_der(extension.extn_value.as_bytes()) else {
            continue;
        };
        for policy in policies.0 {
            identifiers.push(policy.policy_identifier.to_string());
        }
    }
    identifiers
}

pub fn is_extended_validation(cert_der: &[u8]) -> bool {
    let identifiers = policy_identifiers(cert_der);
    let borrowed: Vec<&str> = identifiers.iter().map(String::as_str).collect();
    diting_cert_core::ev::is_extended_validation(&borrowed)
}
