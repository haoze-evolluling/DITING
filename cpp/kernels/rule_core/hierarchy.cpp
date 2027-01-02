#include "kernels/rule_core/hierarchy.hpp"

#include <functional>

namespace diting::rule_core {
namespace {

bool is_unset(const std::optional<std::string>& value) {
    return !value.has_value() || value->empty();
}

}  // namespace

bool is_plain_domain_rule(const ParsedRule& rule) {
    return !rule.is_wildcard && !rule.is_regex && !rule.app_inverted && is_unset(rule.app_scope) &&
           is_unset(rule.denyallow) && is_unset(rule.dns_type);
}

bool has_strict_ancestor(std::string_view pattern,
                         const std::function<bool(std::string_view)>& contains) {
    std::string_view rest = pattern;
    while (true) {
        const size_t dot = rest.find('.');
        if (dot == std::string_view::npos) {
            return false;
        }
        rest = rest.substr(dot + 1);
        if (rest.empty()) {
            return false;
        }
        if (contains(rest)) {
            return true;
        }
    }
}

void PlainAncestors::insert(const ParsedRule& rule) {
    if (is_plain_domain_rule(rule)) {
        insert_pattern(rule.important, rule.pattern);
    }
}

void PlainAncestors::insert_pattern(bool important, std::string_view pattern) {
    if (pattern.empty()) {
        return;
    }
    auto& set = important ? important_ : normal_;
    if (set.find(std::string(pattern)) == set.end()) {
        set.emplace(pattern);
    }
}

void PlainAncestors::insert_owned_pattern(bool important, std::string pattern) {
    if (pattern.empty()) {
        return;
    }
    auto& set = important ? important_ : normal_;
    if (set.find(pattern) == set.end()) {
        set.emplace(std::move(pattern));
    }
}

void PlainAncestors::remove_pattern(bool important, std::string_view pattern) {
    auto& set = important ? important_ : normal_;
    set.erase(std::string(pattern));
}

bool PlainAncestors::covers(const ParsedRule& rule) const {
    return is_plain_domain_rule(rule) && covers_pattern(rule.important, rule.pattern);
}

bool PlainAncestors::covers_pattern(bool important, std::string_view pattern) const {
    const auto& set = important ? important_ : normal_;
    if (set.empty()) {
        return false;
    }
    return has_strict_ancestor(pattern, [&](std::string_view candidate) {
        return set.find(std::string(candidate)) != set.end();
    });
}

std::pair<std::vector<ParsedRule>, uint32_t> drop_covered_block_rules(
    std::vector<ParsedRule> rules) {
    PlainAncestors ancestors;
    for (const auto& rule : rules) {
        ancestors.insert(rule);
    }
    uint32_t removed = 0;
    std::vector<ParsedRule> kept;
    kept.reserve(rules.size());
    for (auto& rule : rules) {
        if (ancestors.covers(rule)) {
            ++removed;
        } else {
            kept.push_back(std::move(rule));
        }
    }
    return {std::move(kept), removed};
}

}  // namespace diting::rule_core
