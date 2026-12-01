use serde_json::{json, Map, Value};

use crate::probe::{flag, integer, list, text_ref};

mod batches;
use batches::*;

pub const SOURCE_TABLES: [(&str, &str); 8] = [
    ("block_rule", "block_rule_source"),
    ("allow_rule", "allow_rule_source"),
    ("rewrite_rule", "rewrite_rule_source"),
    ("go_url_rule", "go_url_rule_source"),
    ("cosmetic_rule", "cosmetic_rule_source"),
    ("scriptlet_rule", "scriptlet_rule_source"),
    ("remove_param_rule", "remove_param_rule_source"),
    ("ip_rule", "ip_rule_source"),
];

pub const USER_SOURCES: [&str; 3] = ["useradd", "local_import", "local_hosts"];

pub const ORPHAN_PAGE_SIZE: i64 = 2000;

/// 一个绑定参数。文本一律借用调用方的字符串：原生入库直接绑定到
/// rusqlite，Dart 路径在序列化时才复制，避免中间 `Value` 树。
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SqlArg<'a> {
    Null,
    Int(i64),
    Text(&'a str),
}

impl SqlArg<'_> {
    pub fn to_json(&self) -> Value {
        match self {
            SqlArg::Null => Value::Null,
            SqlArg::Int(value) => json!(value),
            SqlArg::Text(value) => Value::String((*value).to_string()),
        }
    }
}

#[derive(Debug)]
pub struct PlanStep<'a> {
    pub sql: String,
    pub args: Vec<SqlArg<'a>>,
    pub changes: bool,
}

#[derive(Debug)]
pub struct PlanBatch<'a> {
    pub family: &'static str,
    pub steps: Vec<PlanStep<'a>>,
}

#[derive(Debug)]
pub struct OrphanSpec {
    pub table: &'static str,
    pub select_sql: String,
    pub select_limit: i64,
    pub delete_prefix: String,
}

/// 来源维度的计划：删除/切换某来源时执行的语句与随后要清理的孤儿页。
#[derive(Debug)]
pub struct SourcePlan<'a> {
    pub steps: Vec<PlanStep<'a>>,
    pub orphans: Vec<OrphanSpec>,
}

#[derive(Debug, Default, Clone, Copy)]
pub struct ImportCounts {
    pub type_skipped: i64,
    pub cosmetic: i64,
    pub duplicate: i64,
    pub invalid: i64,
    pub unsupported: i64,
    pub badfiltered: i64,
}

#[derive(Debug)]
pub struct ImportPlan<'a> {
    pub batches: Vec<PlanBatch<'a>>,
    pub counts: ImportCounts,
}

/// 域规则视图。`raw_line` 已按「缺省回落到 pattern」解析，
/// `denyallow` 已去掉空串，构造方无需再关心旧 JSON 的缺省语义。
pub struct DomainRule<'a> {
    pub pattern: &'a str,
    pub raw_line: &'a str,
    pub important: bool,
    pub app_scope: Option<&'a str>,
    pub app_inverted: bool,
    pub is_wildcard: bool,
    pub denyallow: Option<&'a str>,
    pub is_regex: bool,
    pub dns_type: Option<&'a str>,
    pub group: Option<&'a str>,
}

pub struct RewriteRule<'a> {
    pub pattern: &'a str,
    pub target_type: &'a str,
    pub target_value: &'a str,
    pub raw_line: &'a str,
}

pub struct UrlRule<'a> {
    pub pattern: &'a str,
    pub raw_line: &'a str,
    pub is_allow: bool,
    pub app_scope: Option<&'a str>,
}

pub struct CosmeticRule<'a> {
    pub domain: &'a str,
    pub selector: &'a str,
    pub raw_line: &'a str,
    pub is_exception: bool,
}

pub struct ScriptletRule<'a> {
    pub domain: &'a str,
    pub name: &'a str,
    pub args_json: &'a str,
    pub raw_line: &'a str,
    pub is_exception: bool,
}

