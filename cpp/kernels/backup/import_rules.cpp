#include "kernels/backup/import_rules.hpp"

#include <algorithm>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup::import_rules {
namespace {

std::string subscription_kind(const json::Value& value) {
    const auto kind = json::as_str(value::get(value, "kind"));
    if (kind.has_value() && unicode::to_lower(unicode::trim(*kind)) == "hosts") {
        return "hosts";
    }
    return "domain";
}

std::string subscription_source(const json::Value& value) {
    const auto source = json::as_str(value::get(value, "sourceType"));
    if (source.has_value() && *source == "local") {
        return "local";
    }
    return "remote";
}

bool is_false(const json::Value& value) {
    return value::truthy(value, "enabled") == std::optional<bool>(false);
}

std::vector<std::pair<std::string, std::string>> pair_list(const json::Value& items,
                                                           std::string_view left,
                                                           std::string_view right) {
    std::vector<std::pair<std::string, std::string>> out;
    if (!items.is_array()) {
        return out;
    }
    for (const auto& row : items) {
        auto left_text = value::text(row, left);
        if (!left_text.has_value()) {
            continue;
        }
        out.emplace_back(*left_text, value::text(row, right).value_or(""));
    }
    return out;
}

bool contains_pair(const std::vector<std::pair<std::string, std::string>>& pairs,
                   const std::string& left,
                   const std::string& right) {
    return std::any_of(pairs.begin(), pairs.end(), [&](const auto& item) {
        return item.first == left && item.second == right;
    });
}

std::string rule_key(const std::string& pattern, bool important,
                     const std::optional<std::string>& app_scope) {
    std::string key = pattern;
    key.push_back('\0');
    key.push_back(important ? '1' : '0');
    key.push_back('\0');
    if (app_scope.has_value()) {
        key.append(*app_scope);
    }
    return key;
}

bool seen_contains(const std::vector<std::pair<bool, std::string>>& seen,
                   bool allow,
                   const std::string& key) {
    return std::any_of(seen.begin(), seen.end(),
                       [&](const auto& item) { return item.first == allow && item.second == key; });
}

}  // namespace

std::expected<Outcome, const char*> subscriptions(const json::Value& value,
                                                  const json::Value& current,
                                                  int64_t now,
                                                  bool has_database,
                                                  Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("subsNotObject");
    }
    if (!has_database) {
        return std::unexpected("noDbSubs");
    }
    Outcome outcome = Outcome::make(Group::Subscriptions);
    std::vector<std::string> group_names = strings(value::array(current, "groupNames"));
    if (const auto* groups = value::get(value, "groups");
        groups != nullptr && groups->is_array()) {
        for (const auto& item : *groups) {
            if (!item.is_object()) {
                continue;
            }
            const auto name = value::text(item, "name");
            if (!name.has_value()) {
                continue;
            }
            if (unicode::trim(*name).empty()) {
                continue;
            }
            if (std::find(group_names.begin(), group_names.end(), *name) != group_names.end()) {
                outcome.skipped += 1;
                continue;
            }
            const auto* auto_update = value::get(item, "autoUpdateEnabled");
            const bool auto_update_enabled =
                !(auto_update != nullptr && auto_update->is_boolean() &&
                  !auto_update->get<bool>());
            plan.op(json::Value{
                {"op", "subsGroup"},
                {"name", *name},
                {"autoUpdateEnabled", auto_update_enabled},
            });
            group_names.push_back(*name);
            outcome.added += 1;
        }
    }

    if (const auto* templates = value::get(value, "mirrorTemplates");
        templates != nullptr && templates->is_array()) {
        for (const auto& item : *templates) {
            const auto name = text_field(item, "name");
            const auto tmpl = text_field(item, "template");
            if (!name.has_value() || !tmpl.has_value()) {
                continue;
            }
            plan.op(json::Value{
                {"op", "subsMirror"},
                {"name", *name},
                {"template", *tmpl},
                {"addedAt", now},
            });
        }
    }

    std::vector<std::pair<std::string, std::string>> url_kinds =
        pair_list(value::array(current, "urls"), "url", "kind");
    if (const auto* items = value::get(value, "items"); items != nullptr && items->is_array()) {
        for (const auto& item : *items) {
            if (!item.is_object()) {
                outcome.skipped += 1;
                continue;
            }
            const auto url = value::text(item, "url");
            if (!url.has_value() || unicode::trim(*url).empty()) {
                outcome.skipped += 1;
                continue;
            }
            const std::string kind = subscription_kind(item);
            if (contains_pair(url_kinds, *url, kind)) {
                outcome.skipped += 1;
                continue;
            }
            const std::string name = value::text(item, "name").value_or(*url);
            const auto mirror_template = value::text(item, "mirrorTemplate");
            const bool mirror_fallback =
                value::truthy(item, "mirrorFallback") != std::optional<bool>(false);
            const auto group_name = value::text(item, "groupName");
            plan.op(json::Value{
                {"op", "subsItem"},
                {"url", *url},
                {"name", name},
                {"kind", kind},
                {"sourceType", subscription_source(item)},
                {"enabled", !is_false(item)},
                {"mirrorTemplate", mirror_template.has_value()
                                       ? json::Value(*mirror_template)
                                       : json::Value(nullptr)},
                {"mirrorFallback", mirror_fallback},
                {"groupName", group_name.has_value() ? json::Value(*group_name)
                                                     : json::Value(nullptr)},
                {"ruleCount", 0},
                {"lastUpdated", 0},
                {"addedAt", now},
            });
            url_kinds.emplace_back(*url, kind);
            outcome.added += 1;
        }
    }
    return outcome;
}

