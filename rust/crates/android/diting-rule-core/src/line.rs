use crate::domain::{normalize_domain, normalize_domain_pattern, utf16_len};
use crate::ip::{parse_ip_rule, IpCandidate};
use crate::keys::{ip_key, rule_key, url_key};
use crate::models::{
    CategorizedLine, ParsedCosmeticRule, ParsedRemoveParamRule, ParsedRewriteRule, ParsedRule,
    ParsedScriptletRule, ParsedUrlRule,
};
use crate::modifiers::{apply_modifiers, is_valid_regex, ModifierRejection, ModifierState};

const COSMETIC_DELIMITERS: [&str; 5] = ["#$@#", "#@#", "##", "#?#", "#$#"];

const SCRIPTLET_MARKERS: [(&str, bool); 4] = [
    ("#@%#//scriptlet(", true),
    ("#@#+js(", true),
    ("#%#//scriptlet(", false),
    ("##+js(", false),
];

pub fn is_cosmetic_rule_line(line: &str) -> bool {
    COSMETIC_DELIMITERS
        .iter()
        .any(|delimiter| line.contains(delimiter))
        || line.contains("#%#//scriptlet(")
        || line.contains("#@%#//scriptlet(")
}

fn comment_search_start(line: &str, allow: bool) -> usize {
    let offset = if allow && line.starts_with("@@") {
        2
    } else {
        0
    };
    if utf16_len(line) <= offset + 1 || !line.as_bytes()[offset..].starts_with(b"/") {
        return 0;
    }
    let rest = &line[offset + 1..];
    let token_len = rest
        .char_indices()
        .find(|(_, c)| c.is_whitespace())
        .map_or(rest.len(), |(index, _)| index);
    let token_end = offset + 1 + token_len;
    match line[..token_end].rfind('/') {
        Some(closing) if closing > offset => closing + 1,
        _ => 0,
    }
}

fn starts_with_ignore_ascii_case(value: &str, prefix: &str) -> bool {
    value.len() >= prefix.len()
        && value.as_bytes()[..prefix.len()].eq_ignore_ascii_case(prefix.as_bytes())
}

fn is_url_or_path_rule(value: &str) -> bool {
    if starts_with_ignore_ascii_case(value, "http://")
        || starts_with_ignore_ascii_case(value, "https://")
    {
        return true;
    }
    if starts_with_ignore_ascii_case(value, "|http://")
        || starts_with_ignore_ascii_case(value, "|https://")
    {
        return true;
    }
    if let Some(rest) = value.strip_prefix("||") {
        if rest.contains('/') {
            return true;
        }
    }
    if value.starts_with("*/") && utf16_len(value) > 2 {
        return true;
    }
    if value.starts_with('/') && !value.ends_with('/') && utf16_len(value) > 2 {
        return true;
    }
    false
}

fn clean_url_pattern(value: &str) -> String {
    let without_domain_marker = value.strip_prefix("||").unwrap_or(value);
    let without_anchor = without_domain_marker
        .strip_prefix('|')
        .unwrap_or(without_domain_marker);
    without_anchor.trim_end_matches('^').trim().to_string()
}

fn domain_candidate(value: &str) -> Option<&str> {
    if let Some(rest) = value.strip_prefix("||") {
        return Some(rest.trim_end_matches('^'));
    }
    if value.starts_with('|') || value.ends_with('|') {
        let anchored = value
            .trim_start_matches('|')
            .trim_end_matches(['|', '^'])
            .trim();
        if anchored.is_empty() || anchored.contains('/') {
            return None;
        }
        return Some(anchored);
    }
    Some(value.trim_end_matches('^'))
}

fn remove_param_pattern(value: &str, is_regex: bool) -> Option<String> {
    if is_regex {
        return None;
    }
    if is_url_or_path_rule(value) {
        let pattern = clean_url_pattern(value);
        if pattern.is_empty() {
            return None;
        }
        let without_scheme = pattern
            .strip_prefix("http://")
            .or_else(|| pattern.strip_prefix("https://"))
            .unwrap_or(&pattern);
        return Some(without_scheme.to_string());
    }
    let candidate = domain_candidate(value)?;
    if candidate == "*" {
        return Some(String::from("*"));
    }
    normalize_domain(candidate)
}

