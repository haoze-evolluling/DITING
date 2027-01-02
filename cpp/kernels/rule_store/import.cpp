#include "kernels/rule_store/import.hpp"

#include <algorithm>
#include <cstddef>

#include "common/unicode.hpp"
#include "kernels/rule_store/identity.hpp"
#include "kernels/rule_store/probe.hpp"

namespace diting::rule_store {
namespace {

const json::Value& empty_array() {
    static const json::Value value = json::Value::array();
    return value;
}

const json::Value& array_or_empty(const json::Value* value) {
    return value == nullptr ? empty_array() : *value;
}

std::optional<std::string> copy_text_ref(const json::Value& value, std::string_view key) {
    const auto found = text_ref(value, key);
    if (!found.has_value()) {
        return std::nullopt;
    }
    return std::string(*found);
}

DomainRule domain_view(const json::Value& rule) {
    DomainRule out;
    const auto pattern = text_ref(rule, "pattern");
    out.pattern = pattern.has_value() ? std::string(*pattern) : std::string();
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.pattern;
    out.important = flag(rule, "important").value_or(false);
    out.app_scope = copy_text_ref(rule, "appScope");
    out.app_inverted = flag(rule, "appInverted").value_or(false);
    out.is_wildcard = flag(rule, "isWildcard").value_or(false);
    if (const auto denyallow = text_ref(rule, "denyallow");
        denyallow.has_value() && !denyallow->empty()) {
        out.denyallow = std::string(*denyallow);
    }
    out.is_regex = flag(rule, "isRegex").value_or(false);
    out.dns_type = copy_text_ref(rule, "dnsType");
    out.group = copy_text_ref(rule, "group");
    return out;
}

RewriteRule rewrite_view(const json::Value& rule) {
    RewriteRule out;
    const auto pattern = text_ref(rule, "pattern");
    out.pattern = pattern.has_value() ? std::string(*pattern) : std::string();
    out.target_type = text_ref(rule, "targetType").value_or(std::string_view());
    out.target_value = text_ref(rule, "targetValue").value_or(std::string_view());
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.pattern;
    return out;
}

UrlRule url_view(const json::Value& rule) {
    UrlRule out;
    const auto pattern = text_ref(rule, "pattern");
    out.pattern = pattern.has_value() ? std::string(*pattern) : std::string();
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.pattern;
    out.is_allow = flag(rule, "isAllow").value_or(false);
    out.app_scope = copy_text_ref(rule, "appScope");
    return out;
}

CosmeticRule cosmetic_view(const json::Value& rule) {
    CosmeticRule out;
    const auto domain = text_ref(rule, "domain");
    out.domain = domain.has_value() ? std::string(*domain) : std::string();
    out.selector = text_ref(rule, "selector").value_or(std::string_view());
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.domain;
    out.is_exception = flag(rule, "isException").value_or(false);
    return out;
}

ScriptletRule scriptlet_view(const json::Value& rule) {
    ScriptletRule out;
    const auto domain = text_ref(rule, "domain");
    out.domain = domain.has_value() ? std::string(*domain) : std::string();
    out.name = text_ref(rule, "name").value_or(std::string_view());
    out.args_json = text_ref(rule, "argsJson").value_or("[]");
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.domain;
    out.is_exception = flag(rule, "isException").value_or(false);
    return out;
}

RemoveParamRule remove_param_view(const json::Value& rule) {
    RemoveParamRule out;
    const auto pattern = text_ref(rule, "pattern");
    out.pattern = pattern.has_value() ? std::string(*pattern) : std::string();
    out.param = text_ref(rule, "param").value_or(std::string_view());
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.pattern;
    return out;
}

IpRule ip_view(const json::Value& rule) {
    IpRule out;
    const auto cidr = text_ref(rule, "cidr");
    out.cidr = cidr.has_value() ? std::string(*cidr) : std::string();
    const auto raw_line = text_ref(rule, "rawLine");
    out.raw_line = raw_line.has_value() ? std::string(*raw_line) : out.cidr;
    out.is_allow = flag(rule, "isAllow").value_or(false);
    return out;
}

bool keep_url_rule(const UrlRule& rule) {
    return !rule.app_scope.has_value() || unicode::trim(*rule.app_scope).empty();
}

template <typename T, typename Builder>
void push_batches(std::vector<PlanBatch>& batches, std::string_view family,
                  const std::vector<T>& rules, size_t chunk_size, Builder build) {
    if (rules.empty()) {
        return;
    }
    if (chunk_size == 0) {
        chunk_size = 1;
    }
    for (size_t offset = 0; offset < rules.size(); offset += chunk_size) {
        const size_t count = std::min(chunk_size, rules.size() - offset);
        std::vector<T> chunk(rules.begin() + static_cast<std::ptrdiff_t>(offset),
                             rules.begin() + static_cast<std::ptrdiff_t>(offset + count));
        batches.push_back(PlanBatch{std::string(family), build(chunk)});
    }
}

std::vector<OrphanSpec> orphan_specs() {
    std::vector<OrphanSpec> orphans;
    orphans.reserve(kSourceTables.size());
    for (const auto& [table, source_table] : kSourceTables) {
        const std::string table_text(table);
        const std::string source_text(source_table);
        OrphanSpec spec;
        spec.table = table_text;
        spec.select_sql = "SELECT id FROM " + table_text + " WHERE NOT EXISTS (SELECT 1 FROM " +
                          source_text + " s WHERE s.ruleId = " + table_text +
                          ".id) ORDER BY id LIMIT ?";
        spec.select_limit = kOrphanPageSize;
        spec.delete_prefix = "DELETE FROM " + table_text + " WHERE id IN (";
        orphans.push_back(std::move(spec));
    }
    return orphans;
}

json::Value table_entry(std::string_view table, std::string_view source_table) {
    json::Value entry = json::Value::object();
    entry["table"] = std::string(table);
    entry["sourceTable"] = std::string(source_table);
    return entry;
}

}  // namespace

SqlArg SqlArg::null() {
    return SqlArg{};
}

SqlArg SqlArg::integer(int64_t value) {
    SqlArg arg;
    arg.kind = Kind::Int;
    arg.int_value = value;
    return arg;
}

SqlArg SqlArg::text(std::string value) {
    SqlArg arg;
    arg.kind = Kind::Text;
    arg.text_value = std::move(value);
    return arg;
}

json::Value SqlArg::to_json() const {
    switch (kind) {
        case Kind::Null:
            return nullptr;
        case Kind::Int:
            return int_value;
        case Kind::Text:
            return text_value;
    }
    return nullptr;
}

ImportPlan build_import_plan(ImportRules rules, ImportCounts counts, std::string_view source,
                             std::string_view kind, bool enabled, size_t chunk_size,
                             int64_t now) {
    const bool domain_only = kind != "hosts";
    std::vector<PlanBatch> batches;
    auto url_block = std::move(rules.url_block);
    auto url_allow = std::move(rules.url_allow);
    auto cosmetic = std::move(rules.cosmetic);
    auto scriptlet = std::move(rules.scriptlet);
    auto remove_param = std::move(rules.remove_param);
    auto ip = std::move(rules.ip);

    push_batches(batches, "block", rules.block, chunk_size, [&](const std::vector<DomainRule>& chunk) {
        return domain_batch_steps("block_rule", "block_rule_source", chunk, source, enabled, now);
    });
    if (domain_only) {
        push_batches(batches, "allow", rules.allow, chunk_size,
                     [&](const std::vector<DomainRule>& chunk) {
                         return domain_batch_steps("allow_rule", "allow_rule_source", chunk,
                                                   source, enabled, now);
                     });
    }
    push_batches(batches, "rewrite", rules.rewrite, chunk_size,
                 [&](const std::vector<RewriteRule>& chunk) {
                     return rewrite_batch_steps(chunk, source, enabled, now);
                 });
    if (domain_only) {
        std::vector<UrlRule> kept_block;
        for (auto& rule : url_block) {
            if (keep_url_rule(rule)) {
                kept_block.push_back(std::move(rule));
            }
        }
        std::vector<UrlRule> kept_allow;
        for (auto& rule : url_allow) {
            if (keep_url_rule(rule)) {
                kept_allow.push_back(std::move(rule));
            }
        }
        push_batches(batches, "urlBlock", kept_block, chunk_size,
                     [&](const std::vector<UrlRule>& chunk) {
                         return url_batch_steps(chunk, source, enabled, now);
                     });
        push_batches(batches, "urlAllow", kept_allow, chunk_size,
                     [&](const std::vector<UrlRule>& chunk) {
                         return url_batch_steps(chunk, source, enabled, now);
                     });
        push_batches(batches, "cosmetic", cosmetic, chunk_size,
                     [&](const std::vector<CosmeticRule>& chunk) {
                         return cosmetic_batch_steps(chunk, source, enabled, now);
                     });
        push_batches(batches, "scriptlet", scriptlet, chunk_size,
                     [&](const std::vector<ScriptletRule>& chunk) {
                         return scriptlet_batch_steps(chunk, source, enabled, now);
                     });
        push_batches(batches, "removeParam", remove_param, chunk_size,
                     [&](const std::vector<RemoveParamRule>& chunk) {
                         return remove_param_batch_steps(chunk, source, enabled, now);
                     });
        push_batches(batches, "ip", ip, chunk_size, [&](const std::vector<IpRule>& chunk) {
            return ip_batch_steps(chunk, source, enabled, now);
        });
        counts.type_skipped = 0;
        counts.cosmetic = static_cast<int64_t>(cosmetic.size());
    } else {
        counts.type_skipped = static_cast<int64_t>(rules.allow.size() + url_block.size() +
                                                   url_allow.size() + cosmetic.size() +
                                                   scriptlet.size() + remove_param.size() +
                                                   ip.size());
        counts.cosmetic = 0;
    }
    return ImportPlan{std::move(batches), counts};
}

ImportPlan import_plan(const json::Value& parsed, std::string_view source, std::string_view kind,
                       bool enabled, size_t chunk_size, int64_t now) {
    ImportRules rules;
    for (const auto& item : array_or_empty(list(parsed, "blockRules"))) {
        rules.block.push_back(domain_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "allowRules"))) {
        rules.allow.push_back(domain_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "rewriteRules"))) {
        rules.rewrite.push_back(rewrite_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "urlBlockRules"))) {
        rules.url_block.push_back(url_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "urlAllowRules"))) {
        rules.url_allow.push_back(url_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "cosmeticRules"))) {
        rules.cosmetic.push_back(cosmetic_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "scriptletRules"))) {
        rules.scriptlet.push_back(scriptlet_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "removeParamRules"))) {
        rules.remove_param.push_back(remove_param_view(item));
    }
    for (const auto& item : array_or_empty(list(parsed, "ipRules"))) {
        rules.ip.push_back(ip_view(item));
    }
    ImportCounts counts;
    counts.duplicate = integer(parsed, "duplicateCount").value_or(0);
    counts.invalid = integer(parsed, "invalidCount").value_or(0);
    counts.unsupported = integer(parsed, "unsupportedCount").value_or(0);
    counts.badfiltered = integer(parsed, "badfilteredCount").value_or(0);
    return build_import_plan(std::move(rules), counts, source, kind, enabled, chunk_size, now);
}