pub struct RemoveParamRule<'a> {
    pub pattern: &'a str,
    pub param: &'a str,
    pub raw_line: &'a str,
}

pub struct IpRule<'a> {
    pub cidr: &'a str,
    pub raw_line: &'a str,
    pub is_allow: bool,
}

pub struct ImportRules<'a> {
    pub block: Vec<DomainRule<'a>>,
    pub allow: Vec<DomainRule<'a>>,
    pub rewrite: Vec<RewriteRule<'a>>,
    pub url_block: Vec<UrlRule<'a>>,
    pub url_allow: Vec<UrlRule<'a>>,
    pub cosmetic: Vec<CosmeticRule<'a>>,
    pub scriptlet: Vec<ScriptletRule<'a>>,
    pub remove_param: Vec<RemoveParamRule<'a>>,
    pub ip: Vec<IpRule<'a>>,
}

fn step<'a>(sql: String, args: Vec<SqlArg<'a>>) -> PlanStep<'a> {
    PlanStep {
        sql,
        args,
        changes: false,
    }
}

fn counted_step<'a>(sql: String, args: Vec<SqlArg<'a>>) -> PlanStep<'a> {
    PlanStep {
        sql,
        args,
        changes: true,
    }
}

/// 生成导入计划。`counts` 只带入解析阶段已经算好的计数，
/// `type_skipped` 与 `cosmetic` 由收录类型决定。
pub fn build_import_plan<'a>(
    mut rules: ImportRules<'a>,
    mut counts: ImportCounts,
    source: &'a str,
    kind: &str,
    enabled: bool,
    chunk_size: usize,
    now: i64,
) -> ImportPlan<'a> {
    let domain_only = kind != "hosts";
    let mut batches = Vec::new();

    let url_block = std::mem::take(&mut rules.url_block);
    let url_allow = std::mem::take(&mut rules.url_allow);
    let cosmetic = std::mem::take(&mut rules.cosmetic);
    let scriptlet = std::mem::take(&mut rules.scriptlet);
    let remove_param = std::mem::take(&mut rules.remove_param);
    let ip = std::mem::take(&mut rules.ip);

    push_batches(&mut batches, "block", &rules.block, chunk_size, |rules| {
        domain_batch_steps(
            "block_rule",
            "block_rule_source",
            rules,
            source,
            enabled,
            now,
        )
    });
    if domain_only {
        push_batches(&mut batches, "allow", &rules.allow, chunk_size, |rules| {
            domain_batch_steps(
                "allow_rule",
                "allow_rule_source",
                rules,
                source,
                enabled,
                now,
            )
        });
    }
    push_batches(
        &mut batches,
        "rewrite",
        &rules.rewrite,
        chunk_size,
        |rules| rewrite_batch_steps(rules, source, enabled, now),
    );

    if domain_only {
        let url_block: Vec<UrlRule<'a>> = url_block.into_iter().filter(keep_url_rule).collect();
        let url_allow: Vec<UrlRule<'a>> = url_allow.into_iter().filter(keep_url_rule).collect();
        push_batches(&mut batches, "urlBlock", &url_block, chunk_size, |rules| {
            url_batch_steps(rules, source, enabled, now)
        });
        push_batches(&mut batches, "urlAllow", &url_allow, chunk_size, |rules| {
            url_batch_steps(rules, source, enabled, now)
        });
        push_batches(&mut batches, "cosmetic", &cosmetic, chunk_size, |rules| {
            cosmetic_batch_steps(rules, source, enabled, now)
        });
        push_batches(&mut batches, "scriptlet", &scriptlet, chunk_size, |rules| {
            scriptlet_batch_steps(rules, source, enabled, now)
        });
        push_batches(
            &mut batches,
            "removeParam",
            &remove_param,
            chunk_size,
            |rules| remove_param_batch_steps(rules, source, enabled, now),
        );
        push_batches(&mut batches, "ip", &ip, chunk_size, |rules| {
            ip_batch_steps(rules, source, enabled, now)
        });
        counts.type_skipped = 0;
        counts.cosmetic = cosmetic.len() as i64;
    } else {
        counts.type_skipped = (rules.allow.len()
            + url_block.len()
            + url_allow.len()
            + cosmetic.len()
            + scriptlet.len()
            + remove_param.len()
            + ip.len()) as i64;
        counts.cosmetic = 0;
    }

    ImportPlan { batches, counts }
}

