#include "kernels/backup/value.hpp"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdlib>
#include <limits>
#include <set>

#include "common/unicode.hpp"

namespace diting::backup::value {
namespace {

bool string_byte_less(const std::string& left, const std::string& right) {
    return left < right;
}

std::string flat_signature(const json::Value& value);

std::string signature_of_entries(const json::Value& object, bool skip_id) {
    std::vector<std::pair<std::string, const json::Value*>> entries;
    entries.reserve(object.size());
    for (auto it = object.begin(); it != object.end(); ++it) {
        if (skip_id && it.key() == "id") {
            continue;
        }
        entries.emplace_back(it.key(), &it.value());
    }
    std::sort(entries.begin(), entries.end(),
              [](const auto& left, const auto& right) { return left.first < right.first; });
    std::string out = "{";
    bool first = true;
    for (const auto& [key, item] : entries) {
        if (!first) {
            out.push_back(',');
        }
        first = false;
        out.append(key);
        out.push_back(':');
        out.append(flat_signature(*item));
    }
    out.push_back('}');
    return out;
}

std::string flat_signature(const json::Value& value) {
    if (value.is_object()) {
        return signature_of_entries(value, false);
    }
    if (value.is_array()) {
        std::string out = "[";
        bool first = true;
        for (const auto& item : value) {
            if (!first) {
                out.push_back(',');
            }
            first = false;
            out.append(flat_signature(item));
        }
        out.push_back(']');
        return out;
    }
    if (value.is_string()) {
        return value.get_ref<const std::string&>();
    }
    return json::dump(value);
}

void append_underscores_for_utf16(std::string& out, char32_t cp) {
    if (cp <= 0x7F) {
        const char ch = static_cast<char>(cp);
        if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
            out.push_back(ch);
        } else {
            out.push_back('_');
        }
        return;
    }
    if (cp > 0xFFFF) {
        out.append("__");
    } else {
        out.push_back('_');
    }
}

}  // namespace

const json::Value* get(const json::Value& value, std::string_view key) {
    return json::member(value, key);
}

std::optional<std::string> text(const json::Value& value, std::string_view key) {
    const auto item = get(value, key);
    const auto str = json::as_str(item);
    if (!str.has_value()) {
        return std::nullopt;
    }
    return std::string(*str);
}

std::optional<std::string> trimmed(const json::Value& value, std::string_view key) {
    const auto raw = text(value, key);
    if (!raw.has_value()) {
        return std::nullopt;
    }
    const std::string_view view = unicode::trim(*raw);
    if (view.empty()) {
        return std::nullopt;
    }
    return std::string(view);
}

std::optional<bool> boolean(const json::Value& value, std::string_view key) {
    return json::as_bool(get(value, key));
}

std::optional<bool> truthy(const json::Value& value, std::string_view key) {
    const auto item = get(value, key);
    if (item == nullptr) {
        return std::nullopt;
    }
    if (item->is_boolean()) {
        return item->get<bool>();
    }
    if (item->is_number()) {
        const auto number_value = json::as_i64(*item);
        if (number_value.has_value()) {
            return *number_value != 0;
        }
    }
    return std::nullopt;
}

std::optional<int64_t> integer(const json::Value& value, std::string_view key) {
    return json::as_i64(get(value, key));
}

std::optional<double> number(const json::Value& value, std::string_view key) {
    return json::as_f64(get(value, key));
}

const json::Value* list(const json::Value& value, std::string_view key) {
    const auto item = get(value, key);
    if (item == nullptr || !item->is_array()) {
        return nullptr;
    }
    return item;
}

json::Value array(const json::Value& value, std::string_view key) {
    const auto* items = list(value, key);
    if (items == nullptr) {
        return json::Value::array();
    }
    return *items;
}

std::vector<std::string> string_set_keys(const json::Value& value) {
    std::set<std::string> keys;
    if (value.is_array()) {
        for (const auto& item : value) {
            if (!item.is_string()) {
                continue;
            }
            const std::string& raw = item.get_ref<const std::string&>();
            const std::string_view view = unicode::trim(raw);
            if (!view.empty()) {
                keys.emplace(view);
            }
        }
    } else if (value.is_object()) {
        for (auto it = value.begin(); it != value.end(); ++it) {
            const std::string_view view = unicode::trim(it.key());
            if (!view.empty()) {
                keys.emplace(view);
            }
        }
    }
    return std::vector<std::string>(keys.begin(), keys.end());
}

