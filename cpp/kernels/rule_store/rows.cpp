#include "kernels/rule_store/rows.hpp"

#include <algorithm>
#include <charconv>
#include <limits>
#include <optional>

#include "common/unicode.hpp"
#include "kernels/rule_store/probe.hpp"

namespace diting::rule_store {
namespace {

std::optional<int64_t> parse_i64(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    bool negative = false;
    if (text[0] == '+' || text[0] == '-') {
        negative = text[0] == '-';
        index = 1;
    }
    if (index >= text.size()) {
        return std::nullopt;
    }
    uint64_t value = 0;
    const uint64_t limit =
        negative ? static_cast<uint64_t>(std::numeric_limits<int64_t>::max()) + 1
                 : static_cast<uint64_t>(std::numeric_limits<int64_t>::max());
    for (; index < text.size(); ++index) {
        const char ch = text[index];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        const uint64_t digit = static_cast<uint64_t>(ch - '0');
        if (value > (limit - digit) / 10) {
            return std::nullopt;
        }
        value = value * 10 + digit;
    }
    if (negative) {
        if (value == limit) {
            return std::numeric_limits<int64_t>::min();
        }
        return -static_cast<int64_t>(value);
    }
    return static_cast<int64_t>(value);
}

std::optional<int64_t> subscription_id_of(std::string_view source) {
    std::string_view rest;
    if (source.starts_with("sub_")) {
        rest = source.substr(4);
    } else if (source.starts_with("staging_sub_")) {
        rest = source.substr(12);
    } else {
        return std::nullopt;
    }
    return parse_i64(rest);
}

std::string_view origin_of(const std::vector<std::pair<std::string, bool>>& sources) {
    for (const auto& [source, enabled] : sources) {
        (void)enabled;
        if (source == "preset") {
            return "preset";
        }
    }
    for (const auto& [source, enabled] : sources) {
        (void)enabled;
        if (subscription_id_of(source).has_value()) {
            return "subscription";
        }
    }
    return "user";
}

std::optional<std::string> subscription_name_of(
    const std::vector<std::pair<std::string, bool>>& sources,
    const SubscriptionMap& subscriptions) {
    for (const auto& [source, enabled] : sources) {
        (void)enabled;
        const auto id = subscription_id_of(source);
        if (!id.has_value()) {
            continue;
        }
        const auto found = subscriptions.find(*id);
        if (found != subscriptions.end()) {
            return found->second;
        }
    }
    return std::nullopt;
}

std::optional<std::string> trim_text(std::optional<std::string> value) {
    if (!value.has_value()) {
        return std::nullopt;
    }
    return std::string(unicode::trim(*value));
}

}  // namespace

SubscriptionMap subscriptions(const json::Value& value) {
    SubscriptionMap names;
    const json::Value* rows = list(value, "subscriptions");
    if (rows == nullptr) {
        return names;
    }
    for (const auto& row : *rows) {
        const auto id = integer(row, "id");
        const auto name = text(row, "name");
        if (!id.has_value() || !name.has_value()) {
            continue;
        }
        names[*id] = *name;
    }
    return names;
}

json::Value rule_from_split(std::string_view kind, const json::Value& row,
                            const std::vector<std::pair<std::string, bool>>& sources,
                            const SubscriptionMap& subscriptions) {
    const bool source_enabled =
        sources.empty() ||
        std::any_of(sources.begin(), sources.end(),
                    [](const auto& entry) { return entry.second; });
    const auto scope_text = trim_text(text(row, "appScope"));
    json::Value app_scope = nullptr;
    if (scope_text.has_value() && !scope_text->empty()) {
        app_scope = *scope_text;
    }
    const bool rewrite = kind == "rewrite";
    json::Value id = std::string();
    if (const json::Value* field = get(row, "id"); field != nullptr) {
        if (field->is_string()) {
            id = field->get_ref<const std::string&>();
        } else if (field->is_number()) {
            id = json::dump(*field);
        }
    }
    json::Value group = nullptr;
    if (const auto group_text = text(row, "groupName"); group_text.has_value()) {
        group = *group_text;
    }
    json::Value subscription_name = nullptr;
    if (const auto name = subscription_name_of(sources, subscriptions); name.has_value()) {
        subscription_name = *name;
    }
    json::Value target = nullptr;
    if (rewrite) {
        if (const auto target_text = text(row, "targetValue"); target_text.has_value()) {
            target = *target_text;
        }
    }
    json::Value result = json::Value::object();
    result["id"] = id;
    result["pattern"] = text(row, "pattern").value_or(std::string());
    result["enabled"] = flag(row, "enabled").value_or(false) && source_enabled;
    result["important"] = !rewrite && flag(row, "important").value_or(false);
    result["group"] = group;
    result["subscriptionName"] = subscription_name;
    result["target"] = target;
    result["appScope"] = app_scope;
    result["appInverted"] = !rewrite && flag(row, "appInverted").value_or(false);
    result["source"] = std::string(origin_of(sources));
    return result;
}

json::Value rule_from_joined(std::string_view kind, const json::Value& joined,
                             const SubscriptionMap& subscriptions) {
    json::Value rules = json::Value::array();
    if (!joined.is_array()) {
        return rules;
    }
    const size_t total = joined.size();
    size_t index = 0;
    while (index < total) {
        const json::Value& row = joined[index];
        const auto id = integer(row, "id");
        std::vector<std::pair<std::string, bool>> sources;
        while (index < total) {
            const json::Value& current = joined[index];
            if (integer(current, "id") != id) {
                break;
            }
            if (const auto source = text(current, "sourceName"); source.has_value()) {
                sources.emplace_back(*source, flag(current, "sourceEnabled") == std::optional<bool>(true));
            }
            ++index;
        }
        rules.push_back(rule_from_split(kind, row, sources, subscriptions));
    }
    return rules;
}

json::Value rule_from_sources(std::string_view kind, const json::Value& rules,
                              const json::Value& sources, const SubscriptionMap& subscriptions) {
    std::map<int64_t, std::vector<std::pair<std::string, bool>>> by_rule;
    if (sources.is_array()) {
        for (const auto& row : sources) {
            const auto rule_id = integer(row, "ruleId");
            const auto source = text(row, "source");
            if (!rule_id.has_value() || !source.has_value()) {
                continue;
            }
            by_rule[*rule_id].emplace_back(
                *source, flag(row, "enabled") == std::optional<bool>(true));
        }
    }
    json::Value result = json::Value::array();
    if (!rules.is_array()) {
        return result;
    }
    for (const auto& row : rules) {
        const int64_t rule_id = integer(row, "id").value_or(0);
        const auto found = by_rule.find(rule_id);
        const std::vector<std::pair<std::string, bool>> empty;
        const auto& rule_sources = found == by_rule.end() ? empty : found->second;
        result.push_back(rule_from_split(kind, row, rule_sources, subscriptions));
    }
    return result;
}

}  // namespace diting::rule_store
