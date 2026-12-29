use std::collections::{HashMap, HashSet};

use serde::Serialize;

pub(crate) mod payload;
pub mod plan;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Row {
    pub pattern: String,
    pub source: String,
    pub important: bool,
    pub app_scope: Option<String>,
    pub app_inverted: bool,
    pub is_wildcard: bool,
    pub denyallow: Option<String>,
    pub is_regex: bool,
    pub dns_type: Option<String>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct LoadInput {
    pub index_usable: bool,
    pub important_usable: bool,
    pub custom: Vec<Row>,
    pub subscription: Vec<Row>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct SnapshotInput {
    pub filter_enabled: bool,
    pub trie_paths: [Option<String>; 4],
    pub app_allowlist: Vec<(String, Vec<String>)>,
    pub block: LoadInput,
    pub allow: LoadInput,
}

pub fn build(input: &SnapshotInput) -> String {
    String::from_utf8(build_bytes(input)).expect("a snapshot document is valid UTF-8")
}

pub fn build_bytes(input: &SnapshotInput) -> Vec<u8> {
    with_document(input, |document| {
        serde_json::to_vec(document).expect("a snapshot document is always serializable")
    })
}

pub fn write_to_file(input: &SnapshotInput, path: &str) -> Result<(), String> {
    let file = std::fs::File::create(path).map_err(|error| error.to_string())?;
    let mut writer = std::io::BufWriter::new(file);
    with_document(input, |document| {
        serde_json::to_writer(&mut writer, document).map_err(|error| error.to_string())?;
        std::io::Write::flush(&mut writer).map_err(|error| error.to_string())
    })
}

fn with_document<R>(input: &SnapshotInput, run: impl FnOnce(&SnapshotJson<'_>) -> R) -> R {
    let mut block = load(&input.block, true).block_export();
    let mut allow = load(&input.allow, false).allow_export();
    let app_rules = app_rules_json(&mut block, &mut allow, &input.app_allowlist);
    let document = SnapshotJson {
        filter_enabled: input.filter_enabled,
        block_trie_path: input.trie_paths[0].as_deref(),
        important_block_trie_path: input.trie_paths[1].as_deref(),
        allow_trie_path: input.trie_paths[2].as_deref(),
        important_allow_trie_path: input.trie_paths[3].as_deref(),
        global_allow: std::mem::take(&mut allow.global_allow),
        global_block: std::mem::take(&mut block.global_block),
        global_important: std::mem::take(&mut block.global_important),
        app_rules,
        inverted_block: block
            .inverted
            .iter()
            .map(|rule| InvertedBlockJson {
                pattern: rule.pattern,
                source: rule.source,
                important: rule.important,
                excluded_apps: &rule.excluded,
            })
            .collect(),
        inverted_allow: allow
            .inverted
            .iter()
            .map(|rule| InvertedAllowJson {
                pattern: rule.pattern,
                excluded_apps: &rule.excluded,
            })
            .collect(),
        disabled_rules: Vec::new(),
        special_block: special_json(&block.special, true),
        special_allow: special_json(&allow.special, false),
    };
    run(&document)
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
struct OrderedSet<'a> {
    items: Vec<&'a str>,
    seen: HashSet<&'a str>,
}

impl<'a> OrderedSet<'a> {
    fn insert(&mut self, value: &'a str) {
        if self.seen.insert(value) {
            self.items.push(value);
        }
    }

    fn extend(&mut self, values: impl IntoIterator<Item = &'a str>) {
        for value in values {
            self.insert(value);
        }
    }

    fn is_empty(&self) -> bool {
        self.items.is_empty()
    }
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
struct Bucket<'a> {
    exact: OrderedSet<'a>,
    important_exact: OrderedSet<'a>,
    wildcards: Vec<&'a str>,
    important_wildcards: Vec<&'a str>,
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
struct Buckets<'a> {
    order: Vec<String>,
    index: HashMap<String, usize>,
    entries: Vec<Bucket<'a>>,
}

impl<'a> Buckets<'a> {
    fn entry(&mut self, package: &str) -> &mut Bucket<'a> {
        let position = match self.index.get(package) {
            Some(&position) => position,
            None => {
                let position = self.entries.len();
                self.index.insert(package.to_string(), position);
                self.order.push(package.to_string());
                self.entries.push(Bucket::default());
                position
            }
        };
        &mut self.entries[position]
    }

    fn get(&self, package: &str) -> Option<&Bucket<'a>> {
        self.index
            .get(package)
            .map(|&position| &self.entries[position])
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
struct Inverted<'a> {
    pattern: &'a str,
    source: &'a str,
    important: bool,
    excluded: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
struct Special<'a> {
    pattern: &'a str,
    source: &'a str,
    important: bool,
    app_scope: Option<&'a str>,
    app_inverted: bool,
    is_wildcard: bool,
    denyallow: Option<&'a str>,
    is_regex: bool,
    dns_type: Option<&'a str>,
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
struct Part<'a> {
    exact: OrderedSet<'a>,
    important_exact: OrderedSet<'a>,
    wildcards: Vec<&'a str>,
    important_wildcards: Vec<&'a str>,
    app_buckets: Buckets<'a>,
    inverted: Vec<Inverted<'a>>,
    special: Vec<Special<'a>>,
}

fn present(value: &Option<String>) -> bool {
    value.as_deref().is_some_and(|text| !text.is_empty())
}

fn app_scope_packages(scope: &str) -> Vec<String> {
    scope
        .split('|')
        .map(|package| package.trim().to_lowercase())
        .filter(|package| !package.is_empty())
        .collect()
}

fn excluded_apps(packages: &[String]) -> Vec<String> {
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for package in packages {
        if seen.insert(package.as_str()) {
            out.push(package.clone());
        }
    }
    out
}

fn classify<'a>(rows: &'a [Row], plain_gate: Option<(bool, bool)>, is_block: bool) -> Part<'a> {
    let mut part = Part::default();
    for row in rows {
        if row.is_regex || present(&row.denyallow) || present(&row.dns_type) {
            part.special.push(Special {
                pattern: &row.pattern,
                source: &row.source,
                important: row.important,
                app_scope: row.app_scope.as_deref(),
                app_inverted: row.app_inverted,
                is_wildcard: row.is_wildcard || row.pattern.contains('*'),
                denyallow: row.denyallow.as_deref(),
                is_regex: row.is_regex,
                dns_type: row.dns_type.as_deref(),
            });
            continue;
        }
        let wildcard = row.is_wildcard || row.pattern.contains('*');
        let has_scope = present(&row.app_scope);
        if has_scope {
            let packages = app_scope_packages(row.app_scope.as_deref().unwrap_or(""));
            if row.app_inverted {
                part.inverted.push(Inverted {
                    pattern: &row.pattern,
                    source: &row.source,
                    important: row.important,
                    excluded: excluded_apps(&packages),
                });
                continue;
            }
            for package in packages {
                let bucket = part.app_buckets.entry(&package);
                match (wildcard, row.important) {
                    (true, true) => bucket.important_wildcards.push(&row.pattern),
                    (true, false) => bucket.wildcards.push(&row.pattern),
                    (false, true) => bucket.important_exact.insert(&row.pattern),
                    (false, false) => bucket.exact.insert(&row.pattern),
                }
            }
            continue;
        }
        if wildcard {
            if is_block && plain_gate.is_some() {
                part.special.push(Special {
                    pattern: &row.pattern,
                    source: &row.source,
                    important: row.important,
                    app_scope: None,
                    app_inverted: false,
                    is_wildcard: true,
                    denyallow: None,
                    is_regex: false,
                    dns_type: None,
                });
            } else if row.important {
                part.important_wildcards.push(&row.pattern);
            } else {
                part.wildcards.push(&row.pattern);
            }
            continue;
        }
        let gate = plain_gate.unwrap_or((false, false));
        if row.important {
            if !gate.1 {
                part.important_exact.insert(&row.pattern);
            }
        } else if !gate.0 {
            part.exact.insert(&row.pattern);
        }
    }
    part
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
struct Loaded<'a> {
    custom: Part<'a>,
    subscription: Part<'a>,
}

