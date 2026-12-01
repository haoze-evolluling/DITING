use diting_go_compat::netaddr::split_host_port;
use diting_go_compat::text::{go_lower, go_trim_space};

use crate::rules::Rule;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Decision {
    pub matched: bool,
    pub blocked: bool,
    pub pattern: String,
    pub domain_host: String,
}

pub fn decide(rules: &[Rule], scheme: &str, host: &str, path: &str) -> Decision {
    let mut folded = go_lower(go_trim_space(host)).into_owned();
    if let Ok((parsed_host, port)) = split_host_port(&folded) {
        if (scheme == "http" && port == "80") || (scheme == "https" && port == "443") {
            folded = parsed_host.to_string();
        }
    }

    let path = if path.is_empty() { "/" } else { path };
    let url = go_lower(&format!("{scheme}://{folded}{path}")).into_owned();
    let host_path = go_lower(&format!("{folded}{path}")).into_owned();
    let folded_path = go_lower(path).into_owned();

    let mut best: Option<(usize, usize)> = None;
    let mut best_allow = false;
    for (index, rule) in rules.iter().enumerate() {
        if !rule.matches(&url, &host_path, &folded_path) {
            continue;
        }
        let length = rule.match_len();
        let better = match best {
            None => true,
            Some((best_length, _)) => {
                length > best_length || (length == best_length && rule.allow && !best_allow)
            }
        };
        if better {
            best = Some((length, index));
            best_allow = rule.allow;
        }
    }

    let domain_host = match split_host_port(&folded) {
        Ok((parsed_host, _port)) => parsed_host.to_string(),
        Err(_) => folded,
    };

    match best {
        Some((_, index)) => Decision {
            matched: true,
            blocked: !best_allow,
            pattern: rules[index].pattern.clone(),
            domain_host,
        },
        None => Decision {
            matched: false,
            blocked: false,
            pattern: String::new(),
            domain_host,
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::rules::normalize;

    fn rules(items: &[(&str, &str)]) -> Vec<Rule> {
        items
            .iter()
            .filter_map(|(kind, pattern)| normalize(kind, pattern))
            .collect()
    }

    #[test]
    fn host_path_rules_match_both_schemes() {
        let parsed = rules(&[("block", "ads.test/pixel.js")]);
        let http = decide(&parsed, "http", "ads.test", "/pixel.js?x=1");
        let https = decide(&parsed, "https", "ads.test", "/pixel.js");
        assert!(http.matched && http.blocked);
        assert!(https.matched && https.blocked);
        assert!(!decide(&parsed, "https", "safe.test", "/pixel.js").matched);
    }

    #[test]
    fn path_only_rules_match_any_host() {
        let parsed = rules(&[("block", "/telemetry/collect")]);
        let decision = decide(&parsed, "https", "any.test", "/telemetry/collect?x=1");
        assert!(decision.matched && decision.blocked);
        assert!(!decide(&parsed, "https", "any.test", "/other").matched);
    }

    #[test]
    fn the_longest_pattern_wins_and_allow_wins_ties() {
        let parsed = rules(&[
            ("block", "ads.test/track"),
            ("allow", "ads.test/track/ok"),
            ("allow", "ads.test/track"),
        ]);
        let ok = decide(&parsed, "https", "ads.test", "/track/ok");
        assert!(ok.matched && !ok.blocked);
        let blocked = decide(&parsed, "https", "ads.test", "/track/no");
        assert!(blocked.matched && !blocked.blocked, "allow tie wins");
    }

    #[test]
    fn scheme_rules_only_match_their_own_scheme() {
        let parsed = rules(&[("block", "https://ads.test/p")]);
        assert!(decide(&parsed, "https", "ads.test", "/p").blocked);
        assert!(!decide(&parsed, "http", "ads.test", "/p").matched);
    }
}
