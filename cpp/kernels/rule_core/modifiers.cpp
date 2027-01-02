#include "kernels/rule_core/modifiers.hpp"

#include <vector>

#include "common/unicode.hpp"
#include "kernels/rule_core/domain.hpp"
#include "kernels/rule_core/ip.hpp"
#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {
namespace {

enum class ModifierOutcome { Accepted, Invalid, Unsupported };

std::optional<std::string_view> strip_prefix_ignore_ascii_case(std::string_view value,
                                                               std::string_view prefix) {
    if (value.size() < prefix.size()) {
        return std::nullopt;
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
            return std::nullopt;
        }
    }
    return value.substr(prefix.size());
}

std::vector<std::string_view> split_trim_nonempty(std::string_view value, char delimiter) {
    std::vector<std::string_view> parts;
    size_t start = 0;
    while (true) {
        const size_t at = value.find(delimiter, start);
        const std::string_view part =
            at == std::string_view::npos ? value.substr(start)
                                         : value.substr(start, at - start);
        const std::string_view trimmed = unicode::trim(part);
        if (!trimmed.empty()) {
            parts.push_back(trimmed);
        }
        if (at == std::string_view::npos) {
            break;
        }
        start = at + 1;
    }
    return parts;
}

std::string join(const std::vector<std::string>& parts, std::string_view delimiter) {
    std::string out;
    for (size_t index = 0; index < parts.size(); ++index) {
        if (index != 0) {
            out += delimiter;
        }
        out += parts[index];
    }
    return out;
}

std::string dnsrewrite_last_part(std::string_view raw_spec) {
    const auto parts = split_trim_nonempty(raw_spec, ';');
    if (parts.empty()) {
        return std::string(raw_spec);
    }
    const std::string first = unicode::to_upper(parts.front());
    if (first == "NXDOMAIN" || first == "REFUSED" || first == "SERVFAIL") {
        return "NXDOMAIN";
    }
    return std::string(parts.back());
}

ModifierOutcome apply_app_scope(std::string_view app_value, bool is_negative_prefix,
                                ModifierState& state) {
    app_value = unicode::trim(app_value);
    if (app_value.empty()) {
        return ModifierOutcome::Unsupported;
    }
    const auto packages = split_trim_nonempty(app_value, '|');
    if (packages.empty()) {
        return ModifierOutcome::Unsupported;
    }
    bool has_inverted = is_negative_prefix;
    for (const auto pkg : packages) {
        if (pkg.starts_with('~')) {
            has_inverted = true;
        }
    }
    std::vector<std::string> clean;
    for (const auto pkg : packages) {
        std::string_view stripped = pkg;
        if (stripped.starts_with('~')) {
            stripped.remove_prefix(1);
        }
        stripped = unicode::trim(stripped);
        std::string lowered = unicode::to_lower(stripped);
        if (!lowered.empty()) {
            clean.push_back(std::move(lowered));
        }
    }
    if (clean.empty()) {
        return ModifierOutcome::Unsupported;
    }
    state.app_inverted = has_inverted;
    state.app_scope = join(clean, "|");
    return ModifierOutcome::Accepted;
}

ModifierOutcome apply_denyallow(std::string_view value, ModifierState& state) {
    const std::string_view raw_spec = unicode::trim(value);
    if (raw_spec.empty()) {
        return ModifierOutcome::Invalid;
    }
    std::vector<std::string> raw_domains;
    for (const auto part : split_trim_nonempty(raw_spec, '|')) {
        std::string lowered = unicode::to_lower(part);
        if (!lowered.empty()) {
            raw_domains.push_back(std::move(lowered));
        }
    }
    if (raw_domains.empty()) {
        return ModifierOutcome::Invalid;
    }
    std::vector<std::string> clean;
    for (std::string domain : raw_domains) {
        if (domain.starts_with("||")) {
            domain.erase(0, 2);
        }
        while (!domain.empty() && domain.back() == '^') {
            domain.pop_back();
        }
        while (!domain.empty() && domain.back() == '.') {
            domain.pop_back();
        }
        const auto normalized = domain::normalize_domain(domain);
        if (!normalized.has_value()) {
            return ModifierOutcome::Invalid;
        }
        clean.push_back(*normalized);
    }
    state.denyallow = join(clean, "|");
    return ModifierOutcome::Accepted;
}

