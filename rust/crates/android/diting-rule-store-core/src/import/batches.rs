use crate::identity::domain_identity_sql;

use super::{
    CosmeticRule, DomainRule, IpRule, PlanBatch, PlanStep, RemoveParamRule, RewriteRule,
    ScriptletRule, SqlArg, UrlRule,
};

/// 单条 SQL 的多行 VALUES 行数。SQLite 默认最多 999 个绑定参数，
/// 域规则每行 10 个参数，50 行仍留有充足余量。
pub(super) const BULK_ROWS: usize = 50;

pub(super) const DOMAIN_TEMP: &str = "diting_import_domain";
pub(super) const REWRITE_TEMP: &str = "diting_import_rewrite";
pub(super) const URL_TEMP: &str = "diting_import_url";
pub(super) const COSMETIC_TEMP: &str = "diting_import_cosmetic";
pub(super) const SCRIPTLET_TEMP: &str = "diting_import_scriptlet";
pub(super) const REMOVE_PARAM_TEMP: &str = "diting_import_remove_param";
pub(super) const IP_TEMP: &str = "diting_import_ip";

pub(super) fn optional<'a>(value: Option<&'a str>) -> SqlArg<'a> {
    value.map(SqlArg::Text).unwrap_or(SqlArg::Null)
}

pub(super) fn bulk_insert_steps<'a>(
    table: &str,
    columns: &[&str],
    rows: Vec<Vec<SqlArg<'a>>>,
) -> Vec<PlanStep<'a>> {
    let mut steps = Vec::new();
    let width = columns.len();
    for chunk in rows.chunks(BULK_ROWS) {
        let mut placeholders = Vec::with_capacity(chunk.len());
        for _ in 0..chunk.len() {
            placeholders.push(format!("({})", vec!["?"; width].join(", ")));
        }
        let insert_args = chunk.iter().flatten().copied().collect();
        steps.push(super::step(
            format!(
                "INSERT INTO {table} ({}) VALUES {}",
                columns.join(", "),
                placeholders.join(", ")
            ),
            insert_args,
        ));
    }
    steps
}

fn create_temp_step(table: &str, columns: &str) -> PlanStep<'static> {
    super::step(
        format!("CREATE TEMP TABLE IF NOT EXISTS {table} ({columns})"),
        Vec::new(),
    )
}

fn clear_temp_step(table: &str) -> PlanStep<'static> {
    super::step(format!("DELETE FROM {table}"), Vec::new())
}

fn domain_temp_columns() -> [&'static str; 10] {
    [
        "pattern",
        "rawLine",
        "important",
        "appScope",
        "appInverted",
        "isWildcard",
        "denyallow",
        "isRegex",
        "dnsType",
        "groupName",
    ]
}

fn domain_temp_sql() -> &'static str {
    "pattern TEXT, rawLine TEXT, important INTEGER, appScope TEXT, appInverted INTEGER, \
     isWildcard INTEGER, denyallow TEXT, isRegex INTEGER, dnsType TEXT, groupName TEXT"
}

/// 把一批域名规则先灌入临时表，再用两条集合语句完成去重与来源关联。
/// 相比逐条 INSERT，SQL 语句数从 3N 降到 N/50+4。
pub(super) fn domain_batch_steps<'a>(
    table: &str,
    source_table: &str,
    rules: &[DomainRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.pattern),
                SqlArg::Text(rule.raw_line),
                SqlArg::Int(i64::from(rule.important)),
                optional(rule.app_scope),
                SqlArg::Int(i64::from(rule.app_inverted)),
                SqlArg::Int(i64::from(rule.is_wildcard)),
                optional(rule.denyallow),
                SqlArg::Int(i64::from(rule.is_regex)),
                optional(rule.dns_type),
                optional(rule.group),
            ]
        })
        .collect();

    let identity_sql = domain_identity_sql("r", "t");
    let insert = super::step(
        format!(
            "INSERT INTO {table} (pattern, rawLine, addedAt, enabled, groupName, important, \
             appScope, appInverted, isWildcard, denyallow, isRegex, dnsType) \
             SELECT t.pattern, t.rawLine, ?, 1, t.groupName, t.important, t.appScope, \
             t.appInverted, t.isWildcard, t.denyallow, t.isRegex, t.dnsType \
             FROM {DOMAIN_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM {table} r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO {source_table} (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {DOMAIN_TEMP} t JOIN {table} r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );

    let mut steps = vec![
        create_temp_step(DOMAIN_TEMP, domain_temp_sql()),
        clear_temp_step(DOMAIN_TEMP),
    ];
    steps.extend(bulk_insert_steps(DOMAIN_TEMP, &domain_temp_columns(), rows));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(DOMAIN_TEMP));
    steps
}

