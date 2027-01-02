#include "kernels/rule_import/import.hpp"

#include <cstdint>
#include <cstdio>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "kernels/rule_core/models.hpp"
#include "kernels/rule_core/stream.hpp"
#include "kernels/rule_import/fs_io.hpp"
#include "kernels/rule_import/serde_json.hpp"
#include "kernels/rule_import/sqlite.hpp"
#include "kernels/rule_store/import.hpp"

namespace diting::rule_import {
namespace {

constexpr uint32_t kHashSeed = 0x811c9dc5u;
constexpr uint32_t kHashPrime = 0x01000193u;

const char* const kSubscriptionUpdateSql =
    "UPDATE subscription SET ruleCount = ?1, lastUpdated = ?2, "
    "importState = 'ready', importError = NULL, ruleSetHash = ?3, "
    "lastAttemptAt = ?2, consecutiveFailureCount = 0 WHERE id = ?4";

std::optional<std::string_view> text_field(const json::Value& value, std::string_view key) {
    return json::as_str(json::member(value, key));
}

std::optional<int64_t> integer_field(const json::Value& value, std::string_view key) {
    return json::as_i64(json::member(value, key));
}

std::optional<bool> flag_field(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr) {
        return std::nullopt;
    }
    if (json::is_boolean(field)) {
        return json::as_bool(field);
    }
    if (json::is_number(field)) {
        const auto number = json::as_i64(field);
        if (number.has_value()) {
            return *number != 0;
        }
    }
    return std::nullopt;
}

std::string format_hash(uint32_t state) {
    char buffer[16];
    std::snprintf(buffer, sizeof(buffer), "%08x", state);
    return std::string(buffer);
}

void hash_line(uint32_t& state, std::string_view line) {
    size_t index = 0;
    while (index < line.size()) {
        const unsigned char lead = static_cast<unsigned char>(line[index]);
        uint32_t codepoint = lead;
        size_t length = 1;
        if (lead >= 0xF0 && lead <= 0xF4 && index + 3 < line.size()) {
            codepoint = ((static_cast<uint32_t>(lead) & 0x07u) << 18) |
                        ((static_cast<uint32_t>(static_cast<unsigned char>(line[index + 1])) &
                          0x3Fu)
                         << 12) |
                        ((static_cast<uint32_t>(static_cast<unsigned char>(line[index + 2])) &
                          0x3Fu)
                         << 6) |
                        (static_cast<uint32_t>(static_cast<unsigned char>(line[index + 3])) &
                         0x3Fu);
            length = 4;
        } else if (lead >= 0xE0 && lead <= 0xEF && index + 2 < line.size()) {
            codepoint = ((static_cast<uint32_t>(lead) & 0x0Fu) << 12) |
                        ((static_cast<uint32_t>(static_cast<unsigned char>(line[index + 1])) &
                          0x3Fu)
                         << 6) |
                        (static_cast<uint32_t>(static_cast<unsigned char>(line[index + 2])) &
                         0x3Fu);
            length = 3;
        } else if (lead >= 0xC2 && lead <= 0xDF && index + 1 < line.size()) {
            codepoint = ((static_cast<uint32_t>(lead) & 0x1Fu) << 6) |
                        (static_cast<uint32_t>(static_cast<unsigned char>(line[index + 1])) &
                         0x3Fu);
            length = 2;
        }
        index += length;
        if (codepoint <= 0xFFFFu) {
            state ^= codepoint;
            state *= kHashPrime;
        } else {
            const uint32_t adjusted = codepoint - 0x10000u;
            state ^= 0xD800u + (adjusted >> 10);
            state *= kHashPrime;
            state ^= 0xDC00u + (adjusted & 0x3FFu);
            state *= kHashPrime;
        }
    }
    state ^= 0x0au;
    state *= kHashPrime;
}

template <typename Visitor>
void visit_raw_lines(const rule_core::CategorizedRules& chunk, Visitor&& visit) {
    for (const auto& rule : chunk.block_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.allow_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.rewrite_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.url_block_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.url_allow_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.cosmetic_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.scriptlet_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.removeparam_rules) {
        visit(rule.raw_line);
    }
    for (const auto& rule : chunk.ip_rules) {
        visit(rule.raw_line);
    }
}

uint32_t hash_chunk(uint32_t state, const rule_core::CategorizedRules& chunk) {
    visit_raw_lines(chunk, [&](const std::string& line) { hash_line(state, line); });
    return state;
}

std::string document_hash(std::string_view text, size_t chunk_lines) {
    rule_core::StreamParse stream(std::string(text), chunk_lines);
    uint32_t state = kHashSeed;
    while (auto chunk = stream.next_rules()) {
        state = hash_chunk(state, *chunk);
    }
    return format_hash(state);
}

rule_store::DomainRule to_domain_rule(const rule_core::ParsedRule& rule) {
    rule_store::DomainRule out;
    out.pattern = rule.pattern;
    out.raw_line = rule.raw_line;
    out.important = rule.important;
    out.app_scope = rule.app_scope;
    out.app_inverted = rule.app_inverted;
    out.is_wildcard = rule.is_wildcard;
    if (rule.denyallow.has_value() && !rule.denyallow->empty()) {
        out.denyallow = rule.denyallow;
    }
    out.is_regex = rule.is_regex;
    out.dns_type = rule.dns_type;
    out.group = std::nullopt;
    return out;
}

rule_store::RewriteRule to_rewrite_rule(const rule_core::ParsedRewriteRule& rule) {
    rule_store::RewriteRule out;
    out.pattern = rule.pattern;
    out.target_type = rule.target_type;
    out.target_value = rule.target_value;
    out.raw_line = rule.raw_line;
    return out;
}

rule_store::UrlRule to_url_rule(const rule_core::ParsedUrlRule& rule) {
    rule_store::UrlRule out;
    out.pattern = rule.pattern;
    out.raw_line = rule.raw_line;
    out.is_allow = rule.is_allow;
    out.app_scope = rule.app_scope;
    return out;
}

rule_store::CosmeticRule to_cosmetic_rule(const rule_core::ParsedCosmeticRule& rule) {
    rule_store::CosmeticRule out;
    out.domain = rule.domain;
    out.selector = rule.selector;
    out.raw_line = rule.raw_line;
    out.is_exception = rule.is_exception;
    return out;
}

rule_store::ScriptletRule to_scriptlet_rule(const rule_core::ParsedScriptletRule& rule) {
    rule_store::ScriptletRule out;
    out.domain = rule.domain;
    out.name = rule.name;
    out.args_json = rule.args_json;
    out.raw_line = rule.raw_line;
    out.is_exception = rule.is_exception;
    return out;
}

rule_store::RemoveParamRule to_remove_param_rule(const rule_core::ParsedRemoveParamRule& rule) {
    rule_store::RemoveParamRule out;
    out.pattern = rule.pattern;
    out.param = rule.param;
    out.raw_line = rule.raw_line;
    return out;
}

rule_store::IpRule to_ip_rule(const rule_core::ParsedIpRule& rule) {
    rule_store::IpRule out;
    out.cidr = rule.cidr;
    out.raw_line = rule.raw_line;
    out.is_allow = rule.is_allow;
    return out;
}

rule_store::ImportRules chunk_rules(const rule_core::CategorizedRules& chunk) {
    rule_store::ImportRules rules;
    rules.block.reserve(chunk.block_rules.size());
    for (const auto& rule : chunk.block_rules) {
        rules.block.push_back(to_domain_rule(rule));
    }
    rules.allow.reserve(chunk.allow_rules.size());
    for (const auto& rule : chunk.allow_rules) {
        rules.allow.push_back(to_domain_rule(rule));
    }
    rules.rewrite.reserve(chunk.rewrite_rules.size());
    for (const auto& rule : chunk.rewrite_rules) {
        rules.rewrite.push_back(to_rewrite_rule(rule));
    }
    rules.url_block.reserve(chunk.url_block_rules.size());
    for (const auto& rule : chunk.url_block_rules) {
        rules.url_block.push_back(to_url_rule(rule));
    }
    rules.url_allow.reserve(chunk.url_allow_rules.size());
    for (const auto& rule : chunk.url_allow_rules) {
        rules.url_allow.push_back(to_url_rule(rule));
    }
    rules.cosmetic.reserve(chunk.cosmetic_rules.size());
    for (const auto& rule : chunk.cosmetic_rules) {
        rules.cosmetic.push_back(to_cosmetic_rule(rule));
    }
    rules.scriptlet.reserve(chunk.scriptlet_rules.size());
    for (const auto& rule : chunk.scriptlet_rules) {
        rules.scriptlet.push_back(to_scriptlet_rule(rule));
    }
    rules.remove_param.reserve(chunk.removeparam_rules.size());
    for (const auto& rule : chunk.removeparam_rules) {
        rules.remove_param.push_back(to_remove_param_rule(rule));
    }
    rules.ip.reserve(chunk.ip_rules.size());
    for (const auto& rule : chunk.ip_rules) {
        rules.ip.push_back(to_ip_rule(rule));
    }
    return rules;
}

rule_store::ImportCounts chunk_counts(const rule_core::CategorizedRules& chunk) {
    rule_store::ImportCounts counts;
    counts.duplicate = static_cast<int64_t>(chunk.duplicate_count);
    counts.invalid = static_cast<int64_t>(chunk.invalid_count);
    counts.unsupported = static_cast<int64_t>(chunk.unsupported_count);
    counts.badfiltered = static_cast<int64_t>(chunk.badfiltered_count);
    return counts;
}

void add_count(std::map<std::string, int64_t>& counts, const std::string& key, int64_t value) {
    auto [it, inserted] = counts.emplace(key, 0);
    it->second += value;
}

std::optional<int64_t> execute_step(Transaction& transaction,
                                    const rule_store::PlanStep& step) {
    try {
        Statement statement(transaction.connection(), step.sql);
        statement.bind(step.args);
        const int64_t affected = statement.execute();
        if (step.changes) {
            return affected;
        }
        return std::nullopt;
    } catch (const SqliteError& error) {
        throw ImportError(step.sql + ": " + error.what());
    }
}

void execute_steps(Transaction& transaction, const std::vector<rule_store::PlanStep>& steps) {
    for (const auto& step : steps) {
        execute_step(transaction, step);
    }
}

void sweep_orphans(Transaction& transaction, const std::vector<rule_store::OrphanSpec>& specs) {
    for (const auto& spec : specs) {
        for (;;) {
            std::vector<int64_t> ids;
            try {
                Statement statement(transaction.connection(), spec.select_sql);
                statement.bind({rule_store::SqlArg::integer(spec.select_limit)});
                while (statement.step()) {
                    ids.push_back(statement.column_i64(0));
                }
            } catch (const SqliteError& error) {
                throw ImportError(error.what());
            }
            if (ids.empty()) {
                break;
            }
            std::string placeholders;
            for (size_t i = 0; i < ids.size(); ++i) {
                if (i > 0) {
                    placeholders.push_back(',');
                }
                placeholders.push_back('?');
            }
            const std::string sql = spec.delete_prefix + placeholders + ")";
            try {
                Statement statement(transaction.connection(), sql);
                std::vector<rule_store::SqlArg> args;
                args.reserve(ids.size());
                for (const int64_t id : ids) {
                    args.push_back(rule_store::SqlArg::integer(id));
                }
                statement.bind(args);
                statement.execute();
            } catch (const SqliteError& error) {
                throw ImportError(error.what());
            }
        }
    }
}

struct ImportContext {
    std::string_view staging;
    std::string_view kind;
    bool enabled = true;
    size_t chunk_size = 1000;
    int64_t now = 0;
};

class ImportRun {
  public:
    explicit ImportRun(size_t max_version) : max_version_(max_version) {}