fn domain_view(rule: &Value) -> DomainRule<'_> {
    let pattern = text_ref(rule, "pattern").unwrap_or_default();
    DomainRule {
        pattern,
        raw_line: text_ref(rule, "rawLine").unwrap_or(pattern),
        important: flag(rule, "important").unwrap_or(false),
        app_scope: text_ref(rule, "appScope"),
        app_inverted: flag(rule, "appInverted").unwrap_or(false),
        is_wildcard: flag(rule, "isWildcard").unwrap_or(false),
        denyallow: text_ref(rule, "denyallow").filter(|value| !value.is_empty()),
        is_regex: flag(rule, "isRegex").unwrap_or(false),
        dns_type: text_ref(rule, "dnsType"),
        group: text_ref(rule, "group"),
    }
}

fn rewrite_view(rule: &Value) -> RewriteRule<'_> {
    let pattern = text_ref(rule, "pattern").unwrap_or_default();
    RewriteRule {
        pattern,
        target_type: text_ref(rule, "targetType").unwrap_or_default(),
        target_value: text_ref(rule, "targetValue").unwrap_or_default(),
        raw_line: text_ref(rule, "rawLine").unwrap_or(pattern),
    }
}

fn url_view(rule: &Value) -> UrlRule<'_> {
    let pattern = text_ref(rule, "pattern").unwrap_or_default();
    UrlRule {
        pattern,
        raw_line: text_ref(rule, "rawLine").unwrap_or(pattern),
        is_allow: flag(rule, "isAllow").unwrap_or(false),
        app_scope: text_ref(rule, "appScope"),
    }
}

fn cosmetic_view(rule: &Value) -> CosmeticRule<'_> {
    let domain = text_ref(rule, "domain").unwrap_or_default();
    CosmeticRule {
        domain,
        selector: text_ref(rule, "selector").unwrap_or_default(),
        raw_line: text_ref(rule, "rawLine").unwrap_or(domain),
        is_exception: flag(rule, "isException").unwrap_or(false),
    }
}

fn scriptlet_view(rule: &Value) -> ScriptletRule<'_> {
    let domain = text_ref(rule, "domain").unwrap_or_default();
    ScriptletRule {
        domain,
        name: text_ref(rule, "name").unwrap_or_default(),
        args_json: text_ref(rule, "argsJson").unwrap_or("[]"),
        raw_line: text_ref(rule, "rawLine").unwrap_or(domain),
        is_exception: flag(rule, "isException").unwrap_or(false),
    }
}

fn remove_param_view(rule: &Value) -> RemoveParamRule<'_> {
    let pattern = text_ref(rule, "pattern").unwrap_or_default();
    RemoveParamRule {
        pattern,
        param: text_ref(rule, "param").unwrap_or_default(),
        raw_line: text_ref(rule, "rawLine").unwrap_or(pattern),
    }
}

fn ip_view(rule: &Value) -> IpRule<'_> {
    let cidr = text_ref(rule, "cidr").unwrap_or_default();
    IpRule {
        cidr,
        raw_line: text_ref(rule, "rawLine").unwrap_or(cidr),
        is_allow: flag(rule, "isAllow").unwrap_or(false),
    }
}

