#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"

namespace diting::rule_store {

enum class TargetType { Ipv4, Ipv6, Cname };
std::string_view target_type_name(TargetType type);
TargetType rewrite_target_type(const std::optional<std::string>& target);

std::pair<std::string_view, std::string_view> tables(std::string_view kind);

struct Predicate {
    std::string where;
    std::vector<json::Value> args;
};
Predicate predicate(std::string_view name, std::string_view package);
std::string domain_identity_sql(std::string_view left, std::string_view right);

enum class Flavor { Global, Scoped, FullBlock };
Flavor parse_flavor(std::string_view value);

struct IdentityResult {
    std::string_view table;
    std::string_view source_table;
    TargetType target_type;
    std::string where;
    std::vector<json::Value> args;
    json::Value row;
};
IdentityResult identity(std::string_view kind, Flavor flavor, const json::Value& rule,
                        std::optional<std::string_view> package, int64_t now);

}  // namespace diting::rule_store