    void consume(Transaction& transaction, const rule_core::CategorizedRules& chunk,
                 const ImportContext& context) {
        hash_state_ = hash_chunk(hash_state_, chunk);
        collect_version(chunk);
        const rule_store::ImportPlan plan = rule_store::build_import_plan(
            chunk_rules(chunk), chunk_counts(chunk), context.staging, context.kind,
            context.enabled, context.chunk_size, context.now);
        for (const auto& batch : plan.batches) {
            int64_t total = 0;
            for (const auto& step : batch.steps) {
                const auto changed = execute_step(transaction, step);
                if (changed.has_value()) {
                    total += *changed;
                }
            }
            add_count(counts_, batch.family, total);
        }
        add_parsed(plan.counts);
    }

    std::string hash() const { return format_hash(hash_state_); }

    json::Value counts_json() const { return map_json(counts_); }
    json::Value parsed_json() const { return map_json(parsed_); }

    const std::vector<std::string>& version_rules() const { return version_rules_; }
    bool version_skipped() const { return version_skipped_; }
    int64_t total_rule_count() const {
        int64_t total = 0;
        for (const auto& [key, value] : counts_) {
            (void)key;
            total += value;
        }
        return total;
    }

  private:
    static json::Value map_json(const std::map<std::string, int64_t>& values) {
        json::Value out = json::Value::object();
        for (const auto& [key, value] : values) {
            out[key] = value;
        }
        return out;
    }