/// JSON 边界版本：把 Dart 传来的规则对象转成借用视图后交给强类型计划。
pub fn import_plan<'a>(
    parsed: &'a Value,
    source: &'a str,
    kind: &str,
    enabled: bool,
    chunk_size: usize,
    now: i64,
) -> ImportPlan<'a> {
    let rules = ImportRules {
        block: list(parsed, "blockRules").iter().map(domain_view).collect(),
        allow: list(parsed, "allowRules").iter().map(domain_view).collect(),
        rewrite: list(parsed, "rewriteRules")
            .iter()
            .map(rewrite_view)
            .collect(),
        url_block: list(parsed, "urlBlockRules").iter().map(url_view).collect(),
        url_allow: list(parsed, "urlAllowRules").iter().map(url_view).collect(),
        cosmetic: list(parsed, "cosmeticRules")
            .iter()
            .map(cosmetic_view)
            .collect(),
        scriptlet: list(parsed, "scriptletRules")
            .iter()
            .map(scriptlet_view)
            .collect(),
        remove_param: list(parsed, "removeParamRules")
            .iter()
            .map(remove_param_view)
            .collect(),
        ip: list(parsed, "ipRules").iter().map(ip_view).collect(),
    };
    let counts = ImportCounts {
        duplicate: integer(parsed, "duplicateCount").unwrap_or_default(),
        invalid: integer(parsed, "invalidCount").unwrap_or_default(),
        unsupported: integer(parsed, "unsupportedCount").unwrap_or_default(),
        badfiltered: integer(parsed, "badfilteredCount").unwrap_or_default(),
        ..ImportCounts::default()
    };
    build_import_plan(rules, counts, source, kind, enabled, chunk_size, now)
}

fn orphan_specs() -> Vec<OrphanSpec> {
    let mut orphans = Vec::new();
    for (table, source_table) in SOURCE_TABLES {
        orphans.push(OrphanSpec {
            table,
            select_sql: format!(
                "SELECT id FROM {table} WHERE NOT EXISTS \
                 (SELECT 1 FROM {source_table} s WHERE s.ruleId = {table}.id) \
                 ORDER BY id LIMIT ?"
            ),
            select_limit: ORPHAN_PAGE_SIZE,
            delete_prefix: format!("DELETE FROM {table} WHERE id IN ("),
        });
    }
    orphans
}

pub fn remove_source_plan<'a>(source: &'a str) -> SourcePlan<'a> {
    let steps = SOURCE_TABLES
        .iter()
        .map(|(_, source_table)| {
            step(
                format!("DELETE FROM {source_table} WHERE source = ?"),
                vec![SqlArg::Text(source)],
            )
        })
        .collect();
    SourcePlan {
        steps,
        orphans: orphan_specs(),
    }
}

/// 暂存导入完成后的原子切换：先用暂存来源覆盖正式来源，
/// 再删除暂存行；同一事务内完成，失败时旧规则原样保留。
pub fn commit_source_plan<'a>(staging: &'a str, source: &'a str, enabled: bool) -> SourcePlan<'a> {
    let mut steps = Vec::new();
    for (_, source_table) in SOURCE_TABLES {
        steps.push(step(
            format!("DELETE FROM {source_table} WHERE source = ?"),
            vec![SqlArg::Text(source)],
        ));
        // 启用状态以提交时的订阅状态为准，避免导入期间用户切换开关后
        // 被暂存行里的旧状态覆盖。
        steps.push(step(
            format!(
                "INSERT OR IGNORE INTO {source_table} (ruleId, source, enabled) \
                 SELECT ruleId, ?, ? FROM {source_table} WHERE source = ?"
            ),
            vec![
                SqlArg::Text(source),
                SqlArg::Int(i64::from(enabled)),
                SqlArg::Text(staging),
            ],
        ));
        steps.push(step(
            format!("DELETE FROM {source_table} WHERE source = ?"),
            vec![SqlArg::Text(staging)],
        ));
    }
    SourcePlan {
        steps,
        orphans: orphan_specs(),
    }
}

