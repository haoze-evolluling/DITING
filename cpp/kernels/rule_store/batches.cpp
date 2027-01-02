#include "kernels/rule_store/import.hpp"

#include "kernels/rule_store/identity.hpp"

namespace diting::rule_store {
namespace {

constexpr size_t kBulkRows = 50;
constexpr std::string_view kDomainTemp = "diting_import_domain";
constexpr std::string_view kRewriteTemp = "diting_import_rewrite";
constexpr std::string_view kUrlTemp = "diting_import_url";
constexpr std::string_view kCosmeticTemp = "diting_import_cosmetic";
constexpr std::string_view kScriptletTemp = "diting_import_scriptlet";
constexpr std::string_view kRemoveParamTemp = "diting_import_remove_param";
constexpr std::string_view kIpTemp = "diting_import_ip";

SqlArg optional_arg(const std::optional<std::string>& value) {
    return value.has_value() ? SqlArg::text(*value) : SqlArg::null();
}

std::vector<PlanStep> bulk_insert_steps(const std::string& table,
                                        const std::vector<std::string>& columns,
                                        const std::vector<std::vector<SqlArg>>& rows) {
    std::vector<PlanStep> steps;
    const size_t width = columns.size();
    std::string joined_columns;
    for (size_t index = 0; index < width; ++index) {
        if (index != 0) {
            joined_columns += ", ";
        }
        joined_columns += columns[index];
    }
    for (size_t offset = 0; offset < rows.size(); offset += kBulkRows) {
        const size_t count = std::min(kBulkRows, rows.size() - offset);
        std::string placeholders;
        for (size_t row = 0; row < count; ++row) {
            if (row != 0) {
                placeholders += ", ";
            }
            placeholders.push_back('(');
            for (size_t column = 0; column < width; ++column) {
                if (column != 0) {
                    placeholders += ", ";
                }
                placeholders.push_back('?');
            }
            placeholders.push_back(')');
        }
        std::vector<SqlArg> args;
        args.reserve(count * width);
        for (size_t row = offset; row < offset + count; ++row) {
            for (const auto& arg : rows[row]) {
                args.push_back(arg);
            }
        }
        steps.push_back(make_step(
            "INSERT INTO " + table + " (" + joined_columns + ") VALUES " + placeholders,
            std::move(args)));
    }
    return steps;
}

PlanStep create_temp_step(std::string_view table, std::string_view columns) {
    return make_step("CREATE TEMP TABLE IF NOT EXISTS " + std::string(table) + " (" +
                         std::string(columns) + ")",
                     {});
}

PlanStep clear_temp_step(std::string_view table) {
    return make_step("DELETE FROM " + std::string(table), {});
}

std::vector<std::string> domain_temp_columns() {
    return {"pattern", "rawLine", "important", "appScope", "appInverted",
            "isWildcard", "denyallow", "isRegex", "dnsType", "groupName"};
}

std::string_view domain_temp_sql() {
    return "pattern TEXT, rawLine TEXT, important INTEGER, appScope TEXT, appInverted INTEGER, "
           "isWildcard INTEGER, denyallow TEXT, isRegex INTEGER, dnsType TEXT, groupName TEXT";
}

}  // namespace

PlanStep make_step(std::string sql, std::vector<SqlArg> args) {
    return PlanStep{std::move(sql), std::move(args), false};
}

PlanStep make_counted_step(std::string sql, std::vector<SqlArg> args) {
    return PlanStep{std::move(sql), std::move(args), true};
}

std::vector<PlanStep> domain_batch_steps(const std::string& table,
                                         const std::string& source_table,
                                         const std::vector<DomainRule>& rules,
                                         std::string_view source, bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({
            SqlArg::text(rule.pattern),
            SqlArg::text(rule.raw_line),
            SqlArg::integer(rule.important ? 1 : 0),
            optional_arg(rule.app_scope),
            SqlArg::integer(rule.app_inverted ? 1 : 0),
            SqlArg::integer(rule.is_wildcard ? 1 : 0),
            optional_arg(rule.denyallow),
            SqlArg::integer(rule.is_regex ? 1 : 0),
            optional_arg(rule.dns_type),
            optional_arg(rule.group),
        });
    }
    const std::string identity_sql = domain_identity_sql("r", "t");
    const std::string temp(kDomainTemp);
    auto insert = make_step(
        "INSERT INTO " + table +
            " (pattern, rawLine, addedAt, enabled, groupName, important, appScope, "
            "appInverted, isWildcard, denyallow, isRegex, dnsType) "
            "SELECT t.pattern, t.rawLine, ?, 1, t.groupName, t.important, t.appScope, "
            "t.appInverted, t.isWildcard, t.denyallow, t.isRegex, t.dnsType FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM " + table + " r WHERE " + identity_sql +
            ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO " + source_table +
            " (ruleId, source, enabled) SELECT r.id, ?, ? FROM " + temp + " t JOIN " + table +
            " r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {create_temp_step(kDomainTemp, domain_temp_sql()),
                                   clear_temp_step(kDomainTemp)};
    auto bulk = bulk_insert_steps(temp, domain_temp_columns(), rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kDomainTemp));
    return steps;
}