json::Value sorted_strings(const json::Value& value) {
    json::Value out = json::Value::array();
    for (const std::string& item : string_set_keys(value)) {
        out.push_back(item);
    }
    return out;
}

bool same_string_set(const json::Value& left, const json::Value& right) {
    return string_set_keys(left) == string_set_keys(right);
}

std::string config_signature(const json::Value& value) {
    if (value.is_object()) {
        return signature_of_entries(value, true);
    }
    return flat_signature(value);
}

std::string slug_of(std::string_view value) {
    const std::string lowered = unicode::to_lower(unicode::trim(value));
    std::string output;
    size_t pos = 0;
    while (pos < lowered.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(lowered, pos, cp)) {
            cp = 0xFFFD;
        }
        append_underscores_for_utf16(output, cp);
    }
    if (output.empty()) {
        return "provider";
    }
    return output;
}

std::optional<double> parse_f64(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    bool negative = false;
    if (text[index] == '+' || text[index] == '-') {
        negative = text[index] == '-';
        ++index;
    }
    if (index >= text.size()) {
        return std::nullopt;
    }
    std::string lowered;
    lowered.reserve(text.size() - index);
    for (size_t i = index; i < text.size(); ++i) {
        lowered.push_back(static_cast<char>(
            std::tolower(static_cast<unsigned char>(text[i]))));
    }
    if (lowered == "inf" || lowered == "infinity") {
        return negative ? -std::numeric_limits<double>::infinity()
                        : std::numeric_limits<double>::infinity();
    }
    if (lowered == "nan") {
        return std::numeric_limits<double>::quiet_NaN();
    }
    bool seen_digit = false;
    bool seen_dot = false;
    bool seen_exp = false;
    bool exp_digits = false;
    for (size_t i = index; i < text.size(); ++i) {
        const char ch = text[i];
        if (ch >= '0' && ch <= '9') {
            seen_digit = true;
            if (seen_exp) {
                exp_digits = true;
            }
            continue;
        }
        if (ch == '.') {
            if (seen_dot || seen_exp) {
                return std::nullopt;
            }
            seen_dot = true;
            continue;
        }
        if (ch == 'e' || ch == 'E') {
            if (seen_exp || !seen_digit) {
                return std::nullopt;
            }
            seen_exp = true;
            exp_digits = false;
            if (i + 1 < text.size() && (text[i + 1] == '+' || text[i + 1] == '-')) {
                ++i;
            }
            continue;
        }
        return std::nullopt;
    }
    if (!seen_digit || (seen_exp && !exp_digits)) {
        return std::nullopt;
    }
    std::string canonical(text);
    canonical.push_back('\0');
    char* end = nullptr;
    const double parsed = std::strtod(canonical.c_str(), &end);
    if (end == nullptr || end != canonical.c_str() + text.size()) {
        return std::nullopt;
    }
    return parsed;
}

std::optional<double> decimal(const json::Value& value, std::string_view key) {
    const auto item = get(value, key);
    if (item == nullptr) {
        return std::nullopt;
    }
    double result = 0.0;
    if (item->is_number()) {
        const auto as_double = json::as_f64(item);
        if (!as_double.has_value()) {
            return std::nullopt;
        }
        result = *as_double;
    } else if (item->is_string()) {
        const auto parsed = parse_f64(item->get_ref<const std::string&>());
        if (!parsed.has_value()) {
            return std::nullopt;
        }
        result = *parsed;
    } else {
        return std::nullopt;
    }
    if (result < 0.0) {
        return 0.0;
    }
    if (result > 1.0) {
        return 1.0;
    }
    return result;
}

int64_t f64_trunc_to_i64(double value) noexcept {
    if (std::isnan(value)) {
        return 0;
    }
    if (value >= 9223372036854775808.0) {
        return std::numeric_limits<int64_t>::max();
    }
    if (value <= -9223372036854775808.0) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(std::trunc(value));
}

int64_t f64_round_to_i64(double value) noexcept {
    if (std::isnan(value)) {
        return 0;
    }
    if (value >= 9223372036854775808.0) {
        return std::numeric_limits<int64_t>::max();
    }
    if (value <= -9223372036854775808.0) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(std::round(value));
}

json::Value round_opacity(double value) {
    const double rounded = std::round(value * 100.0) / 100.0;
    return json::Value(rounded);
}

}  // namespace diting::backup::value
