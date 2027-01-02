#include "kernels/rule_core/line.hpp"

#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/rule_core/domain.hpp"
#include "kernels/rule_core/ip.hpp"
#include "kernels/rule_core/keys.hpp"
#include "kernels/rule_core/modifiers.hpp"

namespace diting::rule_core {
namespace {

constexpr std::string_view kCosmeticDelimiters[] = {"#$@#", "#@#", "##", "#?#", "#$#"};
constexpr std::string_view kScriptletMarkers[][2] = {
    {"#@%#//scriptlet(", "1"},
    {"#@#+js(", "1"},
    {"#%#//scriptlet(", "0"},
    {"##+js(", "0"},
};

bool starts_with_ignore_ascii_case(std::string_view value, std::string_view prefix) {
    if (value.size() < prefix.size()) {
        return false;
    }
    for (size_t index = 0; index < prefix.size(); ++index) {
        unsigned char left = static_cast<unsigned char>(value[index]);
        unsigned char right = static_cast<unsigned char>(prefix[index]);
        if (left >= 'A' && left <= 'Z') {
            left = static_cast<unsigned char>(left - 'A' + 'a');
        }
        if (right >= 'A' && right <= 'Z') {
            right = static_cast<unsigned char>(right - 'A' + 'a');
        }
        if (left != right) {
            return false;
        }
    }
    return true;
}

bool is_url_or_path_rule(std::string_view value) {
    if (starts_with_ignore_ascii_case(value, "http://") ||
        starts_with_ignore_ascii_case(value, "https://")) {
        return true;
    }
    if (starts_with_ignore_ascii_case(value, "|http://") ||
        starts_with_ignore_ascii_case(value, "|https://")) {
        return true;
    }
    if (value.starts_with("||")) {
        if (value.substr(2).find('/') != std::string_view::npos) {
            return true;
        }
    }
    if (value.starts_with("*/") && domain::utf16_len(value) > 2) {
        return true;
    }
    if (value.starts_with('/') && !value.ends_with('/') && domain::utf16_len(value) > 2) {
        return true;
    }
    return false;
}

std::string_view trim_end_matches_any(std::string_view value, std::string_view chars) {
    while (!value.empty() && chars.find(value.back()) != std::string_view::npos) {
        value.remove_suffix(1);
    }
    return value;
}

std::string clean_url_pattern(std::string_view value) {
    if (value.starts_with("||")) {
        value.remove_prefix(2);
    }
    if (value.starts_with('|')) {
        value.remove_prefix(1);
    }
    value = trim_end_matches_any(value, "^");
    return std::string(unicode::trim(value));
}

std::optional<std::string_view> domain_candidate(std::string_view value) {
    if (value.starts_with("||")) {
        return trim_end_matches_any(value.substr(2), "^");
    }
    if (value.starts_with('|') || value.ends_with('|')) {
        size_t index = 0;
        while (index < value.size() && value[index] == '|') {
            ++index;
        }
        const std::string_view anchored = unicode::trim(trim_end_matches_any(value.substr(index), "|^"));
        if (anchored.empty() || anchored.find('/') != std::string_view::npos) {
            return std::nullopt;
        }
        return anchored;
    }
    return trim_end_matches_any(value, "^");
}

std::optional<std::string> remove_param_pattern(std::string_view value, bool is_regex) {
    if (is_regex) {
        return std::nullopt;
    }
    if (is_url_or_path_rule(value)) {
        const std::string pattern = clean_url_pattern(value);
        if (pattern.empty()) {
            return std::nullopt;
        }
        std::string_view without_scheme = pattern;
        if (without_scheme.starts_with("http://")) {
            without_scheme.remove_prefix(7);
        } else if (without_scheme.starts_with("https://")) {
            without_scheme.remove_prefix(8);
        }
        return std::string(without_scheme);
    }
    const auto candidate = domain_candidate(value);
    if (!candidate.has_value()) {
        return std::nullopt;
    }
    if (*candidate == "*") {
        return std::string("*");
    }
    return domain::normalize_domain(*candidate);
}

std::vector<std::string> split_scriptlet_args(std::string_view body) {
    std::vector<std::string> out;
    std::string current;
    std::optional<char32_t> quote;
    bool escaped = false;
    size_t pos = 0;
    while (pos < body.size()) {
        char32_t ch = 0;
        unicode::decode_next(body, pos, ch);
        if (escaped) {
            unicode::append_utf8(current, ch);
            escaped = false;
            continue;
        }
        if (ch == '\\') {
            escaped = true;
            continue;
        }
        if (quote.has_value()) {
            if (ch == *quote) {
                quote.reset();
            } else {
                unicode::append_utf8(current, ch);
            }
            continue;
        }
        if (ch == '\'' || ch == '"') {
            quote = ch;
        } else if (ch == ',') {
            out.push_back(std::move(current));
            current.clear();
        } else {
            unicode::append_utf8(current, ch);
        }
    }
    out.push_back(std::move(current));
    return out;
}

std::optional<CategorizedLine> parse_scriptlet_line(std::string_view line,
                                                    std::string_view original) {
    std::optional<std::string_view> marker;
    bool is_exception = false;
    for (const auto& entry : kScriptletMarkers) {
        if (line.find(entry[0]) != std::string_view::npos) {
            marker = entry[0];
            is_exception = entry[1] == "1";
            break;
        }
    }
    if (!marker.has_value()) {
        return std::nullopt;
    }
    const size_t index = line.find(*marker);
    const std::string_view domain_part = unicode::trim(line.substr(0, index));
    const std::string_view rest = line.substr(index + marker->size());
    const size_t close = rest.rfind(')');
    if (close == std::string_view::npos) {
        return CategorizedLine::invalid();
    }
    const auto parts = split_scriptlet_args(rest.substr(0, close));
    if (parts.empty()) {
        return CategorizedLine::invalid();
    }
    const std::string name(unicode::trim(parts[0]));
    if (name.empty() && !is_exception) {
        return CategorizedLine::invalid();
    }
    json::Value args = json::Value::array();
    for (size_t part = 1; part < parts.size(); ++part) {
        args.push_back(std::string(unicode::trim(parts[part])));
    }
    const std::string args_json = json::dump(args);
    std::vector<std::string> domains;
    if (domain_part.empty()) {
        domains.emplace_back();
    } else {
        size_t start = 0;
        while (true) {
            const size_t comma = domain_part.find(',', start);
            const std::string_view part =
                comma == std::string_view::npos ? domain_part.substr(start)
                                                : domain_part.substr(start, comma - start);
            const std::string_view trimmed = unicode::trim(part);
            if (!trimmed.empty()) {
                domains.emplace_back(trimmed);
            }
            if (comma == std::string_view::npos) {
                break;
            }
            start = comma + 1;
        }
    }
    if (domains.empty()) {
        return CategorizedLine::invalid();
    }
    CategorizedLine result;
    for (const auto& domain : domains) {
        ParsedScriptletRule rule;
        rule.domain = unicode::to_lower(domain);
        rule.name = name;
        rule.args_json = args_json;
        rule.raw_line = std::string(original);
        rule.is_exception = is_exception;
        result.scriptlet_rules.push_back(std::move(rule));
    }
    return result;
}

std::optional<CategorizedLine> parse_cosmetic_line(std::string_view line,
                                                   std::string_view original) {
    static constexpr std::string_view kUnsupportedMarkers[] = {"#@?#", "#@$#", "#?#", "#$#",
                                                               "#$@#"};
    for (const auto marker : kUnsupportedMarkers) {
        if (line.find(marker) != std::string_view::npos) {
            return CategorizedLine::unsupported();
        }
    }
    const bool is_exception = line.find("#@#") != std::string_view::npos;
    std::optional<std::string_view> delimiter;
    for (const auto candidate : kCosmeticDelimiters) {
        if (line.find(candidate) != std::string_view::npos) {
            delimiter = candidate;
            break;
        }
    }
    if (!delimiter.has_value()) {
        return std::nullopt;
    }
    const size_t index = line.find(*delimiter);
    const std::string_view domain_part = unicode::trim(line.substr(0, index));
    const std::string_view selector_part = unicode::trim(line.substr(index + delimiter->size()));
    if (selector_part.empty()) {
        return CategorizedLine::invalid();
    }
    std::vector<std::string> domains;
    if (domain_part.empty()) {
        domains.emplace_back();
    } else {
        size_t start = 0;
        while (true) {
            const size_t comma = domain_part.find(',', start);
            const std::string_view part =
                comma == std::string_view::npos ? domain_part.substr(start)
                                                : domain_part.substr(start, comma - start);
            const std::string_view trimmed = unicode::trim(part);
            if (!trimmed.empty() && !trimmed.starts_with('~')) {
                domains.emplace_back(trimmed);
            }
            if (comma == std::string_view::npos) {
                break;
            }
            start = comma + 1;
        }
    }
    if (domains.empty()) {
        return CategorizedLine::invalid();
    }
    CategorizedLine result;
    for (const auto& domain : domains) {
        ParsedCosmeticRule rule;
        rule.domain = domain;
        rule.selector = std::string(selector_part);
        rule.raw_line = std::string(original);
        rule.is_exception = is_exception;
        result.cosmetic_rules.push_back(std::move(rule));
    }
    return result;
}

size_t comment_search_start(std::string_view line, bool allow) {
    const size_t offset = allow && line.starts_with("@@") ? 2 : 0;
    if (domain::utf16_len(line) <= offset + 1 || line.size() <= offset ||
        line[offset] != '/') {
        return 0;
    }
    const std::string_view rest = line.substr(offset + 1);
    size_t token_len = rest.size();
    size_t pos = 0;
    while (pos < rest.size()) {
        const size_t before = pos;
        char32_t cp = 0;
        unicode::decode_next(rest, pos, cp);
        if (unicode::is_whitespace(cp)) {
            token_len = before;
            break;
        }
    }
    const size_t token_end = offset + 1 + token_len;
    const size_t closing = line.substr(0, token_end).rfind('/');
    if (closing != std::string_view::npos && closing > offset) {
        return closing + 1;
    }
    return 0;
}

}  // namespace

bool is_cosmetic_rule_line(std::string_view line) {
    for (const auto delimiter : kCosmeticDelimiters) {
        if (line.find(delimiter) != std::string_view::npos) {
            return true;
        }
    }
    return line.find("#%#//scriptlet(") != std::string_view::npos ||
           line.find("#@%#//scriptlet(") != std::string_view::npos;
}

CategorizedLine parse_line_without_state(std::string_view line, std::string_view original,
                                         bool allow) {
    if (const auto scriptlet = parse_scriptlet_line(line, original); scriptlet.has_value()) {
        return *scriptlet;
    }
    if (const auto cosmetic = parse_cosmetic_line(line, original); cosmetic.has_value()) {
        return *cosmetic;
    }

    const size_t search_start = comment_search_start(line, allow);
    std::string_view value;
    const size_t hash_index =
        line.find('#', search_start) == std::string_view::npos
            ? std::string_view::npos
            : line.find('#', search_start);
    if (hash_index == std::string_view::npos) {
        value = unicode::trim(line);
    } else {
        const std::string_view before = line.substr(0, hash_index);
        bool ends_with_space = before.empty();
        if (!before.empty()) {
            size_t pos = 0;
            char32_t last = 0;
            while (pos < before.size()) {
                unicode::decode_next(before, pos, last);
            }
            ends_with_space = unicode::is_whitespace(last);
        }
        if (!ends_with_space) {
            return CategorizedLine::unsupported();
        }
        value = unicode::trim(before);
    }
    if (value.empty()) {
        return CategorizedLine::invalid();
    }
    if (allow && value.starts_with("@@")) {
        value.remove_prefix(2);
    }

    bool is_regex = false;
    std::string regex_pattern;
    std::optional<std::string_view> modifier_spec;

    if (value.starts_with('/')) {
        const size_t last_slash = value.rfind('/');
        if (last_slash == std::string_view::npos || last_slash == 0) {
            return CategorizedLine::invalid();
        }
        const std::string_view extracted = unicode::trim(value.substr(1, last_slash - 1));
        if (extracted.empty() || !is_valid_regex(extracted)) {
            return CategorizedLine::invalid();
        }
        is_regex = true;
        regex_pattern = std::string(extracted);
        const std::string_view tail = unicode::trim(value.substr(last_slash + 1));
        if (!tail.empty()) {
            if (tail.starts_with('$')) {
                modifier_spec = tail.substr(1);
            } else {
                return CategorizedLine::invalid();
            }
        }
        value = std::string_view();
    }

    if (!is_regex) {
        const size_t dollar = value.find('$');
        if (dollar != std::string_view::npos) {
            modifier_spec = value.substr(dollar + 1);
            value = unicode::trim(value.substr(0, dollar));
        }
    }

    ModifierState state;
    if (modifier_spec.has_value() && !modifier_spec->empty()) {
        const auto rejection = apply_modifiers(*modifier_spec, state);
        if (rejection.has_value()) {
            switch (*rejection) {
                case ModifierRejection::Invalid:
                    return CategorizedLine::invalid();
                case ModifierRejection::Unsupported:
                    return CategorizedLine::unsupported();
                case ModifierRejection::Ignored:
                    return CategorizedLine::ignored();
            }
        }
    }
    if (state.demoted && allow) {
        return CategorizedLine::ignored();
    }

    if (state.removeparam.has_value()) {
        if (allow) {
            return CategorizedLine::ignored();
        }
        const auto pattern = remove_param_pattern(value, is_regex);
        if (!pattern.has_value()) {
            return CategorizedLine::invalid();
        }
        CategorizedLine result;
        ParsedRemoveParamRule rule;
        rule.pattern = *pattern;
        rule.param = *state.removeparam;
        rule.raw_line = std::string(original);
        result.removeparam_rules.push_back(std::move(rule));
        return result;
    }

    if (!is_regex && !state.rewrite_type.has_value() && !state.rewrite_value.has_value() &&
        !state.rewrite_is_block) {
        const IpCandidate candidate = parse_ip_rule(value, original, allow);
        if (candidate.kind == IpCandidate::Kind::Ignored) {
            return CategorizedLine::ignored();
        }
        if (candidate.kind == IpCandidate::Kind::Rule) {
            if (state.is_badfilter) {
                return CategorizedLine::badfiltered(ip_key(candidate.rule.cidr, allow));
            }
            CategorizedLine result;
            result.ip_rules.push_back(candidate.rule);
            return result;
        }
    }

    if (!is_regex && is_url_or_path_rule(value)) {
        const std::string clean_pattern = clean_url_pattern(value);
        if (!clean_pattern.empty()) {
            if (state.is_badfilter) {
                const std::string_view prefix = allow ? "url_allow" : "url_block";
                std::optional<std::string_view> scope;
                if (state.app_scope.has_value()) {
                    scope = *state.app_scope;
                }
                return CategorizedLine::badfiltered(url_key(prefix, clean_pattern, scope));
            }
            ParsedUrlRule rule;
            rule.pattern = clean_pattern;
            rule.raw_line = std::string(original);
            rule.is_allow = allow;
            rule.app_scope = state.app_scope;
            rule.important = state.important;
            CategorizedLine result;
            if (allow) {
                result.url_allow_rules.push_back(std::move(rule));
            } else {
                result.url_block_rules.push_back(std::move(rule));
            }
            return result;
        }
    }

    std::string domain_pattern;
    bool is_wildcard = false;
    if (is_regex) {
        domain_pattern = regex_pattern;
    } else {
        const auto candidate = domain_candidate(value);
        if (!candidate.has_value()) {
            return CategorizedLine::unsupported();
        }
        const auto normalized = domain::normalize_domain_pattern(*candidate);
        if (!normalized.has_value()) {
            return CategorizedLine::invalid();
        }
        domain_pattern = normalized->first;
        is_wildcard = normalized->second;
    }

    std::optional<std::string_view> app_scope;
    if (state.app_scope.has_value()) {
        app_scope = *state.app_scope;
    }
    std::optional<std::string_view> denyallow;
    if (state.denyallow.has_value()) {
        denyallow = *state.denyallow;
    }
    std::optional<std::string_view> dns_type;
    if (state.dns_type.has_value()) {
        dns_type = *state.dns_type;
    }

    if (state.is_badfilter) {
        std::string key;
        if (state.rewrite_type.has_value() && state.rewrite_value.has_value()) {
            key = "rewrite:" + domain_pattern + ":" + *state.rewrite_type + ":" +
                  *state.rewrite_value;
        } else {
            key = rule_key(state.rewrite_is_block || !allow ? "block" : "allow", domain_pattern,
                           state.important, app_scope, state.app_inverted, denyallow, is_regex,
                           dns_type);
        }
        return CategorizedLine::badfiltered(std::move(key));
    }

    if (state.rewrite_type.has_value() && state.rewrite_value.has_value()) {
        CategorizedLine result;
        ParsedRewriteRule rule;
        rule.pattern = domain_pattern;
        rule.target_type = *state.rewrite_type;
        rule.target_value = *state.rewrite_value;
        rule.raw_line = std::string(original);
        result.rewrite_rules.push_back(std::move(rule));
        return result;
    }

    ParsedRule rule;
    rule.pattern = domain_pattern;
    rule.raw_line = std::string(original);
    rule.important = state.important;
    rule.app_scope = state.app_scope;
    rule.app_inverted = state.app_inverted;
    rule.is_wildcard = is_wildcard;
    rule.denyallow = state.denyallow;
    rule.is_regex = is_regex;
    rule.dns_type = state.dns_type;
    CategorizedLine result;
    if (state.rewrite_is_block) {
        result.block_rules.push_back(std::move(rule));
    } else if (allow) {
        result.allow_rules.push_back(std::move(rule));
    } else {
        result.block_rules.push_back(std::move(rule));
    }
    return result;
}

}  // namespace diting::rule_core