SourcePlan remove_source_plan(std::string_view source) {
    SourcePlan plan;
    for (const auto& [table, source_table] : kSourceTables) {
        (void)table;
        plan.steps.push_back(make_step(
            "DELETE FROM " + std::string(source_table) + " WHERE source = ?",
            {SqlArg::text(std::string(source))}));
    }
    plan.orphans = orphan_specs();
    return plan;
}

SourcePlan commit_source_plan(std::string_view staging, std::string_view source, bool enabled) {
    SourcePlan plan;
    for (const auto& [table, source_table] : kSourceTables) {
        (void)table;
        const std::string source_text(source_table);
        plan.steps.push_back(make_step(
            "DELETE FROM " + source_text + " WHERE source = ?",
            {SqlArg::text(std::string(source))}));
        plan.steps.push_back(make_step(
            "INSERT OR IGNORE INTO " + source_text +
                " (ruleId, source, enabled) SELECT ruleId, ?, ? FROM " + source_text +
                " WHERE source = ?",
            {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0),
             SqlArg::text(std::string(staging))}));
        plan.steps.push_back(make_step(
            "DELETE FROM " + source_text + " WHERE source = ?",
            {SqlArg::text(std::string(staging))}));
    }
    plan.orphans = orphan_specs();
    return plan;
}