std::expected<Outcome, const char*> domain_rules(const json::Value& value,
                                                 const json::Value& current,
                                                 int64_t now,
                                                 bool has_database,
                                                 Plan& plan) {
    if (!value.is_array()) {
        return std::unexpected("rulesNotArray");
    }
    if (!has_database) {
        return std::unexpected("noDbRules");
    }
    std::vector<std::pair<bool, std::string>> seen;
    const std::pair<const char*, bool> tables[] = {{"block", false}, {"allow", true}};
    for (const auto& [key, allow] : tables) {
        const json::Value rows = value::array(current, key);
        for (const auto& row : rows) {
            const std::string pattern = value::text(row, "pattern").value_or("");
            const bool important = value::truthy(row, "important").value_or(false);
            const auto scope = text_field(row, "appScope");
            seen.emplace_back(allow, rule_key(pattern, important, scope));
        }
    }

    Outcome outcome = Outcome::make(Group::DomainRules);
    for (const auto& item : value) {
        if (!item.is_object()) {
            outcome.skipped += 1;
            continue;
        }
        const auto pattern = text_field(item, "pattern");
        if (!pattern.has_value()) {
            outcome.skipped += 1;
            continue;
        }
        const auto kind = json::as_str(value::get(item, "kind"));
        const bool allow = kind.has_value() && *kind == "allow";
        const bool important = value::truthy(item, "important").value_or(false);
        const auto app_scope = text_field(item, "appScope");
        const std::string key = rule_key(*pattern, important, app_scope);
        if (seen_contains(seen, allow, key)) {
            outcome.skipped += 1;
            continue;
        }
        seen.emplace_back(allow, key);
        const std::string raw_line = text_field(item, "rawLine").value_or(*pattern);
        const auto group_name = text_field(item, "group");
        const bool app_inverted = value::truthy(item, "appInverted").value_or(false);
        const bool wildcard = pattern->find('*') != std::string::npos;
        plan.op(json::Value{
            {"op", "ruleInsert"},
            {"table", allow ? "allow_rule" : "block_rule"},
            {"row",
             json::Value{
                 {"pattern", *pattern},
                 {"rawLine", raw_line},
                 {"addedAt", now},
                 {"enabled", is_false(item) ? 0 : 1},
                 {"groupName", group_name.has_value() ? json::Value(*group_name)
                                                      : json::Value(nullptr)},
                 {"important", important ? 1 : 0},
                 {"appScope", app_scope.has_value() ? json::Value(*app_scope)
                                                    : json::Value(nullptr)},
                 {"appInverted", app_inverted ? 1 : 0},
                 {"isWildcard", wildcard ? 1 : 0},
                 {"denyallow", nullptr},
                 {"isRegex", 0},
                 {"dnsType", nullptr},
             }},
        });
        outcome.added += 1;
    }
    return outcome;
}

