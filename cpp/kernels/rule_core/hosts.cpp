#include "kernels/rule_core/hosts.hpp"

#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/rule_core/domain.hpp"
#include "kernels/rule_core/ip.hpp"
#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {
namespace {

std::vector<std::string_view> split_all(std::string_view value, char delimiter) {
    std::vector<std::string_view> parts;
    size_t start = 0;
    while (true) {
        const size_t at = value.find(delimiter, start);
        parts.push_back(at == std::string_view::npos ? value.substr(start)
                                                     : value.substr(start, at - start));
        if (at == std::string_view::npos) {
            break;
        }
        start = at + 1;
    }
    return parts;
}

}  // namespace

CategorizedLine parse_dnsmasq_line(std::string_view line, std::string_view original) {
    std::string_view content = line;
    const size_t space_hash = line.find(" #");
    if (space_hash != std::string_view::npos) {
        content = line.substr(0, space_hash);
    } else {
        const size_t tab_hash = line.find("\t#");
        if (tab_hash != std::string_view::npos) {
            content = line.substr(0, tab_hash);
        }
    }
    content = unicode::trim(content);
    if (content.starts_with("address=/")) {
        content.remove_prefix(9);
    } else if (content.starts_with("server=/")) {
        content.remove_prefix(8);
    }
    const auto parts = split_all(content, '/');
    if (parts.size() < 2) {
        return CategorizedLine::invalid();
    }
    const std::string_view target = unicode::trim(parts.back());
    std::vector<std::string_view> domain_parts;
    for (size_t index = 0; index + 1 < parts.size(); ++index) {
        const std::string_view part = unicode::trim(parts[index]);
        if (!part.empty()) {
            domain_parts.push_back(part);
        }
    }
    if (domain_parts.empty()) {
        return CategorizedLine::invalid();
    }
    const bool is_sinkhole_target =
        target.empty() || target == "#" || domain::is_sinkhole(target);
    if (is_sinkhole_target) {
        std::vector<ParsedRule> block_rules;
        uint32_t invalid = 0;
        for (const auto domain : domain_parts) {
            const auto normalized = domain::normalize_domain_pattern(domain);
            if (normalized.has_value()) {
                ParsedRule rule(normalized->first, std::string(original));
                rule.is_wildcard = normalized->second;
                block_rules.push_back(std::move(rule));
            } else {
                ++invalid;
            }
        }
        if (block_rules.empty() && invalid > 0) {
            return CategorizedLine::invalid_n(invalid);
        }
        CategorizedLine result;
        result.block_rules = std::move(block_rules);
        result.invalid_count = invalid;
        return result;
    }
    if (domain::looks_like_literal_ip(target)) {
        const auto address = domain::parse_numeric_address_safe(target);
        if (address.has_value()) {
            const char* target_type = rewrite_type_for(*address);
            std::vector<ParsedRewriteRule> rewrite_rules;
            uint32_t invalid = 0;
            for (const auto domain : domain_parts) {
                const auto pattern = domain::normalize_domain(domain);
                if (pattern.has_value()) {
                    ParsedRewriteRule rule;
                    rule.pattern = *pattern;
                    rule.target_type = target_type;
                    rule.target_value = *address;
                    rule.raw_line = std::string(original);
                    rewrite_rules.push_back(std::move(rule));
                } else {
                    ++invalid;
                }
            }
            if (rewrite_rules.empty() && invalid > 0) {
                return CategorizedLine::invalid_n(invalid);
            }
            CategorizedLine result;
            result.rewrite_rules = std::move(rewrite_rules);
            result.invalid_count = invalid;
            return result;
        }
    }
    const auto target_domain = domain::normalize_domain(target);
    if (target_domain.has_value()) {
        std::vector<ParsedRewriteRule> rewrite_rules;
        uint32_t invalid = 0;
        for (const auto domain : domain_parts) {
            const auto pattern = domain::normalize_domain(domain);
            if (pattern.has_value()) {
                ParsedRewriteRule rule;
                rule.pattern = *pattern;
                rule.target_type = kRewriteCname;
                rule.target_value = *target_domain;
                rule.raw_line = std::string(original);
                rewrite_rules.push_back(std::move(rule));
            } else {
                ++invalid;
            }
        }
        if (rewrite_rules.empty() && invalid > 0) {
            return CategorizedLine::invalid_n(invalid);
        }
        CategorizedLine result;
        result.rewrite_rules = std::move(rewrite_rules);
        result.invalid_count = invalid;
        return result;
    }
    return CategorizedLine::invalid();
}

std::optional<CategorizedLine> parse_hosts_line_detailed(std::string_view line,
                                                         std::string_view original) {
    std::string_view content;
    const size_t hash = line.find('#');
    if (hash != std::string_view::npos) {
        content = unicode::trim(line.substr(0, hash));
    } else {
        content = unicode::trim(line);
    }
    const auto fields = unicode::split_whitespace(content);
    if (fields.size() < 2) {
        return std::nullopt;
    }
    const std::string_view first = fields[0];
    if (!domain::looks_like_literal_ip(first)) {
        return std::nullopt;
    }
    uint32_t invalid = 0;
    if (domain::is_sinkhole(first)) {
        std::vector<ParsedRule> block_rules;
        for (size_t index = 1; index < fields.size(); ++index) {
            const auto pattern = domain::normalize_domain(fields[index]);
            if (pattern.has_value()) {
                block_rules.emplace_back(*pattern, std::string(original));
            } else {
                ++invalid;
            }
        }
        if (block_rules.empty() && invalid > 0) {
            return CategorizedLine::invalid_n(invalid);
        }
        CategorizedLine result;
        result.block_rules = std::move(block_rules);
        result.invalid_count = invalid;
        return result;
    }
    const auto address = domain::parse_numeric_address_safe(first);
    if (!address.has_value()) {
        return CategorizedLine::invalid();
    }
    const char* target_type = rewrite_type_for(*address);
    std::vector<ParsedRewriteRule> rewrite_rules;
    for (size_t index = 1; index < fields.size(); ++index) {
        const auto pattern = domain::normalize_domain(fields[index]);
        if (pattern.has_value()) {
            ParsedRewriteRule rule;
            rule.pattern = *pattern;
            rule.target_type = target_type;
            rule.target_value = *address;
            rule.raw_line = std::string(original);
            rewrite_rules.push_back(std::move(rule));
        } else {
            ++invalid;
        }
    }
    if (rewrite_rules.empty() && invalid > 0) {
        return CategorizedLine::invalid_n(invalid);
    }
    CategorizedLine result;
    result.rewrite_rules = std::move(rewrite_rules);
    result.invalid_count = invalid;
    return result;
}

}  // namespace diting::rule_core