SourcePlan set_source_enabled_plan(std::string_view source, bool enabled) {
    SourcePlan plan;
    for (const auto& [table, source_table] : kSourceTables) {
        (void)table;
        plan.steps.push_back(make_step(
            "UPDATE " + std::string(source_table) + " SET enabled = ? WHERE source = ?",
            {SqlArg::integer(enabled ? 1 : 0), SqlArg::text(std::string(source))}));
    }
    return plan;
}

json::Value page_query(std::string_view kind, std::optional<int64_t> before_id,
                       std::optional<int64_t> limit) {
    const auto [table, source_table] = tables(kind);
    std::string sql = "SELECT r.*, s.source AS sourceName, s.enabled AS sourceEnabled FROM "
                      "(SELECT * FROM " +
                      std::string(table);
    json::Value args = json::Value::array();
    if (before_id.has_value()) {
        sql += " WHERE id < ?";
        args.push_back(*before_id);
    }
    sql += " ORDER BY id DESC";
    if (limit.has_value()) {
        sql += " LIMIT ?";
        args.push_back(*limit);
    }
    sql += ") r LEFT JOIN " + std::string(source_table) + " s ON s.ruleId = r.id ORDER BY "
           "r.id DESC";
    json::Value result = json::Value::object();
    result["sql"] = sql;
    result["args"] = args;
    return result;
}

