#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::backup {

enum class Group : uint8_t {
    Providers,
    Bootstrap,
    Cache,
    Outbound,
    Subscriptions,
    DomainRules,
    RewriteDomain,
    RewriteCname,
    AddressRules,
    Excluded,
    Blocked,
    Allowlist,
    HttpInspection,
    Appearance,
    System,
};

inline constexpr Group kOrder[15] = {
    Group::Providers,
    Group::Bootstrap,
    Group::Cache,
    Group::Outbound,
    Group::Subscriptions,
    Group::DomainRules,
    Group::RewriteDomain,
    Group::RewriteCname,
    Group::AddressRules,
    Group::Excluded,
    Group::Blocked,
    Group::Allowlist,
    Group::HttpInspection,
    Group::Appearance,
    Group::System,
};

const char* group_key(Group group);
std::optional<Group> group_from_key(std::string_view key);
bool needs_database(Group group);
bool is_rewrite(Group group);
bool target_type_allowed(Group group, std::string_view target_type);
std::vector<Group> ordered_keys(const std::vector<std::string>& requested);
json::Value skip_entry(Group group, const char* reason);

}  // namespace diting::backup