impl<'a> Loaded<'a> {
    fn block_export(self) -> BlockExport<'a> {
        let Loaded {
            custom,
            subscription,
        } = self;
        let mut global_block = OrderedSet::default();
        for part in [&custom, &subscription] {
            global_block.extend(part.exact.items.iter().copied());
            global_block.extend(part.wildcards.iter().copied());
        }
        let mut global_important = OrderedSet::default();
        for part in [&custom, &subscription] {
            global_important.extend(part.important_exact.items.iter().copied());
            global_important.extend(part.important_wildcards.iter().copied());
        }
        let mut app_rules = Vec::new();
        for package in package_order(&custom, &subscription) {
            let mut block = OrderedSet::default();
            let mut important = OrderedSet::default();
            for part in [&custom, &subscription] {
                if let Some(bucket) = part.app_buckets.get(package) {
                    block.extend(bucket.exact.items.iter().copied());
                    block.extend(bucket.wildcards.iter().copied());
                    important.extend(bucket.important_exact.items.iter().copied());
                    important.extend(bucket.important_wildcards.iter().copied());
                }
            }
            if !block.is_empty() || !important.is_empty() {
                app_rules.push(ExportedAppBlock {
                    package: package.to_string(),
                    block: block.items,
                    important: important.items,
                });
            }
        }
        let mut inverted = custom.inverted;
        inverted.extend(subscription.inverted);
        let mut special = custom.special;
        special.extend(subscription.special);
        BlockExport {
            global_block: global_block.items,
            global_important: global_important.items,
            app_rules,
            inverted,
            special,
        }
    }

    fn allow_export(self) -> AllowExport<'a> {
        let Loaded {
            custom,
            subscription,
        } = self;
        let mut global_allow = OrderedSet::default();
        for part in [&custom, &subscription] {
            global_allow.extend(part.exact.items.iter().copied());
            global_allow.extend(part.wildcards.iter().copied());
            global_allow.extend(part.important_exact.items.iter().copied());
            global_allow.extend(part.important_wildcards.iter().copied());
        }
        let mut app_rules = Vec::new();
        for package in package_order(&custom, &subscription) {
            let mut all = OrderedSet::default();
            for part in [&custom, &subscription] {
                if let Some(bucket) = part.app_buckets.get(package) {
                    all.extend(bucket.exact.items.iter().copied());
                    all.extend(bucket.important_exact.items.iter().copied());
                    all.extend(bucket.wildcards.iter().copied());
                    all.extend(bucket.important_wildcards.iter().copied());
                }
            }
            if !all.is_empty() {
                app_rules.push((package.to_string(), all.items));
            }
        }
        let mut inverted = custom.inverted;
        inverted.extend(subscription.inverted);
        let mut special = custom.special;
        special.extend(subscription.special);
        AllowExport {
            global_allow: global_allow.items,
            app_rules,
            inverted,
            special,
        }
    }
}