ModifierOutcome apply_dns_type(std::string_view value, bool is_negative, ModifierState& state) {
    const std::string_view raw_spec = unicode::trim(value);
    if (raw_spec.empty()) {
        return ModifierOutcome::Unsupported;
    }
    std::vector<std::string> raw_types;
    for (const auto part : split_trim_nonempty(raw_spec, '|')) {
        std::string upper = unicode::to_upper(part);
        if (!upper.empty()) {
            raw_types.push_back(std::move(upper));
        }
    }
    if (raw_types.empty()) {
        return ModifierOutcome::Unsupported;
    }
    bool has_tilde = false;
    for (const auto& dns_type : raw_types) {
        if (dns_type.starts_with('~')) {
            has_tilde = true;
        }
    }
    std::vector<std::string> clean;
    for (const auto& dns_type : raw_types) {
        const std::string_view actual =
            dns_type.starts_with('~') ? std::string_view(dns_type).substr(1)
                                      : std::string_view(dns_type);
        if (!domain::is_valid_dns_type(actual)) {
            return ModifierOutcome::Unsupported;
        }
        clean.emplace_back(actual);
    }
    const std::string joined = join(clean, "|");
    state.dns_type = (is_negative || has_tilde) ? "~" + joined : joined;
    return ModifierOutcome::Accepted;
}

ModifierOutcome apply_dnsrewrite(std::string_view value, ModifierState& state) {
    const std::string_view raw_spec = unicode::trim(value);
    if (raw_spec.empty()) {
        return ModifierOutcome::Invalid;
    }
    const std::string target_spec =
        raw_spec.find(';') != std::string_view::npos ? dnsrewrite_last_part(raw_spec)
                                                     : std::string(raw_spec);
    const std::string upper = unicode::to_upper(target_spec);
    if (upper == "NXDOMAIN" || upper == "REFUSED" || upper == "SERVFAIL" ||
        domain::is_sinkhole(target_spec)) {
        state.rewrite_is_block = true;
        return ModifierOutcome::Accepted;
    }
    if (domain::looks_like_literal_ip(target_spec)) {
        const auto address = domain::parse_numeric_address_safe(target_spec);
        if (!address.has_value()) {
            return ModifierOutcome::Invalid;
        }
        state.rewrite_type = rewrite_type_for(*address);
        state.rewrite_value = *address;
        return ModifierOutcome::Accepted;
    }
    const auto cname = domain::normalize_domain(target_spec);
    if (!cname.has_value()) {
        return ModifierOutcome::Invalid;
    }
    state.rewrite_type = kRewriteCname;
    state.rewrite_value = *cname;
    return ModifierOutcome::Accepted;
}

std::optional<size_t> quantifier_end(std::string_view bytes, size_t index) {
    size_t cursor = index + 1;
    const size_t start = cursor;
    while (cursor < bytes.size() && bytes[cursor] >= '0' && bytes[cursor] <= '9') {
        ++cursor;
    }
    if (cursor == start) {
        return std::nullopt;
    }
    if (cursor < bytes.size() && bytes[cursor] == ',') {
        ++cursor;
        while (cursor < bytes.size() && bytes[cursor] >= '0' && bytes[cursor] <= '9') {
            ++cursor;
        }
    }
    if (cursor < bytes.size() && bytes[cursor] == '}') {
        return cursor + 1;
    }
    return std::nullopt;
}

}  // namespace

