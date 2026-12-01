use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};

use crate::models::{ParsedIpRule, REWRITE_IPV4, REWRITE_IPV6};

pub(crate) fn rewrite_type_for(address: &str) -> &'static str {
    if address.contains(':') {
        REWRITE_IPV6
    } else {
        REWRITE_IPV4
    }
}

pub(crate) enum IpCandidate {
    NotIp,
    Ignored,
    Rule(ParsedIpRule),
}

/// 识别 `1.2.3.4`、`1.2.3.0/24`、`||1.2.3.4^` 这类单行 IP 规则。
///
/// 私网、回环、过宽网段返回 `Ignored`，避免它们继续被当作域名规则；
/// 只有公网地址才产生可下发的 IP 规则。
pub(crate) fn parse_ip_rule(value: &str, original: &str, is_allow: bool) -> IpCandidate {
    let Some(candidate) = ip_literal_candidate(value) else {
        return IpCandidate::NotIp;
    };
    let Some(cidr) = public_ip_cidr(&candidate) else {
        return IpCandidate::Ignored;
    };
    IpCandidate::Rule(ParsedIpRule {
        cidr,
        raw_line: original.to_string(),
        is_allow,
    })
}

fn ip_literal_candidate(value: &str) -> Option<String> {
    let stripped = if let Some(rest) = value.strip_prefix("||") {
        rest
    } else {
        value.trim_start_matches('|')
    };
    let candidate = stripped.trim_end_matches(['|', '^']).trim();
    if candidate.is_empty()
        || candidate
            .chars()
            .any(|ch| ch.is_whitespace() || matches!(ch, ',' | ';' | '!'))
    {
        return None;
    }
    let base = candidate
        .split_once('/')
        .map_or(candidate, |(base, _)| base);
    base.parse::<IpAddr>().ok()?;
    Some(candidate.to_string())
}

fn public_ip_cidr(text: &str) -> Option<String> {
    let (base, prefix) = match text.split_once('/') {
        Some((base, bits)) => (base, Some(bits.parse::<u8>().ok()?)),
        None => (text, None),
    };
    let address = base.parse::<IpAddr>().ok()?;
    let address = match address {
        IpAddr::V6(v6) => match v6.to_ipv4_mapped() {
            Some(v4) => IpAddr::V4(v4),
            None => IpAddr::V6(v6),
        },
        ip => ip,
    };
    let max = match address {
        IpAddr::V4(_) => 32,
        IpAddr::V6(_) => 128,
    };
    let prefix = prefix.unwrap_or(max);
    if prefix > max {
        return None;
    }
    match address {
        IpAddr::V4(v4) => {
            if prefix < 8 || !is_public_blockable_v4(v4) {
                return None;
            }
            if prefix == 32 {
                return Some(v4.to_string());
            }
            let network = Ipv4Addr::from(u32::from(v4) & mask4(prefix));
            Some(format!("{network}/{prefix}"))
        }
        IpAddr::V6(v6) => {
            if prefix < 16 || !is_public_blockable_v6(v6) {
                return None;
            }
            if prefix == 128 {
                return Some(v6.to_string());
            }
            let network = Ipv6Addr::from(u128::from(v6) & mask6(prefix));
            Some(format!("{network}/{prefix}"))
        }
    }
}

fn mask4(prefix: u8) -> u32 {
    if prefix == 0 {
        0
    } else {
        u32::MAX << (32 - prefix)
    }
}

fn mask6(prefix: u8) -> u128 {
    if prefix == 0 {
        0
    } else {
        u128::MAX << (128 - prefix)
    }
}

fn is_public_blockable_v4(address: Ipv4Addr) -> bool {
    let octets = address.octets();
    if address.is_loopback()
        || address.is_private()
        || address.is_link_local()
        || address.is_broadcast()
        || address.is_documentation()
        || address.is_multicast()
        || address.is_unspecified()
    {
        return false;
    }
    // 0.0.0.0/8、CGNAT 100.64.0.0/10 与广播地址都不适合作为拦截目标。
    if octets[0] == 0 || (octets[0] == 100 && (octets[1] & 0xC0) == 64) {
        return false;
    }
    !(octets[0] == 255 && octets[1] == 255 && octets[2] == 255 && octets[3] == 255)
}

fn is_public_blockable_v6(address: Ipv6Addr) -> bool {
    if address.is_loopback()
        || address.is_unspecified()
        || address.is_multicast()
        || address.is_unicast_link_local()
    {
        return false;
    }
    // Unique local address（fc00::/7）与 IPv4 映射地址同样跳过。
    let octets = address.octets();
    !(octets[0] & 0xfe == 0xfc || address.to_ipv4_mapped().is_some())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn cidr(value: &str) -> Option<String> {
        match parse_ip_rule(value, value, false) {
            IpCandidate::Rule(rule) => Some(rule.cidr),
            _ => None,
        }
    }

    #[test]
    fn canonicalizes_public_hosts_and_prefixes() {
        assert_eq!(cidr("1.2.3.4").as_deref(), Some("1.2.3.4"));
        assert_eq!(cidr("||1.2.3.0/24^").as_deref(), Some("1.2.3.0/24"));
        assert_eq!(cidr("1.2.3.4/24").as_deref(), Some("1.2.3.0/24"));
        assert_eq!(cidr("2001:db8::1/32").as_deref(), Some("2001:db8::/32"));
        assert_eq!(cidr("2001:db8::1").as_deref(), Some("2001:db8::1"));
    }

    #[test]
    fn rejects_private_loopback_and_broad_prefixes() {
        for value in [
            "10.0.0.1",
            "127.0.0.1",
            "0.0.0.0",
            "100.64.0.1",
            "1.0.0.0/7",
        ] {
            assert!(matches!(
                parse_ip_rule(value, value, false),
                IpCandidate::Ignored
            ));
        }
    }

    #[test]
    fn plain_domains_and_paths_are_not_ip_rules() {
        for value in ["example.com", "ads.example/path", "/ads/banner.js", "*/ad"] {
            assert!(matches!(
                parse_ip_rule(value, value, false),
                IpCandidate::NotIp
            ));
        }
    }
}