json::Value tables_plan() {
    json::Value families = json::Value::object();
    for (const auto& key : {"block", "allow", "rewrite"}) {
        const auto [table, source_table] = tables(key);
        families[key] = table_entry(table, source_table);
    }
    families["url"] = table_entry(kSourceTables[3].first, kSourceTables[3].second);
    families["ip"] = table_entry(kSourceTables[7].first, kSourceTables[7].second);
    json::Value sources = json::Value::array();
    for (const auto source : kUserSources) {
        sources.push_back(std::string(source));
    }
    families["userSources"] = sources;
    return families;
}

json::Value summary(const ImportPlan& plan) {
    json::Value result = json::Value::object();
    result["typeSkipped"] = plan.counts.type_skipped;
    result["cosmetic"] = plan.counts.cosmetic;
    result["duplicate"] = plan.counts.duplicate;
    result["invalid"] = plan.counts.invalid;
    result["unsupported"] = plan.counts.unsupported;
    result["badfiltered"] = plan.counts.badfiltered;
    return result;
}

std::vector<json::Value> steps_json(const std::vector<PlanStep>& steps) {
    std::vector<json::Value> out;
    out.reserve(steps.size());
    for (const auto& step : steps) {
        json::Value item = json::Value::object();
        item["sql"] = step.sql;
        json::Value args = json::Value::array();
        for (const auto& arg : step.args) {
            args.push_back(arg.to_json());
        }
        item["args"] = args;
        item["changes"] = step.changes;
        out.push_back(std::move(item));
    }
    return out;
}

std::vector<json::Value> batches_json(const std::vector<PlanBatch>& batches) {
    std::vector<json::Value> out;
    out.reserve(batches.size());
    for (const auto& batch : batches) {
        json::Value item = json::Value::object();
        item["family"] = batch.family;
        json::Value steps = json::Value::array();
        for (auto& step : steps_json(batch.steps)) {
            steps.push_back(std::move(step));
        }
        item["steps"] = steps;
        out.push_back(std::move(item));
    }
    return out;
}

json::Value plan_json(const SourcePlan& plan) {
    json::Value result = json::Value::object();
    json::Value steps = json::Value::array();
    for (auto& step : steps_json(plan.steps)) {
        steps.push_back(std::move(step));
    }
    result["steps"] = steps;
    json::Value orphans = json::Value::array();
    for (const auto& orphan : plan.orphans) {
        json::Value item = json::Value::object();
        item["table"] = orphan.table;
        item["selectSql"] = orphan.select_sql;
        item["selectArgs"] = json::Value::array({orphan.select_limit});
        item["deletePrefix"] = orphan.delete_prefix;
        orphans.push_back(std::move(item));
    }
    result["orphans"] = orphans;
    return result;
}

}  // namespace diting::rule_store
