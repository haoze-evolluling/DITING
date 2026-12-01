use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};
use std::sync::Arc;

use super::Engine;

#[derive(Debug, Clone, PartialEq, Eq)]
struct Rule {
    network: IpAddr,
    prefix: u8,
    is_allow: bool,
    cidr: String,
}

/// DNS 解析后的 IP/CIDR 补充拦截。
///
/// 订阅里的 IP 规则无法在域名阶段匹配，只能在拿到 A/AAAA 记录后
/// 再按最长前缀判断。规则数量通常很少，线性扫描即可。
#[derive(Debug, Default)]
pub struct IpRuleStore {
    rules: Vec<Rule>,
}

impl IpRuleStore {
    pub fn from_json(payload: &str) -> Result<Self, String> {
        if payload.trim().is_empty() {
            return Ok(Self::default());
        }
        #[derive(serde::Deserialize)]
        struct RawRule {
            #[serde(default)]
            cidr: String,
            #[serde(default, rename = "isAllow")]
            is_allow: bool,
        }
        let decoded: Vec<RawRule> = serde_json::from_str(payload)
            .map_err(|error| format!("SetIpRules: invalid JSON: {error}"))?;
        let mut rules = Vec::with_capacity(decoded.len());
        for raw in decoded {
            if let Some(rule) = parse_rule(&raw.cidr, raw.is_allow) {
                rules.push(rule);
            }
        }
        Ok(Self { rules })
    }

    pub fn is_empty(&self) -> bool {
        self.rules.is_empty()
    }

    pub fn len(&self) -> usize {
        self.rules.len()
    }

    /// 任意一个解析地址命中屏蔽规则就拦截；允许规则按最长前缀优先，
    /// 前缀相同时允许规则胜出。
    pub fn blocked<'a>(&self, ips: impl Iterator<Item = &'a str>) -> Option<String> {
        for text in ips {
            let Ok(address) = text.trim().parse::<IpAddr>() else {
                continue;
            };
            let address = unmap(address);
            if let Some(rule) = self.best(address) {
                if !rule.is_allow {
                    return Some(rule.cidr.clone());
                }
            }
        }
        None
    }

    fn best(&self, address: IpAddr) -> Option<&Rule> {
        let mut best: Option<&Rule> = None;
        for rule in &self.rules {
            if !contains(rule, address) {
                continue;
            }
            match best {
                None => best = Some(rule),
                Some(current)
                    if rule.prefix > current.prefix
                        || (rule.prefix == current.prefix
                            && rule.is_allow
                            && !current.is_allow) =>
                {
                    best = Some(rule);
                }
                _ => {}
            }
        }
        best
    }
}

fn parse_rule(cidr: &str, is_allow: bool) -> Option<Rule> {
    let (base, prefix) = match cidr.split_once('/') {
        Some((base, bits)) => (base, Some(bits.parse::<u8>().ok()?)),
        None => (cidr, None),
    };
    let address = unmap(base.parse::<IpAddr>().ok()?);
    let max = match address {
        IpAddr::V4(_) => 32,
        IpAddr::V6(_) => 128,
    };
    let prefix = prefix.unwrap_or(max);
    if prefix > max {
        return None;
    }
    Some(Rule {
        network: mask(address, prefix),
        prefix,
        is_allow,
        cidr: cidr.to_string(),
    })
}

