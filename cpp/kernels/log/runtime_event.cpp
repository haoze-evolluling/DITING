#include "kernels/log/runtime_event.hpp"

#include <algorithm>
#include <array>

#include "common/unicode.hpp"
#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

constexpr std::array<std::string_view, 17> kSensitiveKeys = {
    "token",        "access_token", "refresh_token", "password", "passwd",
    "pwd",          "secret",       "api_key",       "apikey",   "auth",
    "authorization", "subscribe",   "subscription",  "session",  "cookie",
    "sig",          "signature",
};

bool is_control(char32_t cp) noexcept {
    return cp <= 0x1F || (cp >= 0x7F && cp <= 0x9F);
}

bool is_word_byte(uint8_t byte) noexcept {
    return (byte >= 'a' && byte <= 'z') || (byte >= 'A' && byte <= 'Z') ||
           (byte >= '0' && byte <= '9') || byte == '_';
}

bool is_delim(uint8_t byte) noexcept {
    switch (byte) {
        case '&':
        case ';':
        case ',':
        case ' ':
        case '\t':
        case '\n':
        case '\r':
        case '"':
        case '\'':
        case ')':
        case ']':
        case '}':
        case '#':
            return true;
        default:
            return false;
    }
}

bool is_ascii_whitespace(uint8_t byte) noexcept {
    return byte == ' ' || byte == '\t' || byte == '\n' || byte == '\x0C' || byte == '\r';
}

std::string mask_bearer(std::string_view input) {
    const std::string lower = unicode::ascii_lower(input);
    std::string out;
    out.reserve(input.size());
    size_t index = 0;
    while (index < input.size()) {
        bool matches = index + 7 <= input.size();
        if (matches) {
            static constexpr std::string_view kBearer = "bearer";
            for (size_t offset = 0; offset < kBearer.size(); ++offset) {
                if (lower[index + offset] != kBearer[offset]) {
                    matches = false;
                    break;
                }
            }
        }
        if (matches && (index == 0 || !is_word_byte(static_cast<uint8_t>(input[index - 1]))) &&
            is_ascii_whitespace(static_cast<uint8_t>(input[index + 6]))) {
            out.append(input.substr(index, 6));
            size_t cursor = index + 6;
            while (cursor < input.size() &&
                   is_ascii_whitespace(static_cast<uint8_t>(input[cursor]))) {
                out.push_back(' ');
                ++cursor;
            }
            while (cursor < input.size() &&
                   !is_ascii_whitespace(static_cast<uint8_t>(input[cursor])) &&
                   !is_delim(static_cast<uint8_t>(input[cursor]))) {
                ++cursor;
            }
            out.append("***");
            index = cursor;
            continue;
        }
        size_t next = index;
        char32_t cp = 0;
        if (!unicode::decode_next(input, next, cp) || next == index) {
            out.push_back(input[index]);
            ++index;
            continue;
        }
        out.append(input.substr(index, next - index));
        index = next;
    }
    return out;
}

std::string mask_userinfo(std::string_view input) {
    const size_t scheme_end = input.find("://");
    if (scheme_end == std::string_view::npos) {
        return std::string(input);
    }
    const size_t start = scheme_end + 3;
    const std::string_view rest = input.substr(start);
    size_t authority_end = rest.find_first_of("/?#");
    if (authority_end == std::string_view::npos) {
        authority_end = rest.size();
    }
    const std::string_view authority = rest.substr(0, authority_end);
    const size_t at = authority.rfind('@');
    if (at == std::string_view::npos) {
        return std::string(input);
    }
    std::string out;
    out.reserve(input.size());
    out.append(input.substr(0, start));
    out.append("***");
    out.append(authority.substr(at));
    out.append(rest.substr(authority_end));
    return out;
}

std::string mask_key_values(std::string_view input) {
    const std::string lower = unicode::ascii_lower(input);
    std::string out;
    out.reserve(input.size());
    size_t index = 0;
    while (index < input.size()) {
        size_t matched = 0;
        for (const std::string_view key : kSensitiveKeys) {
            const size_t length = key.size();
            if (index + length < input.size() &&
                lower.compare(index, length, key) == 0 && input[index + length] == '=' &&
                (index == 0 || !is_word_byte(static_cast<uint8_t>(input[index - 1])))) {
                matched = length;
                break;
            }
        }
        if (matched > 0) {
            out.append(input.substr(index, matched));
            out.push_back('=');
            size_t cursor = index + matched + 1;
            while (cursor < input.size() &&
                   !is_delim(static_cast<uint8_t>(input[cursor]))) {
                ++cursor;
            }
            out.append("***");
            index = cursor;
            continue;
        }
        size_t next = index;
        char32_t cp = 0;
        if (!unicode::decode_next(input, next, cp) || next == index) {
            out.push_back(input[index]);
            ++index;
            continue;
        }
        out.append(input.substr(index, next - index));
        index = next;
    }
    return out;
}

std::string_view trim_time(std::string_view text) noexcept {
    size_t first = text.size();
    size_t last = 0;
    size_t pos = 0;
    while (pos < text.size()) {
        const size_t start = pos;
        char32_t cp = 0;
        if (!unicode::decode_next(text, pos, cp) || pos == start) {
            break;
        }
        if (!is_control(cp) && !unicode::is_whitespace(cp)) {
            if (first == text.size()) {
                first = start;
            }
            last = pos;
        }
    }
    if (first == text.size()) {
        return {};
    }
    return text.substr(first, last - first);
}