fn load<'a>(input: &'a LoadInput, is_block: bool) -> Loaded<'a> {
    Loaded {
        custom: classify(&input.custom, None, is_block),
        subscription: classify(
            &input.subscription,
            Some((input.index_usable, input.important_usable)),
            is_block,
        ),
    }
}

fn package_order<'a, 'i>(custom: &'a Part<'i>, subscription: &'a Part<'i>) -> Vec<&'a str> {
    let mut order: Vec<&str> = Vec::new();
    let mut seen: HashSet<&str> = HashSet::new();
    for package in &custom.app_buckets.order {
        if seen.insert(package.as_str()) {
            order.push(package.as_str());
        }
    }
    for package in &subscription.app_buckets.order {
        if seen.insert(package.as_str()) {
            order.push(package.as_str());
        }
    }
    order
}

struct BlockExport<'a> {
    global_block: Vec<&'a str>,
    global_important: Vec<&'a str>,
    app_rules: Vec<ExportedAppBlock<'a>>,
    inverted: Vec<Inverted<'a>>,
    special: Vec<Special<'a>>,
}

struct AllowExport<'a> {
    global_allow: Vec<&'a str>,
    app_rules: Vec<(String, Vec<&'a str>)>,
    inverted: Vec<Inverted<'a>>,
    special: Vec<Special<'a>>,
}

