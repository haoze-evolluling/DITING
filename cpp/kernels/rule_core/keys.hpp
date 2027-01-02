#pragma once

#include <optional>
#include <string>
#include <string_view>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

std::string rule_key(std::string_view prefix, std::string_view pattern, bool important,
                     std::optional<std::string_view> app_scope, bool app_inverted,
                     std::optional<std::string_view> denyallow, bool is_regex,
                     std::optional<std::string_view> dns_type);
std::string rule_key_of(std::string_view prefix, const ParsedRule& rule);
std::string block_key_of(const ParsedRule& rule);
std::string allow_key_of(const ParsedRule& rule);
std::string rewrite_key_of(const ParsedRewriteRule& rule);
std::string url_key(std::string_view prefix, std::string_view pattern,
                    std::optional<std::string_view> app_scope);
std::string cosmetic_key(std::string_view domain, std::string_view selector, bool is_exception);
std::string scriptlet_key(std::string_view domain, std::string_view name,
                          std::string_view args_json, bool is_exception);
std::string removeparam_key(std::string_view pattern, std::string_view param);
std::string ip_key(std::string_view cidr, bool is_allow);

}  // namespace diting::rule_core
