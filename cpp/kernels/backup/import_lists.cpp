#include "kernels/backup/import_lists.hpp"

#include <algorithm>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup::import_lists {
namespace {

json::Value string_array(const std::vector<std::string>& items) {
    json::Value out = json::Value::array();
    for (const std::string& item : items) {
        out.push_back(item);
    }
    return out;
}

const json::Value& field_or_null(const json::Value& value, std::string_view key,
                                 const json::Value& null_value) {
    const auto* item = value::get(value, key);
    return item == nullptr ? null_value : *item;
}

}  // namespace

Outcome excluded(const json::Value& value, const json::Value& current, Plan& plan) {
    const std::vector<std::string> incoming = string_set(value);
    if (incoming.empty()) {
        Outcome outcome = Outcome::make(Group::Excluded);
        outcome.skipped = 1;
        return outcome;
    }
    const json::Value null_value(nullptr);
    const std::vector<std::string> local =
        string_set(field_or_null(current, "packages", null_value));
    const std::vector<std::string> merged = union_strings(local, incoming);
    const size_t added = merged.size() - local.size();
    plan.write("excluded.packages", string_array(merged));
    Outcome outcome = Outcome::make(Group::Excluded);
    outcome.added = added;
    outcome.skipped = incoming.size() - added;
    return outcome;
}

std::expected<Outcome, const char*> blocked(const json::Value& value,
                                           const json::Value& current,
                                           Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("blockedNotObject");
    }
    const json::Value null_value(nullptr);
    const std::vector<std::string> incoming =
        string_set(field_or_null(value, "packages", null_value));
    const std::vector<std::string> local =
        string_set(field_or_null(current, "packages", null_value));
    const std::vector<std::string> merged = union_strings(local, incoming);
    const size_t added = merged.size() - local.size();
    plan.write("blocked.packages", string_array(merged));
    const bool enabled = value::boolean(current, "enabled").value_or(false) ||
                         value::boolean(value, "enabled").value_or(false);
    plan.write("blocked.enabled", enabled);
    Outcome outcome = Outcome::make(Group::Blocked);
    outcome.added = added;
    outcome.skipped = incoming.size() - added;
    return outcome;
}

std::expected<Outcome, const char*> allowlist(const json::Value& value,
                                             const json::Value& current,
                                             Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("appRulesNotObject");
    }
    std::vector<std::pair<std::string, std::vector<std::string>>> merged;
    if (const auto* local = value::get(current, "rules");
        local != nullptr && local->is_object()) {
        for (auto it = local->begin(); it != local->end(); ++it) {
            merged.emplace_back(it.key(), string_set(it.value()));
        }
    }

    uint64_t added = 0;
    if (const auto* rules = value::get(value, "rules"); rules != nullptr && rules->is_object()) {
        for (auto it = rules->begin(); it != rules->end(); ++it) {
            const std::string& package = it.key();
            if (unicode::trim(package).empty()) {
                continue;
            }
            const std::vector<std::string> incoming = string_set(it.value());
            if (incoming.empty()) {
                continue;
            }
            bool found = false;
            for (auto& entry : merged) {
                if (entry.first == package) {
                    const size_t before = entry.second.size();
                    entry.second = union_strings(entry.second, incoming);
                    added += entry.second.size() - before;
                    found = true;
                    break;
                }
            }
            if (!found) {
                added += incoming.size();
                merged.emplace_back(package, incoming);
            }
        }
    }

    std::sort(merged.begin(), merged.end(),
              [](const auto& left, const auto& right) { return left.first < right.first; });
    json::Value record = json::Value::object();
    for (const auto& [package, domains] : merged) {
        record[package] = string_array(domains);
    }
    plan.write("allowlist.rules", std::move(record));
    const bool enabled = value::boolean(current, "enabled").value_or(false) ||
                         value::boolean(value, "enabled").value_or(false);
    plan.write("allowlist.enabled", enabled);
    Outcome outcome = Outcome::make(Group::Allowlist);
    outcome.added = added;
    outcome.skipped = added == 0 ? 1 : 0;
    return outcome;
}

std::expected<Outcome, const char*> http_inspection(const json::Value& value,
                                                    const json::Value& current,
                                                    Plan& plan) {
    if (!value.is_object()) {
        return std::unexpected("inspectionNotObject");
    }
    const json::Value null_value(nullptr);
    const std::vector<std::string> incoming =
        string_set(field_or_null(value, "packages", null_value));
    const std::vector<std::string> local =
        string_set(field_or_null(current, "packages", null_value));
    const std::vector<std::string> merged = union_strings(local, incoming);
    const size_t added = merged.size() - local.size();
    plan.write("httpInspection.packages", string_array(merged));
    if (const auto http3 = value::boolean(value, "http3Enabled"); http3.has_value()) {
        plan.write("httpInspection.http3", *http3);
    }
    Outcome outcome = Outcome::make(Group::HttpInspection);
    outcome.added = added;
    outcome.skipped = incoming.size() - added;
    return outcome;
}

}  // namespace diting::backup::import_lists