fn split_scriptlet_args(body: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut current = String::new();
    let mut quote: Option<char> = None;
    let mut escaped = false;
    for ch in body.chars() {
        if escaped {
            current.push(ch);
            escaped = false;
            continue;
        }
        if ch == '\\' {
            escaped = true;
            continue;
        }
        if let Some(quote_char) = quote {
            if ch == quote_char {
                quote = None;
            } else {
                current.push(ch);
            }
            continue;
        }
        match ch {
            '\'' | '"' => quote = Some(ch),
            ',' => {
                out.push(std::mem::take(&mut current));
            }
            _ => current.push(ch),
        }
    }
    out.push(current);
    out
}

fn parse_scriptlet_line(line: &str, original: &str) -> Option<CategorizedLine> {
    let (marker, is_exception) = SCRIPTLET_MARKERS
        .iter()
        .find(|(marker, _)| line.contains(marker))?;
    let index = line.find(marker)?;
    let domain_part = line[..index].trim();
    let rest = &line[index + marker.len()..];
    let Some(close) = rest.rfind(')') else {
        return Some(CategorizedLine::invalid());
    };
    let parts = split_scriptlet_args(&rest[..close]);
    if parts.is_empty() {
        return Some(CategorizedLine::invalid());
    }
    let name = parts[0].trim().to_string();
    if name.is_empty() && !is_exception {
        return Some(CategorizedLine::invalid());
    }
    let args: Vec<&str> = parts[1..].iter().map(|arg| arg.trim()).collect();
    let args_json = serde_json::to_string(&args).unwrap_or_else(|_| String::from("[]"));
    let domains: Vec<&str> = if domain_part.is_empty() {
        vec![""]
    } else {
        domain_part
            .split(',')
            .map(str::trim)
            .filter(|domain| !domain.is_empty())
            .collect()
    };
    if domains.is_empty() {
        return Some(CategorizedLine::invalid());
    }
    Some(CategorizedLine {
        scriptlet_rules: domains
            .into_iter()
            .map(|domain| ParsedScriptletRule {
                domain: domain.to_lowercase(),
                name: name.clone(),
                args_json: args_json.clone(),
                raw_line: original.to_string(),
                is_exception: *is_exception,
            })
            .collect(),
        ..CategorizedLine::default()
    })
}

fn parse_cosmetic_line(line: &str, original: &str) -> Option<CategorizedLine> {
    if ["#@?#", "#@$#", "#?#", "#$#", "#$@#"]
        .iter()
        .any(|marker| line.contains(marker))
    {
        // Extended CSS (`#?#`) and style rules (`#$#`) need a script/CSS
        // runtime DITING does not have; counting them as unsupported is
        // better than emitting invalid CSS selectors.
        return Some(CategorizedLine::unsupported());
    }
    let is_exception = line.contains("#@#");
    let delimiter = *COSMETIC_DELIMITERS
        .iter()
        .find(|delimiter| line.contains(*delimiter))?;
    let index = line.find(delimiter)?;
    let domain_part = line[..index].trim();
    let selector_part = line[index + delimiter.len()..].trim();
    if selector_part.is_empty() {
        return Some(CategorizedLine::invalid());
    }
    let domains: Vec<&str> = if domain_part.is_empty() {
        vec![""]
    } else {
        domain_part
            .split(',')
            .map(str::trim)
            .filter(|domain| !domain.is_empty() && !domain.starts_with('~'))
            .collect()
    };
    if domains.is_empty() {
        return Some(CategorizedLine::invalid());
    }
    Some(CategorizedLine {
        cosmetic_rules: domains
            .into_iter()
            .map(|domain| ParsedCosmeticRule {
                domain: domain.to_string(),
                selector: selector_part.to_string(),
                raw_line: original.to_string(),
                is_exception,
            })
            .collect(),
        ..CategorizedLine::default()
    })
}

