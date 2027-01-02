#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <unordered_set>
#include <vector>

namespace diting::rule_core {

inline constexpr const char* kRewriteIpv4 = "IPv4";
inline constexpr const char* kRewriteIpv6 = "IPv6";
inline constexpr const char* kRewriteCname = "CNAME";

struct ParsedRule {
    std::string pattern;
    std::string raw_line;
    bool important = false;
    std::optional<std::string> app_scope;
    bool app_inverted = false;
    bool is_wildcard = false;
    std::optional<std::string> denyallow;
    bool is_regex = false;
    std::optional<std::string> dns_type;

    ParsedRule() = default;
    ParsedRule(std::string pattern_value, std::string raw_line_value)
        : pattern(std::move(pattern_value)), raw_line(std::move(raw_line_value)) {}
};

struct ParsedRewriteRule {
    std::string pattern;
    std::string target_type;
    std::string target_value;
    std::string raw_line;
};

struct ParsedUrlRule {
    std::string pattern;
    std::string raw_line;
    bool is_allow = false;
    std::optional<std::string> app_scope;
    bool important = false;
};

struct ParsedCosmeticRule {
    std::string domain;
    std::string selector;
    std::string raw_line;
    bool is_exception = false;
};

struct ParsedScriptletRule {
    std::string domain;
    std::string name;
    std::string args_json;
    std::string raw_line;
    bool is_exception = false;
};

struct ParsedRemoveParamRule {
    std::string pattern;
    std::string param;
    std::string raw_line;
};

struct ParsedIpRule {
    std::string cidr;
    std::string raw_line;
    bool is_allow = false;
};

struct CategorizedLine {
    std::vector<ParsedRule> block_rules;
    std::vector<ParsedRule> allow_rules;
    std::vector<ParsedRewriteRule> rewrite_rules;
    std::vector<ParsedUrlRule> url_block_rules;
    std::vector<ParsedUrlRule> url_allow_rules;
    std::vector<ParsedCosmeticRule> cosmetic_rules;
    std::vector<ParsedScriptletRule> scriptlet_rules;
    std::vector<ParsedRemoveParamRule> removeparam_rules;
    std::vector<ParsedIpRule> ip_rules;
    std::unordered_set<std::string> badfilter_keys;
    uint32_t invalid_count = 0;
    uint32_t unsupported_count = 0;
    uint32_t ignored_count = 0;

    static CategorizedLine invalid();
    static CategorizedLine invalid_n(uint32_t count);
    static CategorizedLine unsupported();
    static CategorizedLine ignored();
    static CategorizedLine badfiltered(std::string key);
    bool is_empty() const;
};

struct CategorizedRules {
    std::vector<ParsedRule> block_rules;
    std::vector<ParsedRule> allow_rules;
    std::vector<ParsedRewriteRule> rewrite_rules;
    std::vector<ParsedUrlRule> url_block_rules;
    std::vector<ParsedUrlRule> url_allow_rules;
    std::vector<ParsedCosmeticRule> cosmetic_rules;
    std::vector<ParsedScriptletRule> scriptlet_rules;
    std::vector<ParsedRemoveParamRule> removeparam_rules;
    std::vector<ParsedIpRule> ip_rules;
    uint32_t duplicate_count = 0;
    uint32_t invalid_count = 0;
    uint32_t unsupported_count = 0;
    uint32_t ignored_count = 0;
    uint32_t badfiltered_count = 0;
    uint32_t total_lines = 0;

    size_t size() const;
    bool is_empty() const;
};

}  // namespace diting::rule_core
