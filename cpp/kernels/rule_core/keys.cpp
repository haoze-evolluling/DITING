#include "kernels/rule_core/keys.hpp"

namespace diting::rule_core {
namespace {

const char* bool_text(bool value) {
    return value ? "true" : "false";
}

std::optional<std::string_view> as_view(const std::optional<std::string>& value) {
    if (!value.has_value()) {
        return std::nullopt;
    }
    return std::string_view(*value);
}

}  // namespace

std::string rule_key(std::string_view prefix, std::string_view pattern, bool important,
                     std::optional<std::string_view> app_scope, bool app_inverted,
                     std::optional<std::string_view> denyallow, bool is_regex,
                     std::optional<std::string_view> dns_type) {
    std::string base(prefix);
    base += ':';
    base += pattern;
    base += ':';
    base += bool_text(important);
    base += ':';
    base += app_scope.value_or("null");
    base += ':';
    base += bool_text(app_inverted);
    const bool has_extra =
        (denyallow.has_value() && !denyallow->empty()) || is_regex ||
        (dns_type.has_value() && !dns_type->empty());
    if (!has_extra) {
        return base;
    }
    base += ':';
    if (denyallow.has_value()) {
        base += *denyallow;
    }
    base += ':';
    base += bool_text(is_regex);
    base += ':';
    if (dns_type.has_value()) {
        base += *dns_type;
    }
    return base;
}

std::string rule_key_of(std::string_view prefix, const ParsedRule& rule) {
    return rule_key(prefix, rule.pattern, rule.important, as_view(rule.app_scope),
                    rule.app_inverted, as_view(rule.denyallow), rule.is_regex,
                    as_view(rule.dns_type));
}

std::string block_key_of(const ParsedRule& rule) {
    return rule_key_of("block", rule);
}

std::string allow_key_of(const ParsedRule& rule) {
    return rule_key_of("allow", rule);
}

std::string rewrite_key_of(const ParsedRewriteRule& rule) {
    return "rewrite:" + rule.pattern + ":" + rule.target_type + ":" + rule.target_value;
}

std::string url_key(std::string_view prefix, std::string_view pattern,
                    std::optional<std::string_view> app_scope) {
    std::string out(prefix);
    out += ':';
    out += pattern;
    out += ':';
    out += app_scope.value_or("null");
    return out;
}

std::string cosmetic_key(std::string_view domain, std::string_view selector, bool is_exception) {
    std::string out = "cosmetic:";
    out += domain;
    out += ':';
    out += selector;
    out += ':';
    out += bool_text(is_exception);
    return out;
}

std::string scriptlet_key(std::string_view domain, std::string_view name,
                          std::string_view args_json, bool is_exception) {
    std::string out = "scriptlet:";
    out += domain;
    out += ':';
    out += name;
    out += ':';
    out += args_json;
    out += ':';
    out += bool_text(is_exception);
    return out;
}

std::string removeparam_key(std::string_view pattern, std::string_view param) {
    std::string out = "removeparam:";
    out += pattern;
    out += ':';
    out += param;
    return out;
}

std::string ip_key(std::string_view cidr, bool is_allow) {
    std::string out = "ip:";
    out += cidr;
    out += ':';
    out += bool_text(is_allow);
    return out;
}

}  // namespace diting::rule_core
