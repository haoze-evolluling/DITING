#include "kernels/rule_version/rule_version.hpp"

#include <algorithm>
#include <optional>
#include <string>
#include <string_view>
#include <unordered_set>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::rule_version {
namespace {

std::vector<std::string> unique_rules(const std::vector<std::string>& list) {
    std::unordered_set<std::string> seen;
    std::vector<std::string> out;
    out.reserve(list.size());
    for (const auto& item : list) {
        const std::string_view trimmed = unicode::trim(item);
        if (trimmed.empty()) {
            continue;
        }
        std::string value(trimmed);
        if (seen.insert(value).second) {
            out.push_back(std::move(value));
        }
    }
    return out;
}

std::vector<std::string> text_list(const json::Value* value) {
    std::vector<std::string> items;
    if (value == nullptr || !value->is_array()) {
        return items;
    }
    items.reserve(value->size());
    for (const auto& item : *value) {
        if (item.is_string()) {
            items.push_back(item.get<std::string>());
        }
    }
    return items;
}

std::vector<VersionEntry> decode_versions(const json::Value* value) {
    std::vector<VersionEntry> entries;
    if (value == nullptr || !value->is_array()) {
        return entries;
    }
    for (const auto& item : *value) {
        if (!item.is_object()) {
            continue;
        }
        const auto hash = json::as_str(json::member(item, "hash"));
        if (!hash.has_value()) {
            continue;
        }
        VersionEntry entry;
        entry.hash = std::string(*hash);
        entry.rule_count = json::as_i64(json::member(item, "ruleCount")).value_or(0);
        entry.created_at = json::as_i64(json::member(item, "createdAt")).value_or(0);
        entries.push_back(std::move(entry));
    }
    return entries;
}

json::Value encode_versions(const std::vector<VersionEntry>& entries) {
    json::Value list = json::Value::array();
    for (const auto& entry : entries) {
        json::Value item = json::Value::object();
        item["hash"] = entry.hash;
        item["ruleCount"] = entry.rule_count;
        item["createdAt"] = entry.created_at;
        list.push_back(std::move(item));
    }
    return list;
}

json::Value string_array(const std::vector<std::string>& values) {
    json::Value list = json::Value::array();
    for (const auto& value : values) {
        list.push_back(value);
    }
    return list;
}

}  // namespace

RuleDiff diff(const std::vector<std::string>& old_rules,
              const std::vector<std::string>& new_rules) {
    const std::vector<std::string> old_unique = unique_rules(old_rules);
    const std::vector<std::string> new_unique = unique_rules(new_rules);
    const std::unordered_set<std::string> old_set(old_unique.begin(), old_unique.end());
    const std::unordered_set<std::string> new_set(new_unique.begin(), new_unique.end());

    std::vector<std::string> added_all;
    for (const auto& rule : new_unique) {
        if (old_set.find(rule) == old_set.end()) {
            added_all.push_back(rule);
        }
    }
    std::vector<std::string> removed_all;
    for (const auto& rule : old_unique) {
        if (new_set.find(rule) == new_set.end()) {
            removed_all.push_back(rule);
        }
    }
    RuleDiff result;
    const size_t added_sample = std::min(kSampleLimit, added_all.size());
    const size_t removed_sample = std::min(kSampleLimit, removed_all.size());
    result.added.assign(added_all.begin(), added_all.begin() + added_sample);
    result.removed.assign(removed_all.begin(), removed_all.begin() + removed_sample);
    result.added_count = static_cast<int64_t>(added_all.size());
    result.removed_count = static_cast<int64_t>(removed_all.size());
    result.unchanged_count =
        static_cast<int64_t>(new_unique.size() - added_all.size());
    result.delta = static_cast<int64_t>(new_unique.size()) -
                   static_cast<int64_t>(old_unique.size());
    return result;
}

std::vector<VersionEntry> record(const std::vector<VersionEntry>& existing,
                                 std::string_view hash, int64_t rule_count,
                                 int64_t created_at, std::optional<size_t> max) {
    size_t limit = kDefaultMaxVersions;
    if (max.has_value() && *max != 0) {
        limit = std::min(*max, kMaxVersionsLimit);
    }
    if (!existing.empty() && existing.front().hash == hash) {
        return existing;
    }
    std::vector<VersionEntry> result;
    result.reserve(existing.size() + 1);
    result.push_back(VersionEntry{std::string(hash), rule_count, created_at});
    for (const auto& entry : existing) {
        if (entry.hash == hash) {
            continue;
        }
        result.push_back(entry);
        if (result.size() >= limit) {
            break;
        }
    }
    if (result.size() > limit) {
        result.resize(limit);
    }
    return result;
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "ruleversion.diff") {
        const auto old_rules = text_list(json::member(request, "old"));
        const auto new_rules = text_list(json::member(request, "new"));
        const RuleDiff result = diff(old_rules, new_rules);
        json::Value answer = json::Value::object();
        answer["added"] = string_array(result.added);
        answer["removed"] = string_array(result.removed);
        answer["addedCount"] = result.added_count;
        answer["removedCount"] = result.removed_count;
        answer["unchangedCount"] = result.unchanged_count;
        answer["delta"] = result.delta;
        return answer;
    }
    if (*op == "ruleversion.record") {
        const auto existing = decode_versions(json::member(request, "versions"));
        const auto hash = json::as_str(json::member(request, "hash"));
        if (!hash.has_value()) {
            return std::nullopt;
        }
        const int64_t rule_count =
            json::as_i64(json::member(request, "ruleCount")).value_or(0);
        const int64_t created_at =
            json::as_i64(json::member(request, "createdAt")).value_or(0);
        const auto max_value = json::as_u64(json::member(request, "max"));
        const std::optional<size_t> max =
            max_value.has_value()
                ? std::optional<size_t>(static_cast<size_t>(*max_value))
                : std::nullopt;
        const auto next = record(existing, *hash, rule_count, created_at, max);
        json::Value answer = json::Value::object();
        answer["versions"] = encode_versions(next);
        return answer;
    }
    return std::nullopt;
}

}  // namespace diting::rule_version
