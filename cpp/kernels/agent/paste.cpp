#include "kernels/agent/agent.hpp"

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"

namespace diting::agent {
namespace {

bool is_key_char(char ch) {
    return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') ||
           (ch >= '0' && ch <= '9') || ch == '_' || ch == '-';
}

bool starts_with(std::string_view text, size_t pos, std::string_view prefix) {
    return pos + prefix.size() <= text.size() &&
           text.substr(pos, prefix.size()) == prefix;
}

bool is_url_stop(char32_t cp) {
    if (unicode::is_whitespace(cp)) {
        return true;
    }
    return cp == ',' || cp == ';' || cp == '"' || cp == '\'' || cp == '(' || cp == ')';
}

std::optional<std::string_view> find_url(std::string_view text) {
    for (size_t index = 0; index < text.size(); ++index) {
        size_t prefix = 0;
        if (starts_with(text, index, "https://")) {
            prefix = 8;
        } else if (starts_with(text, index, "http://")) {
            prefix = 7;
        } else {
            continue;
        }
        size_t pos = index + prefix;
        const size_t start = pos;
        while (pos < text.size()) {
            size_t next = pos;
            char32_t cp = 0;
            if (!unicode::decode_next(text, next, cp)) {
                break;
            }
            if (is_url_stop(cp)) {
                break;
            }
            pos = next;
        }
        if (pos > start) {
            return text.substr(index, pos - index);
        }
    }
    return std::nullopt;
}

size_t key_run(std::string_view text, size_t start) {
    size_t pos = start;
    while (pos < text.size() && is_key_char(text[pos])) {
        ++pos;
    }
    return pos - start;
}

std::optional<std::string_view> find_key(std::string_view text) {
    for (size_t index = 0; index < text.size(); ++index) {
        if (starts_with(text, index, "sk-")) {
            const size_t run = key_run(text, index + 3);
            if (run >= 16) {
                return text.substr(index, 3 + run);
            }
        }
        if (starts_with(text, index, "Bearer")) {
            size_t pos = index + 6;
            bool spaced = false;
            while (pos < text.size()) {
                size_t next = pos;
                char32_t cp = 0;
                if (!unicode::decode_next(text, next, cp)) {
                    break;
                }
                if (!unicode::is_whitespace(cp)) {
                    break;
                }
                pos = next;
                spaced = true;
            }
            if (spaced) {
                const size_t run = key_run(text, pos);
                if (run >= 32) {
                    return text.substr(index, pos - index + run);
                }
            }
        }
        const size_t run = key_run(text, index);
        if (run >= 32) {
            return text.substr(index, run);
        }
    }
    return std::nullopt;
}

std::string remove_first(std::string_view text, std::string_view needle) {
    if (needle.empty()) {
        return std::string(text);
    }
    const size_t found = text.find(needle);
    if (found == std::string_view::npos) {
        return std::string(text);
    }
    std::string out;
    out.reserve(text.size() - needle.size());
    out.append(text.substr(0, found));
    out.append(text.substr(found + needle.size()));
    return out;
}

std::string strip_trailing_slashes(std::string_view value) {
    size_t end = value.size();
    while (end > 0 && value[end - 1] == '/') {
        --end;
    }
    return std::string(value.substr(0, end));
}

std::optional<PasteResult> parse_json_config(std::string_view text) {
    const auto decoded = json::parse(text);
    if (!decoded.has_value() || !decoded->is_object()) {
        return std::nullopt;
    }
    const auto read = [&](std::initializer_list<std::string_view> keys) {
        for (const auto key : keys) {
            const json::Value* field = json::member(*decoded, key);
            if (field != nullptr && field->is_string()) {
                const std::string& value = field->get_ref<const std::string&>();
                if (!unicode::trim(value).empty()) {
                    return value;
                }
            }
        }
        return std::string();
    };
    const std::string key = read({"apiKey", "api_key", "key"});
    const std::string url = read({"baseUrl", "base_url", "url"});
    const std::string model = read({"model"});
    if (key.empty() && url.empty() && model.empty()) {
        return std::nullopt;
    }
    PasteResult result;
    result.kind = PasteKind::Json;
    if (!url.empty()) {
        result.base_url = sanitize(url);
    }
    if (!key.empty()) {
        result.api_key = sanitize(key);
    }
    if (!model.empty()) {
        result.model = sanitize(model);
    }
    return result;
}

}  // namespace

std::string sanitize(std::string_view input) {
    std::string cleaned;
    cleaned.reserve(input.size());
    for (const char ch : input) {
        if (ch == '\r' || ch == '\n' || ch == '\t' || ch == ' ') {
            continue;
        }
        cleaned.push_back(ch);
    }
    const std::string_view trimmed = unicode::trim(cleaned);
    return std::string(trimmed);
}

PasteResult parse_paste(std::string_view raw) {
    const std::string_view text = unicode::trim(raw);
    if (text.empty()) {
        PasteResult empty;
        empty.kind = PasteKind::Empty;
        return empty;
    }
    if (text.front() == '{' && text.back() == '}') {
        if (const auto parsed = parse_json_config(text); parsed.has_value()) {
            return *parsed;
        }
    }
    std::optional<std::string> found_url;
    if (const auto match = find_url(text); match.has_value()) {
        found_url = strip_trailing_slashes(*match);
    }
    const std::string text_without_url =
        found_url.has_value() ? remove_first(text, *found_url) : std::string(text);
    std::optional<std::string> found_key;
    if (const auto match = find_key(text_without_url); match.has_value()) {
        found_key = unicode::trim(remove_first(*match, "Bearer "));
    }
    if (found_url.has_value() && found_key.has_value() && !found_key->empty()) {
        PasteResult result;
        result.kind = PasteKind::Both;
        result.base_url = sanitize(*found_url);
        result.api_key = sanitize(*found_key);
        return result;
    }
    if (found_url.has_value()) {
        size_t lines = 1;
        for (const char ch : text) {
            if (ch == '\n') {
                ++lines;
            }
        }
        if (lines <= 2 && text.find("sk-") == std::string_view::npos) {
            PasteResult result;
            result.kind = PasteKind::BaseUrl;
            result.base_url = sanitize(*found_url);
            return result;
        }
    }
    PasteResult result;
    result.kind = PasteKind::Key;
    result.api_key = sanitize(remove_first(text, "Bearer "));
    return result;
}

}  // namespace diting::agent
