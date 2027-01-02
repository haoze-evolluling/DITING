#pragma once

#include <cstddef>
#include <optional>
#include <string>
#include <string_view>
#include <utility>

namespace diting::rule_core::domain {

inline constexpr const char* kSinkholeAddresses[] = {"0", "0.0.0.0", "127.0.0.1", "::", "::1"};
inline constexpr const char* kValidDnsTypes[] = {
    "A",   "AAAA", "CNAME", "HTTPS", "SVCB", "TXT", "MX",   "PTR",
    "SRV", "SOA",  "NS",    "ANY",   "CAA",  "DS",  "DNSKEY"};

size_t utf16_len(std::string_view value);
bool looks_like_literal_ip(std::string_view value);
std::optional<std::string> parse_numeric_address_safe(std::string_view value);
std::optional<std::string> normalize_domain(std::string_view value);
std::optional<std::pair<std::string, bool>> normalize_domain_pattern(std::string_view value);
std::optional<std::string> normalize_wildcard_domain(std::string_view value);
bool is_sinkhole(std::string_view value);
bool is_valid_dns_type(std::string_view value);
bool is_web_only_modifier(std::string_view lower);
bool is_content_type_web_token(std::string_view lower);

}  // namespace diting::rule_core::domain