pub fn parse_line_without_state(line: &str, original: &str, allow: bool) -> CategorizedLine {
    if let Some(scriptlet) = parse_scriptlet_line(line, original) {
        return scriptlet;
    }
    if let Some(cosmetic) = parse_cosmetic_line(line, original) {
        return cosmetic;
    }

    let search_start = comment_search_start(line, allow);
    let hash_index = line[search_start..]
        .find('#')
        .map(|index| index + search_start);
    let mut value: &str = match hash_index {
        None => line.trim(),
        Some(index) => {
            let before = &line[..index];
            let ends_with_space = before.chars().next_back().is_none_or(char::is_whitespace);
            if !ends_with_space {
                return CategorizedLine::unsupported();
            }
            before.trim()
        }
    };
    if value.is_empty() {
        return CategorizedLine::invalid();
    }
    if allow {
        value = value.strip_prefix("@@").unwrap_or(value);
    }

    let mut is_regex = false;
    let mut regex_pattern = "";
    let mut modifier_spec: Option<&str> = None;

    if value.starts_with('/') {
        let Some(last_slash) = value.rfind('/').filter(|index| *index > 0) else {
            return CategorizedLine::invalid();
        };
        let extracted = value[1..last_slash].trim();
        if extracted.is_empty() || !is_valid_regex(extracted) {
            return CategorizedLine::invalid();
        }
        is_regex = true;
        regex_pattern = extracted;
        let tail = value[last_slash + 1..].trim();
        if !tail.is_empty() {
            match tail.strip_prefix('$') {
                Some(spec) => modifier_spec = Some(spec),
                None => return CategorizedLine::invalid(),
            }
        }
        value = "";
    }

    if !is_regex {
        if let Some(index) = value.find('$') {
            modifier_spec = Some(&value[index + 1..]);
            value = value[..index].trim();
        }
    }

    let mut state = ModifierState::default();
    if let Some(spec) = modifier_spec.filter(|spec| !spec.is_empty()) {
        if let Err(rejection) = apply_modifiers(spec, &mut state) {
            return match rejection {
                ModifierRejection::Invalid => CategorizedLine::invalid(),
                ModifierRejection::Unsupported => CategorizedLine::unsupported(),
                ModifierRejection::Ignored => CategorizedLine::ignored(),
            };
        }
    }
    if state.demoted && allow {
        return CategorizedLine::ignored();
    }

    if let Some(param) = state.removeparam.clone() {
        if allow {
            return CategorizedLine::ignored();
        }
        let Some(pattern) = remove_param_pattern(value, is_regex) else {
            return CategorizedLine::invalid();
        };
        return CategorizedLine {
            removeparam_rules: vec![ParsedRemoveParamRule {
                pattern,
                param,
                raw_line: original.to_string(),
            }],
            ..CategorizedLine::default()
        };
    }

    if !is_regex
        && state.rewrite_type.is_none()
        && state.rewrite_value.is_none()
        && !state.rewrite_is_block
    {
        match parse_ip_rule(value, original, allow) {
            IpCandidate::NotIp => {}
            IpCandidate::Ignored => return CategorizedLine::ignored(),
            IpCandidate::Rule(rule) => {
                if state.is_badfilter {
                    return CategorizedLine::badfiltered(ip_key(&rule.cidr, allow));
                }
                return CategorizedLine {
                    ip_rules: vec![rule],
                    ..CategorizedLine::default()
                };
            }
        }
    }

    if !is_regex && is_url_or_path_rule(value) {
        let clean_pattern = clean_url_pattern(value);
        if !clean_pattern.is_empty() {
            if state.is_badfilter {
                let prefix = if allow { "url_allow" } else { "url_block" };
                return CategorizedLine::badfiltered(url_key(
                    prefix,
                    &clean_pattern,
                    state.app_scope.as_deref(),
                ));
            }
            let url_rule = ParsedUrlRule {
                pattern: clean_pattern,
                raw_line: original.to_string(),
                is_allow: allow,
                app_scope: state.app_scope.clone(),
                important: state.important,
            };
            return if allow {
                CategorizedLine {
                    url_allow_rules: vec![url_rule],
                    ..CategorizedLine::default()
                }
            } else {
                CategorizedLine {
                    url_block_rules: vec![url_rule],
                    ..CategorizedLine::default()
                }
            };
        }
    }

    let (domain, is_wildcard) = if is_regex {
        (regex_pattern.to_string(), false)
    } else {
        let Some(candidate) = domain_candidate(value) else {
            return CategorizedLine::unsupported();
        };
        match normalize_domain_pattern(candidate) {
            Some((normalized, is_wildcard)) => (normalized, is_wildcard),
            None => return CategorizedLine::invalid(),
        }
    };

    let app_scope = state.app_scope.as_deref();
    let denyallow = state.denyallow.as_deref();
    let dns_type = state.dns_type.as_deref();

    if state.is_badfilter {
        let key = match (state.rewrite_type, state.rewrite_value.as_deref()) {
            (Some(target_type), Some(target_value)) => {
                format!("rewrite:{domain}:{target_type}:{target_value}")
            }
            _ => rule_key(
                if state.rewrite_is_block || !allow {
                    "block"
                } else {
                    "allow"
                },
                &domain,
                state.important,
                app_scope,
                state.app_inverted,
                denyallow,
                is_regex,
                dns_type,
            ),
        };
        return CategorizedLine::badfiltered(key);
    }

    if let (Some(target_type), Some(target_value)) =
        (state.rewrite_type, state.rewrite_value.clone())
    {
        return CategorizedLine {
            rewrite_rules: vec![ParsedRewriteRule {
                pattern: domain,
                target_type: target_type.to_string(),
                target_value,
                raw_line: original.to_string(),
            }],
            ..CategorizedLine::default()
        };
    }

    let rule = ParsedRule {
        pattern: domain,
        raw_line: original.to_string(),
        important: state.important,
        app_scope: state.app_scope,
        app_inverted: state.app_inverted,
        is_wildcard,
        denyallow: state.denyallow,
        is_regex,
        dns_type: state.dns_type,
    };
    if state.rewrite_is_block {
        return CategorizedLine {
            block_rules: vec![rule],
            ..CategorizedLine::default()
        };
    }
    if allow {
        CategorizedLine {
            allow_rules: vec![rule],
            ..CategorizedLine::default()
        }
    } else {
        CategorizedLine {
            block_rules: vec![rule],
            ..CategorizedLine::default()
        }
    }
}

