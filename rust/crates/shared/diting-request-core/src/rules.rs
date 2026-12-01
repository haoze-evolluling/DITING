use diting_go_compat::text::{go_lower, go_trim_space};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MatchScope {
    /// Pattern already contains a scheme, matched against `scheme://host/path`.
    Url,
    /// Pattern is `host/path`, matched against `host/path`.
    HostPath,
    /// Pattern is a path only, matched against the request path.
    Path,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Rule {
    pub allow: bool,
    pub pattern: String,
    pub scope: MatchScope,
}

impl Rule {
    pub fn match_len(&self) -> usize {
        self.pattern.len()
    }

    pub fn matches(&self, url: &str, host_path: &str, path: &str) -> bool {
        let haystack = match self.scope {
            MatchScope::Url => url,
            MatchScope::HostPath => host_path,
            MatchScope::Path => path,
        };
        pattern_matches(&self.pattern, haystack)
    }
}

pub fn normalize(kind: &str, pattern: &str) -> Option<Rule> {
    let allow = match kind {
        "block" => false,
        "allow" => true,
        _ => return None,
    };
    let lowered = go_lower(go_trim_space(pattern)).into_owned();
    if lowered.contains("://")
        && !lowered.starts_with("http://")
        && !lowered.starts_with("https://")
    {
        return None;
    }
    let (scope, pattern) = if lowered.starts_with("http://") || lowered.starts_with("https://") {
        (MatchScope::Url, lowered)
    } else if lowered.starts_with('/') {
        (MatchScope::Path, lowered)
    } else {
        // `||domain/path^` is stored without the leading `||` and without the
        // scheme; match it against `host/path` so both http and https work.
        let stripped = lowered.strip_prefix('*').unwrap_or(&lowered);
        (MatchScope::HostPath, stripped.to_string())
    };
    if pattern.is_empty() {
        return None;
    }
    Some(Rule {
        allow,
        pattern,
        scope,
    })
}

pub fn normalize_all(rules: &[(String, String)]) -> Vec<Rule> {
    rules
        .iter()
        .filter_map(|(kind, pattern)| normalize(kind, pattern))
        .collect()
}

/// Prefix match with the AdGuard-style `*` wildcard. A pattern without `*`
/// is a plain prefix (the URL rules the importer extracts are already
/// anchored at their start). With `*`, each literal segment must appear in
/// order after the anchored first segment.
fn pattern_matches(pattern: &str, haystack: &str) -> bool {
    if !pattern.contains('*') {
        return haystack.starts_with(pattern);
    }
    let mut rest = haystack;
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

    #[test]
    fn normalizes_scheme_host_path_and_path_patterns() {
        let scheme = normalize("block", "https://ads.test/p").expect("scheme");
        assert_eq!(scheme.scope, MatchScope::Url);
        let host_path = normalize("block", "ads.test/p").expect("host path");
        assert_eq!(host_path.scope, MatchScope::HostPath);
        let path = normalize("allow", "/telemetry").expect("path");
        assert_eq!(path.scope, MatchScope::Path);
        assert!(path.allow);
    }

    #[test]
    fn rejects_unknown_kinds_and_empty_patterns() {
        assert!(normalize("deny", "ads.test").is_none());
        assert!(normalize("block", "  ").is_none());
    }

    #[test]
    fn wildcard_segments_must_appear_in_order() {
        assert!(pattern_matches("ads.test/a*b.js", "ads.test/a/x/b.js?q=1"));
        assert!(!pattern_matches("ads.test/a*b.js", "ads.test/b.js/a"));
        assert!(pattern_matches("ads.test/*", "ads.test/anything"));
        assert!(pattern_matches("ads.test/", "ads.test/anything"));
    }
}