    void add_parsed(const rule_store::ImportCounts& counts) {
        add_count(parsed_, "typeSkipped", counts.type_skipped);
        add_count(parsed_, "cosmetic", counts.cosmetic);
        add_count(parsed_, "duplicate", counts.duplicate);
        add_count(parsed_, "invalid", counts.invalid);
        add_count(parsed_, "unsupported", counts.unsupported);
        add_count(parsed_, "badfiltered", counts.badfiltered);
    }

    void collect_version(const rule_core::CategorizedRules& chunk) {
        if (version_skipped_) {
            return;
        }
        const size_t count = chunk.size();
        if (version_rules_.size() + count <= max_version_) {
            visit_raw_lines(chunk,
                            [&](const std::string& line) { version_rules_.push_back(line); });
        } else {
            version_skipped_ = true;
            version_rules_.clear();
        }
    }

    uint32_t hash_state_ = kHashSeed;
    std::map<std::string, int64_t> counts_;
    std::map<std::string, int64_t> parsed_;
    std::vector<std::string> version_rules_;
    bool version_skipped_ = false;
    size_t max_version_ = 60000;
};

json::Value deleted_answer(const std::string& hash) {
    json::Value answer = json::Value::object();
    answer["unchanged"] = false;
    answer["deleted"] = true;
    answer["hash"] = hash;
    return answer;
}

json::Value finish_answer(json::Value answer, const std::optional<std::string>& result_path) {
    if (!result_path.has_value()) {
        return answer;
    }
    const std::string serialized = json::dump(answer);
    std::string error;
    if (!write_file_bytes(*result_path, serialized, error)) {
        json::Value failed = json::Value::object();
        failed["ok"] = false;
        failed["error"] = "write result failed: " + error;
        return failed;
    }
    json::Value ok = json::Value::object();
    ok["ok"] = true;
    return ok;
}

json::Value run_impl(const json::Value& request) {
    const auto db_path_field = text_field(request, "dbPath");
    if (!db_path_field.has_value()) {
        throw ImportError("missing dbPath");
    }
    const auto document_field = text_field(request, "text");
    if (!document_field.has_value()) {
        throw ImportError("missing text");
    }
    const auto source_field = text_field(request, "source");
    if (!source_field.has_value()) {
        throw ImportError("missing source");
    }
    const auto staging_field = text_field(request, "staging");
    if (!staging_field.has_value()) {
        throw ImportError("missing staging");
    }
    const std::string db_path(*db_path_field);
    const std::string document(*document_field);
    const std::string source(*source_field);
    const std::string staging(*staging_field);
    const std::string kind(text_field(request, "kind").value_or("domain"));
    const bool enabled = flag_field(request, "enabled").value_or(true);
    const int64_t subscription_id = integer_field(request, "subscriptionId").value_or(0);
    int64_t chunk_lines_raw = integer_field(request, "chunkLines").value_or(2048);
    if (chunk_lines_raw < 1) {
        chunk_lines_raw = 1;
    }
    const size_t chunk_lines = static_cast<size_t>(chunk_lines_raw);
    int64_t chunk_size_raw = integer_field(request, "chunkSize").value_or(1000);
    if (chunk_size_raw < 1) {
        chunk_size_raw = 1;
    }
    const size_t chunk_size = static_cast<size_t>(chunk_size_raw);
    const int64_t now = integer_field(request, "nowMs").value_or(0);
    const auto known_hash_field = text_field(request, "knownHash");
    int64_t max_version_raw = integer_field(request, "maxVersionRules").value_or(60000);
    if (max_version_raw < 0) {
        max_version_raw = 0;
    }
    const size_t max_version = static_cast<size_t>(max_version_raw);

    if (known_hash_field.has_value()) {
        const std::string known(*known_hash_field);
        if (document_hash(document, chunk_lines) == known) {
            json::Value answer = json::Value::object();
            answer["unchanged"] = true;
            answer["deleted"] = false;
            answer["hash"] = known;
            answer["counts"] = json::Value::object();
            answer["parsed"] = json::Value::object();
            answer["versionRules"] = json::Value::array();
            answer["versionSkipped"] = false;
            return answer;
        }
    }

    Connection connection = Connection::open_readwrite(db_path);
    connection.busy_timeout(5000);
    connection.set_no_ckpt_on_close(true);
    connection.execute_batch("PRAGMA foreign_keys='ON'");
    Transaction transaction(connection);

    const rule_store::SourcePlan cleanup = rule_store::remove_source_plan(staging);
    execute_steps(transaction, cleanup.steps);
    sweep_orphans(transaction, cleanup.orphans);

    const ImportContext context{staging, kind, enabled, chunk_size, now};
    ImportRun import_run(max_version);
    rule_core::StreamParse stream(document, chunk_lines);
    while (auto chunk = stream.next_rules()) {
        import_run.consume(transaction, *chunk, context);
    }
    const std::string hash = import_run.hash();

    std::optional<int64_t> current_enabled;
    try {
        Statement statement(transaction.connection(),
                            "SELECT enabled FROM subscription WHERE id = ?1");
        statement.bind({rule_store::SqlArg::integer(subscription_id)});
        if (statement.step()) {
            current_enabled = statement.column_i64(0);
        }
    } catch (const SqliteError& error) {
        throw ImportError(std::string("subscription lookup failed: ") + error.what());
    }
    if (!current_enabled.has_value()) {
        return deleted_answer(hash);
    }

    const rule_store::SourcePlan commit =
        rule_store::commit_source_plan(staging, source, *current_enabled != 0);
    execute_steps(transaction, commit.steps);
    sweep_orphans(transaction, commit.orphans);
    if (subscription_id > 0) {
        const int64_t rule_count = import_run.total_rule_count();
        int64_t updated = 0;
        try {
            Statement statement(transaction.connection(), kSubscriptionUpdateSql);
            statement.bind({rule_store::SqlArg::integer(rule_count),
                            rule_store::SqlArg::integer(now),
                            rule_store::SqlArg::text(hash),
                            rule_store::SqlArg::integer(subscription_id)});
            updated = statement.execute();
        } catch (const SqliteError& error) {
            throw ImportError(std::string("subscription update failed: ") + error.what());
        }
        if (updated == 0) {
            return deleted_answer(hash);
        }
    }
    transaction.commit();

    try {
        connection.execute_batch("PRAGMA wal_checkpoint(PASSIVE);");
    } catch (...) {
    }

    json::Value answer = json::Value::object();
    answer["unchanged"] = false;
    answer["deleted"] = false;
    answer["hash"] = hash;
    answer["counts"] = import_run.counts_json();
    answer["parsed"] = import_run.parsed_json();
    json::Value version_rules = json::Value::array();
    for (const auto& line : import_run.version_rules()) {
        version_rules.push_back(line);
    }
    answer["versionRules"] = std::move(version_rules);
    answer["versionSkipped"] = import_run.version_skipped();
    return answer;
}

}  // namespace