struct ExportedAppBlock<'a> {
    package: String,
    block: Vec<&'a str>,
    important: Vec<&'a str>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SnapshotJson<'a> {
    filter_enabled: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    block_trie_path: Option<&'a str>,
    #[serde(skip_serializing_if = "Option::is_none")]
    important_block_trie_path: Option<&'a str>,
    #[serde(skip_serializing_if = "Option::is_none")]
    allow_trie_path: Option<&'a str>,
    #[serde(skip_serializing_if = "Option::is_none")]
    important_allow_trie_path: Option<&'a str>,
    global_allow: Vec<&'a str>,
    global_block: Vec<&'a str>,
    global_important: Vec<&'a str>,
    app_rules: std::collections::BTreeMap<String, AppRulesJson<'a>>,
    inverted_block: Vec<InvertedBlockJson<'a>>,
    inverted_allow: Vec<InvertedAllowJson<'a>>,
    disabled_rules: Vec<String>,
    special_block: Vec<SpecialJson<'a>>,
    special_allow: Vec<SpecialJson<'a>>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct AppRulesJson<'a> {
    allow: Vec<&'a str>,
    block: Vec<&'a str>,
    important: Vec<&'a str>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct InvertedBlockJson<'a> {
    pattern: &'a str,
    source: &'a str,
    important: bool,
    excluded_apps: &'a [String],
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct InvertedAllowJson<'a> {
    pattern: &'a str,
    excluded_apps: &'a [String],
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SpecialJson<'a> {
    pattern: &'a str,
    #[serde(skip_serializing_if = "Option::is_none")]
    source: Option<&'a str>,
    important: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    app_scope: Option<&'a str>,
    app_inverted: bool,
    is_wildcard: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    denyallow: Option<&'a str>,
    is_regex: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    dns_type: Option<&'a str>,
}

fn special_json<'a>(special: &[Special<'a>], with_source: bool) -> Vec<SpecialJson<'a>> {
    special
        .iter()
        .map(|rule| SpecialJson {
            pattern: rule.pattern,
            source: if with_source { Some(rule.source) } else { None },
            important: rule.important,
            app_scope: rule.app_scope,
            app_inverted: rule.app_inverted,
            is_wildcard: rule.is_wildcard,
            denyallow: rule.denyallow,
            is_regex: rule.is_regex,
            dns_type: rule.dns_type,
        })
        .collect()
}

fn app_rules_json<'a>(
    block: &mut BlockExport<'a>,
    allow: &mut AllowExport<'a>,
    app_allowlist: &'a [(String, Vec<String>)],
) -> std::collections::BTreeMap<String, AppRulesJson<'a>> {
    let mut order: Vec<String> = Vec::new();
    let mut seen: HashSet<String> = HashSet::new();
    for package in allow
        .app_rules
        .iter()
        .map(|(package, _)| package)
        .chain(block.app_rules.iter().map(|rules| &rules.package))
        .chain(app_allowlist.iter().map(|(package, _)| package))
    {
        if seen.insert(package.clone()) {
            order.push(package.clone());
        }
    }
    let mut app_rules = std::collections::BTreeMap::new();
    for package in order {
        let mut allows = OrderedSet::default();
        if let Some((_, rules)) = allow.app_rules.iter().find(|(name, _)| name == &package) {
            allows.extend(rules.iter().copied());
        }
        if let Some((_, domains)) = app_allowlist.iter().find(|(name, _)| name == &package) {
            allows.extend(domains.iter().map(|domain| domain.as_str()));
        }
        let block_rules = block
            .app_rules
            .iter_mut()
            .find(|rules| rules.package == package);
        let (block_rules, important) = match block_rules {
            Some(rules) => (
                std::mem::take(&mut rules.block),
                std::mem::take(&mut rules.important),
            ),
            None => (Vec::new(), Vec::new()),
        };
        app_rules.insert(
            package.to_string(),
            AppRulesJson {
                allow: allows.items,
                block: block_rules,
                important,
            },
        );
    }
    app_rules
}

#[cfg(test)]
mod tests;
