//! AdGuard `$removeparam` support for MITM'd requests.

use http::uri::PathAndQuery;
use http::Uri;
use regex::Regex;

#[derive(Debug, Clone)]
pub struct RemoveParamRule {
    pub pattern: String,
    pub param: String,
}

#[derive(Debug, Default)]
pub struct RemoveParamStore {
    rules: Vec<CompiledRule>,
}

#[derive(Debug)]
struct CompiledRule {
    pattern: String,
    matcher: ParamMatcher,
}

#[derive(Debug)]
enum ParamMatcher {
    All,
    Exact(String),
    Glob(String),
    Regex(Regex),
}

#[derive(serde::Deserialize)]
struct RawRule {
    #[serde(default)]
    pattern: String,
    #[serde(default)]
    param: String,
}

impl RemoveParamStore {
    pub fn from_json(payload: &str) -> Result<RemoveParamStore, String> {
        if payload.trim().is_empty() {
            return Ok(RemoveParamStore::default());
        }
        let raw: Vec<RawRule> = serde_json::from_str(payload)
            .map_err(|error| format!("SetRemoveParamRules: invalid JSON: {error}"))?;
        let mut rules = Vec::new();
        for rule in raw {
            let pattern = rule.pattern.trim().to_lowercase();
            if pattern.is_empty() || pattern.starts_with('~') {
                continue;
            }
            let param = rule.param.trim().to_string();
            let matcher = if param.is_empty() {
                ParamMatcher::All
            } else if param.len() >= 2 && param.starts_with('/') && param.ends_with('/') {
                match diting_go_compat::regex::compile_rule_regex(&param[1..param.len() - 1]) {
                    Ok(regex) => ParamMatcher::Regex(regex),
                    Err(_) => continue,
                }
            } else if param.contains('*') {
                ParamMatcher::Glob(param)
            } else {
                ParamMatcher::Exact(param)
            };
            rules.push(CompiledRule { pattern, matcher });
        }
        Ok(RemoveParamStore { rules })
    }

    pub fn is_empty(&self) -> bool {
        self.rules.is_empty()
    }

    /// Returns the rewritten URI when at least one query parameter was removed.
    pub fn rewrite(&self, uri: &Uri, host: &str) -> Option<Uri> {
        let query = uri.query()?;
        if query.is_empty() || self.rules.is_empty() {
            return None;
        }
        let host = host.to_ascii_lowercase();
        let path = uri.path();
        let host_path = format!("{host}{path}");
        let applicable: Vec<&CompiledRule> = self
            .rules
            .iter()
            .filter(|rule| pattern_matches(&rule.pattern, &host, &host_path))
            .collect();
        if applicable.is_empty() {
            return None;
        }
        let mut kept: Vec<&str> = Vec::new();
        let mut removed = false;
        for pair in query.split('&') {
            if pair.is_empty() {
                continue;
            }
            let key = pair.split_once('=').map_or(pair, |(key, _)| key);
            if applicable.iter().any(|rule| rule.matcher.matches(key)) {
                removed = true;
                continue;
            }
            kept.push(pair);
        }
        if !removed {
            return None;
        }
        let mut rebuilt = uri.clone().into_parts();
        let path_and_query = if kept.is_empty() {
            path.to_string()
        } else {
            format!("{path}?{}", kept.join("&"))
        };
        rebuilt.path_and_query = Some(PathAndQuery::from_maybe_shared(path_and_query).ok()?);
        Uri::from_parts(rebuilt).ok()
    }
}

impl ParamMatcher {
    fn matches(&self, key: &str) -> bool {
        match self {
            ParamMatcher::All => true,
            ParamMatcher::Exact(name) => key == name,
            ParamMatcher::Glob(pattern) => glob_matches(pattern, key),
            ParamMatcher::Regex(regex) => regex.is_match(key),
        }
    }
}

fn pattern_matches(pattern: &str, host: &str, host_path: &str) -> bool {
    if pattern == "*" {
        return true;
    }
    if pattern.contains('/') {
        return host_path.starts_with(pattern);
    }
    host == pattern || host.ends_with(&format!(".{pattern}"))
}

fn glob_matches(pattern: &str, value: &str) -> bool {
    let mut rest = value;
    let mut segments = pattern.split('*');
    let Some(first) = segments.next() else {
        return true;
    };
    if !rest.starts_with(first) {
        return false;
    }
    rest = &rest[first.len()..];
    for segment in segments {
        if segment.is_empty() {
            continue;
        }
        let Some(index) = rest.find(segment) else {
            return false;
        };
        rest = &rest[index + segment.len()..];
    }
    true
}

#[cfg(test)]
mod tests {
    use super::*;

    fn store() -> RemoveParamStore {
        RemoveParamStore::from_json(
            r#"[
                {"pattern":"example.com","param":"utm_source"},
                {"pattern":"*","param":"/^fbclid$/"}
            ]"#,
        )
        .expect("valid payload")
    }

    #[test]
    fn removes_exact_and_regex_parameters() {
        let uri: Uri = "https://a.example.com/p?utm_source=x&keep=1&fbclid=y"
            .parse()
            .expect("uri");
        let rewritten = store().rewrite(&uri, "a.example.com").expect("rewritten");
        assert_eq!(rewritten.to_string(), "https://a.example.com/p?keep=1");
    }

    #[test]
    fn leaves_other_hosts_and_clean_urls_alone() {
        let uri: Uri = "https://other.test/p?utm_source=x".parse().expect("uri");
        assert!(store().rewrite(&uri, "other.test").is_none());
        let clean: Uri = "https://a.example.com/p?keep=1".parse().expect("uri");
        assert!(store().rewrite(&clean, "a.example.com").is_none());
    }

    #[test]
    fn path_patterns_are_anchored_at_the_start() {
        let store = RemoveParamStore::from_json(r#"[{"pattern":"example.com/ads","param":"x"}]"#)
            .expect("valid payload");
        let yes: Uri = "https://example.com/ads/p?x=1".parse().expect("uri");
        assert!(store.rewrite(&yes, "example.com").is_some());
        let no: Uri = "https://example.com/other?x=1".parse().expect("uri");
        assert!(store.rewrite(&no, "example.com").is_none());
    }
}