void push_token(std::string& out, std::string_view text) {
    if (text.empty()) {
        out.push_back('-');
        return;
    }
    size_t pos = 0;
    size_t count = 0;
    while (pos < text.size() && count < kMaxTokenChars) {
        char32_t cp = 0;
        if (!unicode::decode_next(text, pos, cp)) {
            break;
        }
        ++count;
        if (unicode::is_whitespace(cp) || is_control(cp) || cp == '=' || cp == '"' ||
            cp == '\\') {
            out.push_back('_');
        } else {
            unicode::append_utf8(out, cp);
        }
    }
}

std::string render_value(std::string_view text) {
    const std::string redacted = redact(text);
    std::string cleaned;
    cleaned.reserve(std::min(redacted.size(), kMaxFieldValueChars));
    size_t pos = 0;
    size_t index = 0;
    while (pos < redacted.size()) {
        if (index == kMaxFieldValueChars) {
            cleaned.append("\xE2\x80\xA6");
            break;
        }
        char32_t cp = 0;
        if (!unicode::decode_next(redacted, pos, cp)) {
            break;
        }
        ++index;
        if (cp == '\n' || cp == '\r' || cp == '\t') {
            cleaned.push_back(' ');
        } else {
            unicode::append_utf8(cleaned, cp);
        }
    }
    bool needs_quote = cleaned.empty();
    if (!needs_quote) {
        size_t scan = 0;
        while (scan < cleaned.size()) {
            char32_t cp = 0;
            if (!unicode::decode_next(cleaned, scan, cp)) {
                break;
            }
            if (unicode::is_whitespace(cp) || cp == '"' || cp == '=' || cp == '\\') {
                needs_quote = true;
                break;
            }
        }
    }
    if (!needs_quote) {
        return cleaned;
    }
    std::string quoted;
    quoted.reserve(cleaned.size() + 2);
    quoted.push_back('"');
    size_t pos2 = 0;
    while (pos2 < cleaned.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(cleaned, pos2, cp)) {
            break;
        }
        if (cp == '"') {
            quoted.append("\\\"");
        } else if (cp == '\\') {
            quoted.append("\\\\");
        } else {
            unicode::append_utf8(quoted, cp);
        }
    }
    quoted.push_back('"');
    return quoted;
}

std::string dedup_key(const Event& event) {
    std::string key;
    key.append(event.module);
    key.push_back('\x1f');
    key.append(event.code);
    for (const auto& [name, value] : event.fields) {
        key.push_back('\x1f');
        key.append(name);
        key.push_back('=');
        key.append(value);
    }
    return key;
}

}  // namespace

std::optional<Level> level_from_tag(uint8_t tag) noexcept {
    if (tag > 4) {
        return std::nullopt;
    }
    return static_cast<Level>(tag);
}

uint8_t level_tag(Level level) noexcept { return static_cast<uint8_t>(level); }

std::string_view level_str(Level level) noexcept {
    switch (level) {
        case Level::Debug:
            return "DEBUG";
        case Level::Info:
            return "INFO";
        case Level::Warn:
            return "WARN";
        case Level::Error:
            return "ERROR";
        case Level::Fatal:
            return "FATAL";
    }
    return "INFO";
}

bool level_at_least(Level minimum, Level level) noexcept {
    return static_cast<uint8_t>(level) >= static_cast<uint8_t>(minimum);
}

std::string redact(std::string_view text) {
    return mask_key_values(mask_userinfo(mask_bearer(text)));
}

std::string format_event(const Event& event) {
    const std::string_view time = trim_time(event.time_text);
    std::string line;
    line.reserve(96);
    size_t pos = 0;
    while (pos < time.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(time, pos, cp)) {
            break;
        }
        if (is_control(cp)) {
            line.push_back(' ');
        } else {
            unicode::append_utf8(line, cp);
        }
    }
    line.push_back(' ');
    line.append(level_str(event.level));
    line.push_back(' ');
    push_token(line, event.module);
    line.push_back(' ');
    push_token(line, event.code);
    const size_t field_count = std::min(event.fields.size(), kMaxFields);
    for (size_t index = 0; index < field_count; ++index) {
        line.push_back(' ');
        push_token(line, event.fields[index].first);
        line.push_back('=');
        line.append(render_value(event.fields[index].second));
    }
    return line;
}

Gate::Gate(Level min_level, int64_t dedup_window_ms)
    : min_level_(min_level), dedup_window_ms_(std::max<int64_t>(0, dedup_window_ms)) {}

std::optional<std::string> Gate::admit(const Event& event, int64_t now_ms) {
    if (!level_at_least(min_level_, event.level)) {
        return std::nullopt;
    }
    if (dedup_window_ms_ > 0) {
        const std::string key = dedup_key(event);
        auto it = last_seen_.find(key);
        if (it != last_seen_.end()) {
            const int64_t last = it->second;
            it->second = now_ms;
            if (saturating_sub(now_ms, last) < dedup_window_ms_) {
                return std::nullopt;
            }
        } else {
            last_seen_.emplace(key, now_ms);
        }
        prune(now_ms);
    }
    return format_event(event);
}

void Gate::prune(int64_t now_ms) {
    if (last_seen_.size() <= kMaxDedupEntries) {
        return;
    }
    const int64_t horizon = saturating_mul(dedup_window_ms_, 2);
    for (auto it = last_seen_.begin(); it != last_seen_.end();) {
        if (saturating_sub(now_ms, it->second) < horizon) {
            ++it;
        } else {
            it = last_seen_.erase(it);
        }
    }
    if (last_seen_.size() <= kMaxDedupEntries) {
        return;
    }
    auto oldest = last_seen_.begin();
    for (auto it = last_seen_.begin(); it != last_seen_.end(); ++it) {
        if (it->second < oldest->second) {
            oldest = it;
        }
    }
    last_seen_.erase(oldest);
}

}  // namespace diting::log
