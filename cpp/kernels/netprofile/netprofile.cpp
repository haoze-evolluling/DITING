#include "kernels/netprofile/netprofile.hpp"

#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::netprofile {
namespace {

std::string text(const json::Value* value, std::string_view field) {
    const auto str = json::as_str(json::member(value, field));
    return str.has_value() ? std::string(*str) : std::string();
}

bool flag(const json::Value* value, std::string_view field) {
    return json::as_bool(json::member(value, field)).value_or(false);
}

std::optional<bool> optional_flag(const json::Value* value, std::string_view field) {
    return json::as_bool(json::member(value, field));
}

std::optional<std::string> optional_text(const json::Value* value, std::string_view field) {
    const auto str = json::as_str(json::member(value, field));
    if (!str.has_value() || str->empty()) {
        return std::nullopt;
    }
    return std::string(*str);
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

bool ascii_case_equal(std::string_view left, std::string_view right) {
    if (left.size() != right.size()) {
        return false;
    }
    for (size_t index = 0; index < left.size(); ++index) {
        unsigned char a = static_cast<unsigned char>(left[index]);
        unsigned char b = static_cast<unsigned char>(right[index]);
        if (a >= 'A' && a <= 'Z') {
            a = static_cast<unsigned char>(a - 'A' + 'a');
        }
        if (b >= 'A' && b <= 'Z') {
            b = static_cast<unsigned char>(b - 'A' + 'a');
        }
        if (a != b) {
            return false;
        }
    }
    return true;
}

bool wildcard_match(std::string_view pattern, std::string_view value) {
    const std::string_view trimmed = unicode::trim(pattern);
    if (trimmed.empty()) {
        return true;
    }
    const bool starts = trimmed.front() == '*';
    const bool ends = trimmed.back() == '*';
    if (starts && ends) {
        if (trimmed.size() <= 2) {
            return true;
        }
        const std::string_view inner = trimmed.substr(1, trimmed.size() - 2);
        return value.find(inner) != std::string_view::npos;
    }
    if (starts) {
        return value.ends_with(trimmed.substr(1));
    }
    if (ends) {
        return value.starts_with(trimmed.substr(0, trimmed.size() - 1));
    }
    return ascii_case_equal(value, trimmed);
}

NetworkMatch decode_match(const json::Value* profile) {
    const json::Value* guard = json::member(profile, "networkMatch");
    NetworkMatch match;
    match.types = text_list(json::member(guard, "types"));
    match.metered = optional_flag(guard, "metered");
    match.roaming = optional_flag(guard, "roaming");
    match.validated = optional_flag(guard, "validated");
    match.ssid = optional_text(guard, "ssid");
    match.bssid = optional_text(guard, "bssid");
    return match;
}

Resolution resolution_of(const Profile& profile, bool matched, std::string reason) {
    Resolution resolution;
    resolution.matched = matched;
    resolution.profile_id = profile.id;
    resolution.name = profile.name;
    resolution.upstream_set = profile.upstream_set;
    resolution.rule_group_states = profile.rule_group_states;
    resolution.feature_toggles = profile.feature_toggles;
    resolution.reason = std::move(reason);
    return resolution;
}

json::Value string_array(const std::vector<std::string>& values) {
    json::Value list = json::Value::array();
    for (const auto& value : values) {
        list.push_back(value);
    }
    return list;
}

}  // namespace

bool NetworkMatch::matches(const NetworkContext& context) const {
    bool type_ok = types.empty();
    if (!type_ok) {
        for (const auto& candidate : types) {
            if (ascii_case_equal(candidate, context.kind)) {
                type_ok = true;
                break;
            }
        }
    }
    if (!type_ok) {
        return false;
    }
    if (metered.has_value() && *metered != context.metered) {
        return false;
    }
    if (roaming.has_value() && *roaming != context.roaming) {
        return false;
    }
    if (validated.has_value() && *validated != context.validated) {
        return false;
    }
    if (ssid.has_value() && !wildcard_match(*ssid, context.ssid)) {
        return false;
    }
    if (bssid.has_value() && !wildcard_match(*bssid, context.bssid)) {
        return false;
    }
    return true;
}

NetworkContext decode_context(const json::Value& request) {
    const json::Value* context = json::member(request, "networkCtx");
    NetworkContext decoded;
    decoded.kind = text(context, "type");
    decoded.metered = flag(context, "metered");
    decoded.roaming = flag(context, "roaming");
    decoded.validated = flag(context, "validated");
    decoded.ssid = text(context, "ssid");
    decoded.bssid = text(context, "bssid");
    return decoded;
}

std::vector<Profile> decode_profiles(const json::Value& request) {
    std::vector<Profile> profiles;
    const json::Value* items = json::member(request, "profiles");
    if (items == nullptr || !items->is_array()) {
        return profiles;
    }
    profiles.reserve(items->size());
    for (const auto& item : *items) {
        const std::string id = text(&item, "id");
        if (id.empty()) {
            continue;
        }
        Profile profile;
        profile.id = id;
        const std::string name = text(&item, "name");
        profile.name = name.empty() ? id : name;
        profile.priority = json::as_i64(json::member(item, "priority")).value_or(100);
        profile.enabled = json::as_bool(json::member(item, "enabled")).value_or(true);
        profile.network_match = decode_match(&item);
        profile.upstream_set = text(&item, "upstreamSet");
        profile.rule_group_states = text_list(json::member(item, "ruleGroupStates"));
        const json::Value* toggles = json::member(item, "featureToggles");
        profile.feature_toggles =
            (toggles != nullptr && toggles->is_object()) ? *toggles : json::Value::object();
        profiles.push_back(std::move(profile));
    }
    return profiles;
}

std::string fallback_id(const json::Value& request) {
    return text(&request, "fallbackId");
}

Resolution resolve(const NetworkContext& context, const std::vector<Profile>& profiles,
                   std::string_view fallback_id_value) {
    const Profile* best = nullptr;
    for (const auto& profile : profiles) {
        if (!profile.enabled) {
            continue;
        }
        if (!profile.network_match.matches(context)) {
            continue;
        }
        if (best == nullptr || profile.priority > best->priority) {
            best = &profile;
        }
    }
    if (best != nullptr) {
        const std::string reason = "匹配档案 " + best->name + " (priority=" +
                                   std::to_string(best->priority) + ")";
        return resolution_of(*best, true, reason);
    }
    if (!fallback_id_value.empty()) {
        for (const auto& profile : profiles) {
            if (profile.enabled && profile.id == fallback_id_value) {
                const std::string reason = "无匹配，使用回退档案 " + profile.name;
                return resolution_of(profile, false, reason);
            }
        }
    }
    return Resolution{};
}

json::Value Resolution::to_json() const {
    json::Value answer = json::Value::object();
    answer["matched"] = matched;
    answer["profileId"] = profile_id;
    answer["name"] = name;
    answer["upstreamSet"] = upstream_set;
    answer["ruleGroupStates"] = string_array(rule_group_states);
    answer["featureToggles"] = feature_toggles;
    answer["reason"] = reason;
    return answer;
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value() || *op != "netprofile.resolve") {
        return std::nullopt;
    }
    const NetworkContext context = decode_context(request);
    const std::vector<Profile> profiles = decode_profiles(request);
    const std::string fallback = fallback_id(request);
    return resolve(context, profiles, fallback).to_json();
}

}  // namespace diting::netprofile