pub(super) fn rewrite_batch_steps<'a>(
    rules: &[RewriteRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.pattern),
                SqlArg::Text(rule.target_type),
                SqlArg::Text(rule.target_value),
                SqlArg::Text(rule.raw_line),
            ]
        })
        .collect();
    let identity_sql = "r.pattern = t.pattern AND r.targetType = t.targetType \
         AND r.targetValue = t.targetValue";
    let insert = super::step(
        format!(
            "INSERT INTO rewrite_rule (pattern, targetType, targetValue, rawLine, addedAt, \
             enabled) SELECT t.pattern, t.targetType, t.targetValue, t.rawLine, ?, 1 \
             FROM {REWRITE_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM rewrite_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO rewrite_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {REWRITE_TEMP} t JOIN rewrite_rule r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(
            REWRITE_TEMP,
            "pattern TEXT, targetType TEXT, targetValue TEXT, rawLine TEXT",
        ),
        clear_temp_step(REWRITE_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        REWRITE_TEMP,
        &["pattern", "targetType", "targetValue", "rawLine"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(REWRITE_TEMP));
    steps
}

pub(super) fn keep_url_rule(rule: &UrlRule<'_>) -> bool {
    match rule.app_scope {
        Some(scope) => scope.trim().is_empty(),
        None => true,
    }
}

pub(super) fn url_batch_steps<'a>(
    rules: &[UrlRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            let kind = if rule.is_allow { "allow" } else { "block" };
            vec![
                SqlArg::Text(rule.pattern),
                SqlArg::Text(kind),
                SqlArg::Text(rule.raw_line),
            ]
        })
        .collect();
    let identity_sql = "r.pattern = t.pattern AND r.kind = t.kind";
    let insert = super::step(
        format!(
            "INSERT INTO go_url_rule (pattern, kind, rawLine, addedAt, enabled) \
             SELECT t.pattern, t.kind, t.rawLine, ?, 1 FROM {URL_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM go_url_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO go_url_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {URL_TEMP} t JOIN go_url_rule r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(URL_TEMP, "pattern TEXT, kind TEXT, rawLine TEXT"),
        clear_temp_step(URL_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        URL_TEMP,
        &["pattern", "kind", "rawLine"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(URL_TEMP));
    steps
}

pub(super) fn cosmetic_batch_steps<'a>(
    rules: &[CosmeticRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.domain),
                SqlArg::Text(rule.selector),
                SqlArg::Text(rule.raw_line),
                SqlArg::Int(i64::from(rule.is_exception)),
            ]
        })
        .collect();
    let identity_sql =
        "r.domain = t.domain AND r.selector = t.selector AND r.isException = t.isException";
    let insert = super::step(
        format!(
            "INSERT INTO cosmetic_rule (domain, selector, rawLine, addedAt, enabled, isException) \
             SELECT t.domain, t.selector, t.rawLine, ?, 1, t.isException FROM {COSMETIC_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM cosmetic_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO cosmetic_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {COSMETIC_TEMP} t JOIN cosmetic_rule r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(
            COSMETIC_TEMP,
            "domain TEXT, selector TEXT, rawLine TEXT, isException INTEGER",
        ),
        clear_temp_step(COSMETIC_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        COSMETIC_TEMP,
        &["domain", "selector", "rawLine", "isException"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(COSMETIC_TEMP));
    steps
}

pub(super) fn scriptlet_batch_steps<'a>(
    rules: &[ScriptletRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.domain),
                SqlArg::Text(rule.name),
                SqlArg::Text(rule.args_json),
                SqlArg::Text(rule.raw_line),
                SqlArg::Int(i64::from(rule.is_exception)),
            ]
        })
        .collect();
    let identity_sql = "r.domain = t.domain AND r.name = t.name AND r.argsJson = t.argsJson \
         AND r.isException = t.isException";
    let insert = super::step(
        format!(
            "INSERT INTO scriptlet_rule (domain, name, argsJson, rawLine, addedAt, enabled, \
             isException) SELECT t.domain, t.name, t.argsJson, t.rawLine, ?, 1, t.isException \
             FROM {SCRIPTLET_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM scriptlet_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO scriptlet_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {SCRIPTLET_TEMP} t JOIN scriptlet_rule r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(
            SCRIPTLET_TEMP,
            "domain TEXT, name TEXT, argsJson TEXT, rawLine TEXT, isException INTEGER",
        ),
        clear_temp_step(SCRIPTLET_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        SCRIPTLET_TEMP,
        &["domain", "name", "argsJson", "rawLine", "isException"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(SCRIPTLET_TEMP));
    steps
}

pub(super) fn remove_param_batch_steps<'a>(
    rules: &[RemoveParamRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.pattern),
                SqlArg::Text(rule.param),
                SqlArg::Text(rule.raw_line),
            ]
        })
        .collect();
    let identity_sql = "r.pattern = t.pattern AND r.param = t.param";
    let insert = super::step(
        format!(
            "INSERT INTO remove_param_rule (pattern, param, rawLine, addedAt, enabled) \
             SELECT t.pattern, t.param, t.rawLine, ?, 1 FROM {REMOVE_PARAM_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM remove_param_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO remove_param_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {REMOVE_PARAM_TEMP} t JOIN remove_param_rule r \
             ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(REMOVE_PARAM_TEMP, "pattern TEXT, param TEXT, rawLine TEXT"),
        clear_temp_step(REMOVE_PARAM_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        REMOVE_PARAM_TEMP,
        &["pattern", "param", "rawLine"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(REMOVE_PARAM_TEMP));
    steps
}

pub(super) fn ip_batch_steps<'a>(
    rules: &[IpRule<'a>],
    source: &'a str,
    enabled: bool,
    now: i64,
) -> Vec<PlanStep<'a>> {
    let rows: Vec<Vec<SqlArg<'a>>> = rules
        .iter()
        .map(|rule| {
            vec![
                SqlArg::Text(rule.cidr),
                SqlArg::Text(rule.raw_line),
                SqlArg::Int(i64::from(rule.is_allow)),
            ]
        })
        .collect();
    let identity_sql = "r.cidr = t.cidr AND r.isAllow = t.isAllow";
    let insert = super::step(
        format!(
            "INSERT INTO ip_rule (cidr, rawLine, addedAt, enabled, isAllow) \
             SELECT t.cidr, t.rawLine, ?, 1, t.isAllow FROM {IP_TEMP} t \
             WHERE NOT EXISTS (SELECT 1 FROM ip_rule r WHERE {identity_sql})"
        ),
        vec![SqlArg::Int(now)],
    );
    let link = super::counted_step(
        format!(
            "INSERT OR IGNORE INTO ip_rule_source (ruleId, source, enabled) \
             SELECT r.id, ?, ? FROM {IP_TEMP} t JOIN ip_rule r ON {identity_sql}"
        ),
        vec![SqlArg::Text(source), SqlArg::Int(i64::from(enabled))],
    );
    let mut steps = vec![
        create_temp_step(IP_TEMP, "cidr TEXT, rawLine TEXT, isAllow INTEGER"),
        clear_temp_step(IP_TEMP),
    ];
    steps.extend(bulk_insert_steps(
        IP_TEMP,
        &["cidr", "rawLine", "isAllow"],
        rows,
    ));
    steps.push(insert);
    steps.push(link);
    steps.push(clear_temp_step(IP_TEMP));
    steps
}

pub(super) fn push_batches<'a, T>(
    batches: &mut Vec<PlanBatch<'a>>,
    family: &'static str,
    rules: &[T],
    chunk_size: usize,
    build: impl Fn(&[T]) -> Vec<PlanStep<'a>>,
) {
    if rules.is_empty() {
        return;
    }
    let chunk_size = chunk_size.max(1);
    for chunk in rules.chunks(chunk_size) {
        batches.push(PlanBatch {
            family,
            steps: build(chunk),
        });
    }
}
