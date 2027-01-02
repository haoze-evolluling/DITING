#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::netprofile {

struct NetworkContext {
    std::string kind;
    bool metered = false;
    bool roaming = false;
    bool validated = false;
    std::string ssid;
    std::string bssid;
};

struct NetworkMatch {
    std::vector<std::string> types;
    std::optional<bool> metered;
    std::optional<bool> roaming;
    std::optional<bool> validated;
    std::optional<std::string> ssid;
    std::optional<std::string> bssid;

    bool matches(const NetworkContext& context) const;
};

struct Profile {
    std::string id;
    std::string name;
    int64_t priority = 0;
    bool enabled = false;
    NetworkMatch network_match;
    std::string upstream_set;
    std::vector<std::string> rule_group_states;
    json::Value feature_toggles;
};

struct Resolution {
    bool matched = false;
    std::string profile_id;
    std::string name;
    std::string upstream_set;
    std::vector<std::string> rule_group_states;
    json::Value feature_toggles = json::Value::object();
    std::string reason = "no profile matched";

    json::Value to_json() const;
};

NetworkContext decode_context(const json::Value& request);
std::vector<Profile> decode_profiles(const json::Value& request);
std::string fallback_id(const json::Value& request);
Resolution resolve(const NetworkContext& context, const std::vector<Profile>& profiles,
                   std::string_view fallback_id);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::netprofile