#[cfg(test)]
mod coverage_tests {
    use super::parse_line_without_state;

    fn block(line: &str) -> crate::models::CategorizedLine {
        parse_line_without_state(line, line, false)
    }

    #[test]
    fn content_type_modifier_keeps_host_block() {
        let parsed = block("||ads.example^$script,image");
        assert_eq!(parsed.block_rules.len(), 1);
        assert_eq!(parsed.block_rules[0].pattern, "ads.example");
        assert!(parsed.allow_rules.is_empty());
    }

    #[test]
    fn referrer_modifier_is_still_dropped() {
        let parsed = block("||ads.example^$domain=foo.com");
        assert!(parsed.block_rules.is_empty());
        assert!(parsed.allow_rules.is_empty());
    }

    #[test]
    fn allow_rule_with_content_type_modifier_is_dropped() {
        let line = "@@||cdn.example^$script";
        let parsed = parse_line_without_state(line, line, true);
        assert!(parsed.allow_rules.is_empty());
        assert!(parsed.block_rules.is_empty());
    }

    #[test]
    fn single_pipe_anchor_is_a_host_rule() {
        assert_eq!(block("|ads.example|").block_rules[0].pattern, "ads.example");
        assert_eq!(block("ads.example|").block_rules[0].pattern, "ads.example");
        assert_eq!(block("|ads.example").block_rules[0].pattern, "ads.example");
    }

    #[test]
    fn single_pipe_url_anchor_stays_unsupported() {
        assert!(block("|ads.example/path").block_rules.is_empty());
    }

    #[test]
    fn dns_scope_modifiers_keep_the_rule() {
        for line in [
            "||ads.example^$dns",
            "||ads.example^$cname",
            "||ads.example^$ctag=ads",
            "||ads.example^$dns,important",
        ] {
            let parsed = block(line);
            assert_eq!(parsed.block_rules.len(), 1, "{line}");
            assert_eq!(parsed.block_rules[0].pattern, "ads.example", "{line}");
        }
    }

    #[test]
    fn public_ip_and_cidr_lines_become_ip_rules() {
        let single = block("1.2.3.4");
        assert_eq!(single.ip_rules.len(), 1);
        assert_eq!(single.ip_rules[0].cidr, "1.2.3.4");
        assert!(!single.ip_rules[0].is_allow);

        let cidr = block("||1.2.3.0/24^");
        assert_eq!(cidr.ip_rules.len(), 1);
        assert_eq!(cidr.ip_rules[0].cidr, "1.2.3.0/24");

        let v6 = block("2001:db8::/32");
        assert_eq!(v6.ip_rules.len(), 1);
        assert_eq!(v6.ip_rules[0].cidr, "2001:db8::/32");

        let allow = parse_line_without_state("@@1.2.3.4", "@@1.2.3.4", true);
        assert_eq!(allow.ip_rules.len(), 1);
        assert!(allow.ip_rules[0].is_allow);
    }

    #[test]
    fn private_or_broad_ip_lines_are_ignored() {
        for line in [
            "10.0.0.2",
            "127.0.0.1",
            "0.0.0.0",
            "100.64.0.1",
            "1.0.0.0/7",
        ] {
            let parsed = block(line);
            assert!(parsed.ip_rules.is_empty(), "{line}");
            assert!(parsed.block_rules.is_empty(), "{line}");
        }
    }
}