std::optional<ModifierRejection> apply_modifiers(std::string_view spec, ModifierState& state) {
    for (const auto token : split_trim_nonempty(spec, ',')) {
        const std::string lower = unicode::ascii_lower(token);
        ModifierOutcome outcome = ModifierOutcome::Unsupported;
        if (lower == "important") {
            state.important = true;
            outcome = ModifierOutcome::Accepted;
        } else if (strip_prefix_ignore_ascii_case(token, "~denyallow=").has_value()) {
            outcome = ModifierOutcome::Accepted;
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "~app=");
                   value.has_value()) {
            outcome = apply_app_scope(*value, true, state);
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "app=");
                   value.has_value()) {
            outcome = apply_app_scope(*value, false, state);
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "denyallow=");
                   value.has_value()) {
            outcome = apply_denyallow(*value, state);
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "~dnstype=");
                   value.has_value()) {
            outcome = apply_dns_type(*value, true, state);
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "dnstype=");
                   value.has_value()) {
            outcome = apply_dns_type(*value, false, state);
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "dnsrewrite=");
                   value.has_value()) {
            outcome = apply_dnsrewrite(*value, state);
        } else if (lower == "badfilter") {
            state.is_badfilter = true;
            outcome = ModifierOutcome::Accepted;
        } else if (lower == "removeparam") {
            state.removeparam = std::string();
            outcome = ModifierOutcome::Accepted;
        } else if (const auto value = strip_prefix_ignore_ascii_case(token, "removeparam=");
                   value.has_value()) {
            state.removeparam = std::string(unicode::trim(*value));
            outcome = ModifierOutcome::Accepted;
        } else if (lower.starts_with("~removeparam=") || lower == "~removeparam") {
            return ModifierRejection::Unsupported;
        } else if (domain::is_content_type_web_token(lower)) {
            state.demoted = true;
            outcome = ModifierOutcome::Accepted;
        } else if (domain::is_web_only_modifier(lower)) {
            return ModifierRejection::Ignored;
        } else if (lower == "all" || lower == "empty" || lower == "dns" || lower == "cname" ||
                   lower == "ctag" || lower == "~ctag" || lower.starts_with("ctag=") ||
                   lower.starts_with("~ctag=")) {
            outcome = ModifierOutcome::Accepted;
        } else {
            outcome = ModifierOutcome::Unsupported;
        }
        if (outcome == ModifierOutcome::Invalid) {
            return ModifierRejection::Invalid;
        }
        if (outcome == ModifierOutcome::Unsupported) {
            return ModifierRejection::Unsupported;
        }
    }
    return std::nullopt;
}

bool is_valid_regex(std::string_view pattern) {
    if (pattern.empty()) {
        return false;
    }
    int32_t depth = 0;
    bool in_class = false;
    size_t index = 0;
    bool prev_atom = false;
    bool prev_quantifier = false;
    while (index < pattern.size()) {
        const unsigned char current = static_cast<unsigned char>(pattern[index]);
        if (current == '\\') {
            if (index + 1 >= pattern.size()) {
                return false;
            }
            index += 2;
            prev_atom = true;
            prev_quantifier = false;
            continue;
        }
        if (in_class) {
            if (current == ']') {
                in_class = false;
                prev_atom = true;
                prev_quantifier = false;
            }
            ++index;
            continue;
        }
        switch (current) {
            case '[':
                in_class = true;
                prev_atom = false;
                prev_quantifier = false;
                ++index;
                break;
            case ']':
                prev_atom = true;
                prev_quantifier = false;
                ++index;
                break;
            case '(':
                ++depth;
                prev_atom = false;
                prev_quantifier = false;
                ++index;
                break;
            case ')':
                --depth;
                if (depth < 0) {
                    return false;
                }
                prev_atom = true;
                prev_quantifier = false;
                ++index;
                break;
            case '*':
            case '+':
                if (!prev_atom) {
                    return false;
                }
                prev_atom = false;
                prev_quantifier = true;
                ++index;
                break;
            case '?': {
                const bool prefix = index > 0 && pattern[index - 1] == '(';
                if (!prev_atom && !prev_quantifier && !prefix) {
                    return false;
                }
                prev_atom = false;
                prev_quantifier = !prefix;
                ++index;
                break;
            }
            case '{': {
                const auto end = quantifier_end(pattern, index);
                if (end.has_value() && prev_atom) {
                    prev_atom = false;
                    prev_quantifier = true;
                    index = *end;
                } else {
                    prev_atom = true;
                    prev_quantifier = false;
                    ++index;
                }
                break;
            }
            case '|':
            case '^':
            case '$':
                prev_atom = false;
                prev_quantifier = false;
                ++index;
                break;
            default:
                prev_atom = true;
                prev_quantifier = false;
                ++index;
                break;
        }
    }
    return depth == 0 && !in_class;
}

}  // namespace diting::rule_core