json::Value run(const json::Value& request) {
    try {
        return run_impl(request);
    } catch (const SqliteError& error) {
        throw ImportError(error.what());
    }
}

json::Value run_request(std::string_view payload) {
    std::string parse_error;
    auto parsed = parse_serde_json(payload, parse_error);
    if (!parsed.has_value()) {
        json::Value answer = json::Value::object();
        answer["ok"] = false;
        answer["error"] = "bad request: " + parse_error;
        return answer;
    }
    json::Value request = std::move(*parsed);
    std::optional<std::string> result_path;
    if (const auto value = text_field(request, "resultPath"); value.has_value()) {
        result_path = std::string(*value);
    }
    if (const auto document_path = text_field(request, "documentPath");
        document_path.has_value()) {
        std::string error;
        auto content = read_file_to_string(std::string(*document_path), error);
        if (!content.has_value()) {
            json::Value answer = json::Value::object();
            answer["error"] = "read document failed: " + error;
            return finish_answer(std::move(answer), result_path);
        }
        if (!request.is_object()) {
            json::Value answer = json::Value::object();
            answer["ok"] = false;
            answer["error"] = "request is not an object";
            return answer;
        }
        request["text"] = std::move(*content);
    }
    json::Value answer;
    try {
        answer = run(request);
    } catch (const ImportError& error) {
        answer = json::Value::object();
        answer["error"] = error.what();
    }
    return finish_answer(std::move(answer), result_path);
}

}  // namespace diting::rule_import
