#pragma once

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"

namespace diting::rule_store {

struct SqlArg {
    enum class Kind { Null, Int, Text };
    Kind kind = Kind::Null;
    int64_t int_value = 0;
    std::string text_value;

    static SqlArg null();
    static SqlArg integer(int64_t value);
    static SqlArg text(std::string value);
    json::Value to_json() const;
};

struct PlanStep {
    std::string sql;
    std::vector<SqlArg> args;
    bool changes = false;
};

struct PlanBatch {
    std::string family;
    std::vector<PlanStep> steps;
};

struct OrphanSpec {
    std::string table;
    std::string select_sql;
    int64_t select_limit = 0;
    std::string delete_prefix;
};

struct SourcePlan {
    std::vector<PlanStep> steps;
    std::vector<OrphanSpec> orphans;
};

struct ImportCounts {
    int64_t type_skipped = 0;
    int64_t cosmetic = 0;
    int64_t duplicate = 0;
    int64_t invalid = 0;
    int64_t unsupported = 0;
    int64_t badfiltered = 0;
};

struct ImportPlan {
    std::vector<PlanBatch> batches;
    ImportCounts counts;
};

struct DomainRule {
    std::string pattern;
    std::string raw_line;
    bool important = false;
    std::optional<std::string> app_scope;
    bool app_inverted = false;
    bool is_wildcard = false;
    std::optional<std::string> denyallow;
    bool is_regex = false;
    std::optional<std::string> dns_type;
    std::optional<std::string> group;
};

struct RewriteRule {
    std::string pattern;
    std::string target_type;
    std::string target_value;
    std::string raw_line;
};

struct UrlRule {
    std::string pattern;
    std::string raw_line;
    bool is_allow = false;
    std::optional<std::string> app_scope;
};

struct CosmeticRule {
    std::string domain;
    std::string selector;
    std::string raw_line;
    bool is_exception = false;
};

struct ScriptletRule {
    std::string domain;
    std::string name;
    std::string args_json;
    std::string raw_line;
    bool is_exception = false;
};

struct RemoveParamRule {
    std::string pattern;
    std::string param;
    std::string raw_line;
};

struct IpRule {
    std::string cidr;
    std::string raw_line;
    bool is_allow = false;
};

struct ImportRules {
    std::vector<DomainRule> block;
    std::vector<DomainRule> allow;
    std::vector<RewriteRule> rewrite;
    std::vector<UrlRule> url_block;
    std::vector<UrlRule> url_allow;
    std::vector<CosmeticRule> cosmetic;
    std::vector<ScriptletRule> scriptlet;
    std::vector<RemoveParamRule> remove_param;
    std::vector<IpRule> ip;
};

inline constexpr std::array<std::pair<std::string_view, std::string_view>, 8> kSourceTables = {{
    {"block_rule", "block_rule_source"},
    {"allow_rule", "allow_rule_source"},
    {"rewrite_rule", "rewrite_rule_source"},
    {"go_url_rule", "go_url_rule_source"},
    {"cosmetic_rule", "cosmetic_rule_source"},
    {"scriptlet_rule", "scriptlet_rule_source"},
    {"remove_param_rule", "remove_param_rule_source"},
    {"ip_rule", "ip_rule_source"},
}};
inline constexpr std::array<std::string_view, 3> kUserSources = {"useradd", "local_import",
                                                                 "local_hosts"};
inline constexpr int64_t kOrphanPageSize = 2000;

PlanStep make_step(std::string sql, std::vector<SqlArg> args);
PlanStep make_counted_step(std::string sql, std::vector<SqlArg> args);

std::vector<PlanStep> domain_batch_steps(const std::string& table, const std::string& source_table,
                                         const std::vector<DomainRule>& rules,
                                         std::string_view source, bool enabled, int64_t now);
std::vector<PlanStep> rewrite_batch_steps(const std::vector<RewriteRule>& rules,
                                          std::string_view source, bool enabled, int64_t now);
std::vector<PlanStep> url_batch_steps(const std::vector<UrlRule>& rules, std::string_view source,
                                      bool enabled, int64_t now);
std::vector<PlanStep> cosmetic_batch_steps(const std::vector<CosmeticRule>& rules,
                                           std::string_view source, bool enabled, int64_t now);
std::vector<PlanStep> scriptlet_batch_steps(const std::vector<ScriptletRule>& rules,
                                            std::string_view source, bool enabled, int64_t now);
std::vector<PlanStep> remove_param_batch_steps(const std::vector<RemoveParamRule>& rules,
                                               std::string_view source, bool enabled, int64_t now);
std::vector<PlanStep> ip_batch_steps(const std::vector<IpRule>& rules, std::string_view source,
                                     bool enabled, int64_t now);

ImportPlan import_plan(const json::Value& parsed, std::string_view source, std::string_view kind,
                       bool enabled, size_t chunk_size, int64_t now);
ImportPlan build_import_plan(ImportRules rules, ImportCounts counts, std::string_view source,
                             std::string_view kind, bool enabled, size_t chunk_size, int64_t now);
SourcePlan remove_source_plan(std::string_view source);
SourcePlan commit_source_plan(std::string_view staging, std::string_view source, bool enabled);
SourcePlan set_source_enabled_plan(std::string_view source, bool enabled);
json::Value page_query(std::string_view kind, std::optional<int64_t> before_id,
                       std::optional<int64_t> limit);
json::Value tables_plan();
json::Value summary(const ImportPlan& plan);
std::vector<json::Value> steps_json(const std::vector<PlanStep>& steps);
std::vector<json::Value> batches_json(const std::vector<PlanBatch>& batches);
json::Value plan_json(const SourcePlan& plan);

}  // namespace diting::rule_store
