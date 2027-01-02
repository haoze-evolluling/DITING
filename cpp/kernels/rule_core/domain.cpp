#include "kernels/rule_core/domain.hpp"

#include <algorithm>
#include <array>
#include <vector>

#include "common/ip_address.hpp"
#include "common/unicode.hpp"

namespace diting::rule_core::domain {
namespace {

bool is_digit_ascii(unsigned char ch) {
    return ch >= '0' && ch <= '9';
}

bool is_lower_ascii(unsigned char ch) {
    return ch >= 'a' && ch <= 'z';
}

bool is_alnum_lower(unsigned char ch) {
    return is_lower_ascii(ch) || is_digit_ascii(ch);
}

bool is_valid_label(std::string_view label) {
    if (label.empty() || !is_alnum_lower(static_cast<unsigned char>(label[0]))) {
        return false;
    }
    if (label.size() == 1) {
        return true;
    }
    if (!is_alnum_lower(static_cast<unsigned char>(label.back()))) {
        return false;
    }
    for (size_t index = 1; index + 1 < label.size(); ++index) {
        const unsigned char ch = static_cast<unsigned char>(label[index]);
        if (!is_alnum_lower(ch) && ch != '-') {
            return false;
        }
    }
    return true;
}

bool is_ascii(std::string_view value) {
    for (const char ch : value) {
        if (static_cast<unsigned char>(ch) >= 0x80) {
            return false;
        }
    }
    return true;
}

std::string_view trim_and_strip_dots(std::string_view value) {
    value = unicode::trim(value);
    while (!value.empty() && value.back() == '.') {
        value.remove_suffix(1);
    }
    return value;
}

bool has_rejected_separator(std::string_view value) {
    return value.find('/') != std::string_view::npos ||
           value.find(':') != std::string_view::npos ||
           value.find(' ') != std::string_view::npos;
}

std::optional<std::string> to_ascii_lower(std::string_view value) {
    if (is_ascii(value)) {
        for (const char raw : value) {
            const unsigned char ch = static_cast<unsigned char>(raw);
            if (ch < 0x21 || ch == 0x7f) {
                return std::nullopt;
            }
        }
        return unicode::ascii_lower(value);
    }
    const size_t cut = value.find_first_of(std::string_view("#?\\"));
    const std::string_view host_part = cut == std::string_view::npos ? value : value.substr(0, cut);
    const size_t at = host_part.rfind('@');
    const std::string_view host = at == std::string_view::npos ? host_part : host_part.substr(at + 1);
    if (host.empty() || !is_ascii(host)) {
        return std::nullopt;
    }
    for (const char raw : host) {
        const unsigned char ch = static_cast<unsigned char>(raw);
        if (ch < 0x21 || ch == 0x7f) {
            return std::nullopt;
        }
    }
    return unicode::ascii_lower(host);
}

bool parses_as_ip(std::string_view value) {
    if (ip::parse_v4(value).has_value() || ip::parse_v6(value).has_value()) {
        return true;
    }
    const size_t percent = value.rfind('%');
    if (percent == std::string_view::npos) {
        return false;
    }
    const std::string_view address = value.substr(0, percent);
    const std::string_view scope = value.substr(percent + 1);
    if (scope.empty()) {
        return false;
    }
    for (const char ch : scope) {
        if (!is_digit_ascii(static_cast<unsigned char>(ch))) {
            return false;
        }
    }
    return ip::parse_v6(address).has_value();
}

}  // namespace

size_t utf16_len(std::string_view value) {
    size_t length = 0;
    size_t pos = 0;
    while (pos < value.size()) {
        char32_t cp = 0;
        unicode::decode_next(value, pos, cp);
        length += cp <= 0xFFFF ? 1 : 2;
    }
    return length;
}

bool looks_like_literal_ip(std::string_view value) {
    const std::string_view trimmed = unicode::trim(value);
    if (trimmed.empty() || utf16_len(trimmed) > 45) {
        return false;
    }
    if (trimmed == "0") {
        return true;
    }
    return parses_as_ip(trimmed);
}

std::optional<std::string> parse_numeric_address_safe(std::string_view value) {
    const std::string_view trimmed = unicode::trim(value);
    if (trimmed.empty() || utf16_len(trimmed) > 45 || !parses_as_ip(trimmed)) {
        return std::nullopt;
    }
    return std::string(trimmed);
}

std::optional<std::string> normalize_domain(std::string_view value) {
    const std::string_view candidate = trim_and_strip_dots(value);
    if (candidate.empty() || has_rejected_separator(candidate)) {
        return std::nullopt;
    }
    const auto ascii = to_ascii_lower(candidate);
    if (!ascii.has_value()) {
        return std::nullopt;
    }
    if (ascii->size() > 253 || ascii->find('.') == std::string::npos ||
        looks_like_literal_ip(*ascii)) {
        return std::nullopt;
    }
    size_t start = 0;
    while (true) {
        const size_t dot = ascii->find('.', start);
        const std::string_view label =
            dot == std::string::npos
                ? std::string_view(*ascii).substr(start)
                : std::string_view(*ascii).substr(start, dot - start);
        if (label.empty() || label.size() > 63 || !is_valid_label(label)) {
            return std::nullopt;
        }
        if (dot == std::string::npos) {
            break;
        }
        start = dot + 1;
    }
    return *ascii;
}

std::optional<std::pair<std::string, bool>> normalize_domain_pattern(std::string_view value) {
    if (value.find('*') != std::string_view::npos) {
        const auto pattern = normalize_wildcard_domain(value);
        if (!pattern.has_value()) {
            return std::nullopt;
        }
        return std::make_pair(*pattern, true);
    }
    const auto pattern = normalize_domain(value);
    if (!pattern.has_value()) {
        return std::nullopt;
    }
    return std::make_pair(*pattern, false);
}

std::optional<std::string> normalize_wildcard_domain(std::string_view value) {
    const std::string_view candidate = trim_and_strip_dots(value);
    if (candidate.empty() || has_rejected_separator(candidate)) {
        return std::nullopt;
    }
    if (candidate == "*") {
        return std::string("*");
    }
    const std::string lower = unicode::to_lower(candidate);
    if (utf16_len(lower) > 253) {
        return std::nullopt;
    }
    size_t start = 0;
    while (true) {
        const size_t dot = lower.find('.', start);
        const std::string_view label =
            dot == std::string::npos
                ? std::string_view(lower).substr(start)
                : std::string_view(lower).substr(start, dot - start);
        if (label.empty() || utf16_len(label) > 63) {
            return std::nullopt;
        }
        size_t pos = 0;
        while (pos < label.size()) {
            char32_t cp = 0;
            unicode::decode_next(label, pos, cp);
            const bool allowed =
                (cp >= 'a' && cp <= 'z') || (cp >= '0' && cp <= '9') || cp == '-' ||
                cp == '*' || cp == '_';
            if (!allowed) {
                return std::nullopt;
            }
        }
        if (dot == std::string::npos) {
            break;
        }
        start = dot + 1;
    }
    return lower;
}

bool is_sinkhole(std::string_view value) {
    const std::string lower = unicode::ascii_lower(value);
    for (const char* address : kSinkholeAddresses) {
        if (lower == address) {
            return true;
        }
    }
    return false;
}

bool is_valid_dns_type(std::string_view value) {
    for (const char* type : kValidDnsTypes) {
        if (value == type) {
            return true;
        }
    }
    return false;
}

bool is_web_only_modifier(std::string_view lower) {
    static constexpr std::string_view kTokens[] = {
        "third-party",    "~third-party",   "strict-third-party", "strict-first-party",
        "match-case",     "network",        "document",           "~document",
        "subdocument",    "~subdocument",   "script",             "~script",
        "stylesheet",     "~stylesheet",    "image",              "~image",
        "font",           "~font",          "media",              "~media",
        "object",         "~object",        "xmlhttprequest",     "~xmlhttprequest",
        "websocket",      "~websocket",     "ping",               "~ping",
        "other",          "~other",         "popup",              "~popup",
        "elemhide",       "ehide",          "generichide",        "ghide",
        "specifichide",   "shide",          "genericblock",       "urlblock",
        "content",        "jsinject",       "extension",          "hls",
        "inline-script",  "inline-font",
    };
    for (const auto token : kTokens) {
        if (lower == token) {
            return true;
        }
    }
    static constexpr std::string_view kPrefixes[] = {
        "domain=",       "~domain=",       "to=",           "~to=",
        "method=",       "~method=",       "header=",       "~header=",
        "redirect=",     "redirect-rule=", "removeparam=",  "removeheader=",
        "replace=",      "urltransform=",  "cookie=",       "csp=",
        "permissions=",  "jsonprune=",     "xmlprune=",     "referrerpolicy=",
        "reason=",
    };
    for (const auto prefix : kPrefixes) {
        if (lower.starts_with(prefix)) {
            return true;
        }
    }
    return false;
}

bool is_content_type_web_token(std::string_view lower) {
    static constexpr std::string_view kTokens[] = {
        "match-case",    "network",      "document",       "~document",
        "subdocument",   "~subdocument", "script",         "~script",
        "stylesheet",    "~stylesheet",  "image",          "~image",
        "font",          "~font",        "media",          "~media",
        "object",        "~object",      "xmlhttprequest", "~xmlhttprequest",
        "websocket",     "~websocket",   "ping",           "~ping",
        "other",         "~other",
    };
    for (const auto token : kTokens) {
        if (lower == token) {
            return true;
        }
    }
    return false;
}

}  // namespace diting::rule_core::domain