std::expected<Outcome, const char*> rewrite(Group group,
                                            const json::Value& value,
                                            const json::Value& current,
                                            int64_t now,
                                            bool has_database,
                                            Plan& plan) {
    if (!value.is_array()) {
        return std::unexpected("rewriteNotArray");
    }
    if (!has_database) {
        return std::unexpected("noDbRewrite");
    }
    std::vector<json::Value> rows;
    const json::Value current_rows = value::array(current, "rows");
    rows.assign(current_rows.begin(), current_rows.end());
    Outcome outcome = Outcome::make(group);

    for (const auto& item : value) {
        if (!item.is_object()) {
            outcome.skipped += 1;
            continue;
        }
        const auto pattern = text_field(item, "pattern");
        const auto target_type = value::text(item, "targetType");
        const auto target_value = value::text(item, "targetValue");
        if (!pattern.has_value() || !target_type.has_value() || !target_value.has_value()) {
            outcome.skipped += 1;
            continue;
        }
        if (!target_type_allowed(group, *target_type)) {
            outcome.skipped += 1;
            continue;
        }
        const std::string raw_line =
            text_field(item, "rawLine").value_or(*pattern + " " + *target_value);
        size_t existing_index = rows.size();
        for (size_t i = 0; i < rows.size(); ++i) {
            const auto row_pattern = value::text(rows[i], "pattern");
            const auto row_type = value::text(rows[i], "targetType");
            if (row_pattern.has_value() && *row_pattern == *pattern && row_type.has_value() &&
                *row_type == *target_type) {
                existing_index = i;
                break;
            }
        }
        if (existing_index == rows.size()) {
            plan.op(json::Value{
                {"op", "rewriteInsert"},
                {"row",
                 json::Value{
                     {"pattern", *pattern},
                     {"targetType", *target_type},
                     {"targetValue", *target_value},
                     {"rawLine", raw_line},
                     {"addedAt", now},
                     {"enabled", is_false(item) ? 0 : 1},
                 }},
            });
            rows.push_back(json::Value{
                {"id", 0},
                {"pattern", *pattern},
                {"targetType", *target_type},
                {"targetValue", *target_value},
            });
            outcome.added += 1;
        } else {
            const auto existing_value = value::text(rows[existing_index], "targetValue");
            if (existing_value.has_value() && *existing_value == *target_value) {
                outcome.skipped += 1;
                continue;
            }
            plan.op(json::Value{
                {"op", "rewriteUpdate"},
                {"id", value::integer(rows[existing_index], "id").value_or(0)},
                {"targetValue", *target_value},
                {"rawLine", raw_line},
            });
            rows[existing_index]["targetValue"] = *target_value;
            outcome.updated += 1;
        }
    }
    return outcome;
}

std::expected<Outcome, const char*> address_rules(const json::Value& value,
                                                  const json::Value& current,
                                                  int64_t now,
                                                  bool has_database,
                                                  Plan& plan) {
    if (!value.is_array()) {
        return std::unexpected("addressNotArray");
    }
    if (!has_database) {
        return std::unexpected("noDbAddress");
    }
    std::vector<std::pair<std::string, std::string>> seen =
        pair_list(value::array(current, "rows"), "pattern", "kind");
    Outcome outcome = Outcome::make(Group::AddressRules);
    for (const auto& item : value) {
        if (!item.is_object()) {
            outcome.skipped += 1;
            continue;
        }
        const auto pattern = text_field(item, "pattern");
        const auto kind = value::text(item, "kind");
        if (!pattern.has_value() || !kind.has_value()) {
            outcome.skipped += 1;
            continue;
        }
        if (kind->empty()) {
            outcome.skipped += 1;
            continue;
        }
        if (contains_pair(seen, *pattern, *kind)) {
            outcome.skipped += 1;
            continue;
        }
        const std::string raw_line = text_field(item, "rawLine").value_or(*pattern);
        plan.op(json::Value{
            {"op", "addressInsert"},
            {"row",
             json::Value{
                 {"pattern", *pattern},
                 {"kind", *kind},
                 {"rawLine", raw_line},
                 {"addedAt", now},
                 {"enabled", is_false(item) ? 0 : 1},
             }},
        });
        seen.emplace_back(*pattern, *kind);
        outcome.added += 1;
    }
    return outcome;
}

}  // namespace diting::backup::import_rules
