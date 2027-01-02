#pragma once

#include <cstdint>
#include <map>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"

namespace diting::rule_store {

using SubscriptionMap = std::map<int64_t, std::string>;

SubscriptionMap subscriptions(const json::Value& value);
json::Value rule_from_split(std::string_view kind, const json::Value& row,
                            const std::vector<std::pair<std::string, bool>>& sources,
                            const SubscriptionMap& subscriptions);
json::Value rule_from_joined(std::string_view kind, const json::Value& joined,
                             const SubscriptionMap& subscriptions);
json::Value rule_from_sources(std::string_view kind, const json::Value& rules,
                              const json::Value& sources, const SubscriptionMap& subscriptions);

}  // namespace diting::rule_store