std::vector<PlanStep> rewrite_batch_steps(const std::vector<RewriteRule>& rules,
                                          std::string_view source, bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({SqlArg::text(rule.pattern), SqlArg::text(rule.target_type),
                        SqlArg::text(rule.target_value), SqlArg::text(rule.raw_line)});
    }
    const std::string identity_sql =
        "r.pattern = t.pattern AND r.targetType = t.targetType AND r.targetValue = "
        "t.targetValue";
    const std::string temp(kRewriteTemp);
    auto insert = make_step(
        "INSERT INTO rewrite_rule (pattern, targetType, targetValue, rawLine, addedAt, "
        "enabled) SELECT t.pattern, t.targetType, t.targetValue, t.rawLine, ?, 1 FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM rewrite_rule r WHERE " + identity_sql +
            ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO rewrite_rule_source (ruleId, source, enabled) SELECT r.id, ?, "
        "? FROM " +
            temp + " t JOIN rewrite_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kRewriteTemp,
                         "pattern TEXT, targetType TEXT, targetValue TEXT, rawLine TEXT"),
        clear_temp_step(kRewriteTemp)};
    auto bulk = bulk_insert_steps(
        temp, {"pattern", "targetType", "targetValue", "rawLine"}, rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kRewriteTemp));
    return steps;
}

std::vector<PlanStep> url_batch_steps(const std::vector<UrlRule>& rules, std::string_view source,
                                      bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        const std::string kind = rule.is_allow ? "allow" : "block";
        rows.push_back({SqlArg::text(rule.pattern), SqlArg::text(kind),
                        SqlArg::text(rule.raw_line)});
    }
    const std::string identity_sql = "r.pattern = t.pattern AND r.kind = t.kind";
    const std::string temp(kUrlTemp);
    auto insert = make_step(
        "INSERT INTO go_url_rule (pattern, kind, rawLine, addedAt, enabled) SELECT t.pattern, "
        "t.kind, t.rawLine, ?, 1 FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM go_url_rule r WHERE " + identity_sql +
            ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO go_url_rule_source (ruleId, source, enabled) SELECT r.id, ?, ? "
        "FROM " +
            temp + " t JOIN go_url_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kUrlTemp, "pattern TEXT, kind TEXT, rawLine TEXT"),
        clear_temp_step(kUrlTemp)};
    auto bulk = bulk_insert_steps(temp, {"pattern", "kind", "rawLine"}, rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kUrlTemp));
    return steps;
}

std::vector<PlanStep> cosmetic_batch_steps(const std::vector<CosmeticRule>& rules,
                                           std::string_view source, bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({SqlArg::text(rule.domain), SqlArg::text(rule.selector),
                        SqlArg::text(rule.raw_line),
                        SqlArg::integer(rule.is_exception ? 1 : 0)});
    }
    const std::string identity_sql =
        "r.domain = t.domain AND r.selector = t.selector AND r.isException = t.isException";
    const std::string temp(kCosmeticTemp);
    auto insert = make_step(
        "INSERT INTO cosmetic_rule (domain, selector, rawLine, addedAt, enabled, isException) "
        "SELECT t.domain, t.selector, t.rawLine, ?, 1, t.isException FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM cosmetic_rule r WHERE " + identity_sql +
            ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO cosmetic_rule_source (ruleId, source, enabled) SELECT r.id, ?, "
        "? FROM " +
            temp + " t JOIN cosmetic_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kCosmeticTemp,
                         "domain TEXT, selector TEXT, rawLine TEXT, isException INTEGER"),
        clear_temp_step(kCosmeticTemp)};
    auto bulk = bulk_insert_steps(temp, {"domain", "selector", "rawLine", "isException"}, rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kCosmeticTemp));
    return steps;
}