pub fn set_source_enabled_plan<'a>(source: &'a str, enabled: bool) -> SourcePlan<'a> {
    let steps = SOURCE_TABLES
        .iter()
        .map(|(_, source_table)| {
            step(
                format!("UPDATE {source_table} SET enabled = ? WHERE source = ?"),
                vec![SqlArg::Int(i64::from(enabled)), SqlArg::Text(source)],
            )
        })
        .collect();
    SourcePlan {
        steps,
        orphans: Vec::new(),
    }
}

pub fn page_query(kind: &str, before_id: Option<i64>, limit: Option<i64>) -> Value {
    let (table, source_table) = crate::identity::tables(kind);
    let mut sql = format!(
        "SELECT r.*, s.source AS sourceName, s.enabled AS sourceEnabled FROM \
         (SELECT * FROM {table}"
    );
    let mut args = Vec::new();
    if let Some(before) = before_id {
        sql.push_str(" WHERE id < ?");
        args.push(json!(before));
    }
    sql.push_str(" ORDER BY id DESC");
    if let Some(limit) = limit {
        sql.push_str(" LIMIT ?");
        args.push(json!(limit));
    }
    sql.push_str(&format!(
        ") r LEFT JOIN {source_table} s ON s.ruleId = r.id ORDER BY r.id DESC"
    ));
    json!({"sql": sql, "args": args})
}

pub fn tables_plan() -> Value {
    let mut families = Map::new();
    for (key, kind) in [
        ("block", "block"),
        ("allow", "allow"),
        ("rewrite", "rewrite"),
    ] {
        let (table, source_table) = crate::identity::tables(kind);
        families.insert(
            String::from(key),
            json!({"table": table, "sourceTable": source_table}),
        );
    }
    let (table, source_table) = SOURCE_TABLES[3];
    families.insert(
        String::from("url"),
        json!({"table": table, "sourceTable": source_table}),
    );
    let (table, source_table) = SOURCE_TABLES[7];
    families.insert(
        String::from("ip"),
        json!({"table": table, "sourceTable": source_table}),
    );
    families.insert(String::from("userSources"), json!(USER_SOURCES));
    Value::Object(families)
}

pub fn summary(plan: &ImportPlan<'_>) -> Map<String, Value> {
    let mut summary = Map::new();
    summary.insert(String::from("typeSkipped"), json!(plan.counts.type_skipped));
    summary.insert(String::from("cosmetic"), json!(plan.counts.cosmetic));
    summary.insert(String::from("duplicate"), json!(plan.counts.duplicate));
    summary.insert(String::from("invalid"), json!(plan.counts.invalid));
    summary.insert(String::from("unsupported"), json!(plan.counts.unsupported));
    summary.insert(String::from("badfiltered"), json!(plan.counts.badfiltered));
    summary
}

/// Dart 侧的 JSON 计划输出。原生入库直接使用强类型计划，不经过这里。
pub fn steps_json(steps: &[PlanStep<'_>]) -> Vec<Value> {
    steps
        .iter()
        .map(|step| {
            json!({
                "sql": step.sql,
                "args": step.args.iter().map(SqlArg::to_json).collect::<Vec<Value>>(),
                "changes": step.changes,
            })
        })
        .collect()
}

pub fn batches_json(batches: &[PlanBatch<'_>]) -> Vec<Value> {
    batches
        .iter()
        .map(|batch| {
            json!({
                "family": batch.family,
                "steps": steps_json(&batch.steps),
            })
        })
        .collect()
}

pub fn plan_json(plan: &SourcePlan<'_>) -> Value {
    json!({
        "steps": steps_json(&plan.steps),
        "orphans": plan
            .orphans
            .iter()
            .map(|orphan| json!({
                "table": orphan.table,
                "selectSql": orphan.select_sql,
                "selectArgs": [orphan.select_limit],
                "deletePrefix": orphan.delete_prefix,
            }))
            .collect::<Vec<Value>>(),
    })
}

#[cfg(test)]
#[path = "import/tests.rs"]
mod tests;
