#include "kernels/backup/groups.hpp"

#include <algorithm>

namespace diting::backup {

const char* group_key(Group group) {
    switch (group) {
        case Group::Providers:
            return "providers";
        case Group::Bootstrap:
            return "bootstrap";
        case Group::Cache:
            return "cache";
        case Group::Outbound:
            return "outbound";
        case Group::Subscriptions:
            return "subscriptions";
        case Group::DomainRules:
            return "domainRules";
        case Group::RewriteDomain:
            return "rewriteDomain";
        case Group::RewriteCname:
            return "rewriteCname";
        case Group::AddressRules:
            return "addressRules";
        case Group::Excluded:
            return "excluded";
        case Group::Blocked:
            return "blocked";
        case Group::Allowlist:
            return "allowlist";
        case Group::HttpInspection:
            return "httpInspection";
        case Group::Appearance:
            return "appearance";
        case Group::System:
            return "system";
    }
    return "";
}

std::optional<Group> group_from_key(std::string_view key) {
    for (const Group group : kOrder) {
        if (std::string_view(group_key(group)) == key) {
            return group;
        }
    }
    return std::nullopt;
}

bool needs_database(Group group) {
    switch (group) {
        case Group::Subscriptions:
        case Group::DomainRules:
        case Group::RewriteDomain:
        case Group::RewriteCname:
        case Group::AddressRules:
            return true;
        default:
            return false;
    }
}

bool is_rewrite(Group group) {
    return group == Group::RewriteDomain || group == Group::RewriteCname;
}

bool target_type_allowed(Group group, std::string_view target_type) {
    if (group == Group::RewriteDomain) {
        return target_type == "IPv4" || target_type == "IPv6";
    }
    if (group == Group::RewriteCname) {
        return target_type == "CNAME";
    }
    return false;
}

std::vector<Group> ordered_keys(const std::vector<std::string>& requested) {
    std::vector<Group> wanted;
    for (const std::string& key : requested) {
        const auto group = group_from_key(key);
        if (!group.has_value()) {
            continue;
        }
        if (std::find(wanted.begin(), wanted.end(), *group) == wanted.end()) {
            wanted.push_back(*group);
        }
    }
    std::vector<Group> ordered;
    for (const Group group : kOrder) {
        if (std::find(wanted.begin(), wanted.end(), group) != wanted.end()) {
            ordered.push_back(group);
        }
    }
    return ordered;
}

json::Value skip_entry(Group group, const char* reason) {
    return json::Value{{"group", group_key(group)}, {"reason", reason}};
}

}  // namespace diting::backup