fn unmap(address: IpAddr) -> IpAddr {
    match address {
        IpAddr::V6(v6) => v6.to_ipv4_mapped().map_or(IpAddr::V6(v6), IpAddr::V4),
        address => address,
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

fn mask(address: IpAddr, prefix: u8) -> IpAddr {
    match address {
        IpAddr::V4(v4) => IpAddr::V4(Ipv4Addr::from(u32::from(v4) & mask4(prefix))),
        IpAddr::V6(v6) => IpAddr::V6(Ipv6Addr::from(u128::from(v6) & mask6(prefix))),
    }
}

fn contains(rule: &Rule, address: IpAddr) -> bool {
    match (rule.network, address) {
        (IpAddr::V4(network), IpAddr::V4(address)) => {
            u32::from(address) & mask4(rule.prefix) == u32::from(network)
        }
        (IpAddr::V6(network), IpAddr::V6(address)) => {
            u128::from(address) & mask6(rule.prefix) == u128::from(network)
        }
        _ => false,
    }
}

impl Engine {
    pub fn set_ip_rules(&self, payload: &str) -> Result<(), String> {
        let store = IpRuleStore::from_json(payload)?;
        *self
            .ip_rules
            .write()
            .unwrap_or_else(|error| error.into_inner()) = Arc::new(store);
        Ok(())
    }

    pub fn ip_rules(&self) -> Arc<IpRuleStore> {
        self.ip_rules
            .read()
            .unwrap_or_else(|error| error.into_inner())
            .clone()
    }

    pub fn ip_rules_blocked<'a>(&self, ips: impl Iterator<Item = &'a str>) -> Option<String> {
        if !self.filter_dns() {
            return None;
        }
        let store = self.ip_rules();
        if store.is_empty() {
            return None;
        }
        store.blocked(ips).map(|cidr| format!("ip_rule={cidr}"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_public_cidr_matches_only_its_range() {
        let store = IpRuleStore::from_json(
            r#"[{"cidr":"1.2.3.0/24","isAllow":false},{"cidr":"9.9.9.9","isAllow":false}]"#,
        )
        .expect("payload");
        assert_eq!(store.len(), 2);
        assert_eq!(
            store.blocked(["1.2.3.4"].into_iter()),
            Some("1.2.3.0/24".to_string())
        );
        assert_eq!(store.blocked(["1.2.4.4"].into_iter()), None);
        assert_eq!(
            store.blocked(["9.9.9.9"].into_iter()),
            Some("9.9.9.9".to_string())
        );
    }

    #[test]
    fn a_more_specific_allow_wins_and_ties_prefer_allow() {
        let store = IpRuleStore::from_json(
            r#"[{"cidr":"1.2.3.0/24","isAllow":false},
                {"cidr":"1.2.3.4","isAllow":true},
                {"cidr":"1.2.4.0/24","isAllow":false},
                {"cidr":"1.2.4.0/24","isAllow":true}]"#,
        )
        .expect("payload");
        assert_eq!(store.blocked(["1.2.3.4"].into_iter()), None);
        assert_eq!(
            store.blocked(["1.2.3.5"].into_iter()),
            Some("1.2.3.0/24".to_string())
        );
        assert_eq!(store.blocked(["1.2.4.9"].into_iter()), None);
    }

    #[test]
    fn ipv6_prefixes_and_ipv4_mapped_answers_match() {
        let store = IpRuleStore::from_json(r#"[{"cidr":"2001:db8::/32","isAllow":false}]"#)
            .expect("payload");
        assert_eq!(
            store.blocked(["2001:db8::1"].into_iter()),
            Some("2001:db8::/32".to_string())
        );
        assert_eq!(
            store.blocked(["::ffff:1.2.3.4"].into_iter()),
            None,
            "a mapped answer must not match an unrelated v6 prefix"
        );
    }

    #[test]
    fn malformed_payloads_are_reported() {
        assert!(IpRuleStore::from_json("[").is_err());
        assert!(IpRuleStore::from_json("").expect("empty").is_empty());
    }

    #[test]
    fn the_engine_only_blocks_while_dns_filtering_is_on() {
        let engine = Engine::new();
        engine
            .set_ip_rules(r#"[{"cidr":"1.2.3.0/24","isAllow":false}]"#)
            .expect("payload");
        assert_eq!(engine.ip_rules_blocked(["1.2.3.4"].into_iter()), None);
        engine.set_filter_dns(true);
        assert_eq!(
            engine.ip_rules_blocked(["1.2.3.4"].into_iter()),
            Some("ip_rule=1.2.3.0/24".to_string())
        );
    }
}