std::vector<PlanStep> scriptlet_batch_steps(const std::vector<ScriptletRule>& rules,
                                            std::string_view source, bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({SqlArg::text(rule.domain), SqlArg::text(rule.name),
                        SqlArg::text(rule.args_json), SqlArg::text(rule.raw_line),
                        SqlArg::integer(rule.is_exception ? 1 : 0)});
    }
    const std::string identity_sql =
        "r.domain = t.domain AND r.name = t.name AND r.argsJson = t.argsJson AND r.isException "
        "= t.isException";
    const std::string temp(kScriptletTemp);
    auto insert = make_step(
        "INSERT INTO scriptlet_rule (domain, name, argsJson, rawLine, addedAt, enabled, "
        "isException) SELECT t.domain, t.name, t.argsJson, t.rawLine, ?, 1, t.isException FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM scriptlet_rule r WHERE " + identity_sql +
            ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO scriptlet_rule_source (ruleId, source, enabled) SELECT r.id, ?, "
        "? FROM " +
            temp + " t JOIN scriptlet_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kScriptletTemp,
                         "domain TEXT, name TEXT, argsJson TEXT, rawLine TEXT, isException INTEGER"),
        clear_temp_step(kScriptletTemp)};
    auto bulk = bulk_insert_steps(temp, {"domain", "name", "argsJson", "rawLine", "isException"},
                                  rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kScriptletTemp));
    return steps;
}

std::vector<PlanStep> remove_param_batch_steps(const std::vector<RemoveParamRule>& rules,
                                               std::string_view source, bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({SqlArg::text(rule.pattern), SqlArg::text(rule.param),
                        SqlArg::text(rule.raw_line)});
    }
    const std::string identity_sql = "r.pattern = t.pattern AND r.param = t.param";
    const std::string temp(kRemoveParamTemp);
    auto insert = make_step(
        "INSERT INTO remove_param_rule (pattern, param, rawLine, addedAt, enabled) SELECT "
        "t.pattern, t.param, t.rawLine, ?, 1 FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM remove_param_rule r WHERE " +
            identity_sql + ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO remove_param_rule_source (ruleId, source, enabled) SELECT r.id, "
        "?, ? FROM " +
            temp + " t JOIN remove_param_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kRemoveParamTemp, "pattern TEXT, param TEXT, rawLine TEXT"),
        clear_temp_step(kRemoveParamTemp)};
    auto bulk = bulk_insert_steps(temp, {"pattern", "param", "rawLine"}, rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kRemoveParamTemp));
    return steps;
}

std::vector<PlanStep> ip_batch_steps(const std::vector<IpRule>& rules, std::string_view source,
                                     bool enabled, int64_t now) {
    std::vector<std::vector<SqlArg>> rows;
    rows.reserve(rules.size());
    for (const auto& rule : rules) {
        rows.push_back({SqlArg::text(rule.cidr), SqlArg::text(rule.raw_line),
                        SqlArg::integer(rule.is_allow ? 1 : 0)});
    }
    const std::string identity_sql = "r.cidr = t.cidr AND r.isAllow = t.isAllow";
    const std::string temp(kIpTemp);
    auto insert = make_step(
        "INSERT INTO ip_rule (cidr, rawLine, addedAt, enabled, isAllow) SELECT t.cidr, "
        "t.rawLine, ?, 1, t.isAllow FROM " +
            temp + " t WHERE NOT EXISTS (SELECT 1 FROM ip_rule r WHERE " + identity_sql + ")",
        {SqlArg::integer(now)});
    auto link = make_counted_step(
        "INSERT OR IGNORE INTO ip_rule_source (ruleId, source, enabled) SELECT r.id, ?, ? FROM " +
            temp + " t JOIN ip_rule r ON " + identity_sql,
        {SqlArg::text(std::string(source)), SqlArg::integer(enabled ? 1 : 0)});
    std::vector<PlanStep> steps = {
        create_temp_step(kIpTemp, "cidr TEXT, rawLine TEXT, isAllow INTEGER"),
        clear_temp_step(kIpTemp)};
    auto bulk = bulk_insert_steps(temp, {"cidr", "rawLine", "isAllow"}, rows);
    steps.insert(steps.end(), std::make_move_iterator(bulk.begin()),
                 std::make_move_iterator(bulk.end()));
    steps.push_back(std::move(insert));
    steps.push_back(std::move(link));
    steps.push_back(clear_temp_step(kIpTemp));
    return steps;
}

}  // namespace diting::rule_store
