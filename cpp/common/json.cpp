#include "common/json.hpp"

#include <charconv>
#include <cmath>
#include <cstdio>
#include <string>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::json {
namespace {

constexpr char kHex[] = "0123456789abcdef";

void append_escaped(std::string& out, std::string_view text) {
    out.push_back('"');
    for (const char raw : text) {
        const unsigned char ch = static_cast<unsigned char>(raw);
        switch (ch) {
            case '"':
                out.append("\\\"");
                break;
            case '\\':
                out.append("\\\\");
                break;
            case '\b':
                out.append("\\b");
                break;
            case '\f':
                out.append("\\f");
                break;
            case '\n':
                out.append("\\n");
                break;
            case '\r':
                out.append("\\r");
                break;
            case '\t':
                out.append("\\t");
                break;
            default:
                if (ch < 0x20) {
                    out.append("\\u00");
                    out.push_back(kHex[(ch >> 4) & 0xF]);
                    out.push_back(kHex[ch & 0xF]);
                } else {
                    out.push_back(raw);
                }
                break;
        }
    }
    out.push_back('"');
}

void append_float(std::string& out, double number) {
    if (!std::isfinite(number)) {
        out.append("null");
        return;
    }
    const bool negative = std::signbit(number);
    const double magnitude = std::fabs(number);
    if (magnitude == 0.0) {
        out.append(negative ? "-0.0" : "0.0");
        return;
    }
    char buffer[64];
    const auto converted = std::to_chars(buffer, buffer + sizeof(buffer), magnitude);
    std::string text(buffer, converted.ptr);
    int exponent = 0;
    const size_t exp_at = text.find_first_of("eE");
    if (exp_at != std::string::npos) {
        exponent = std::stoi(text.substr(exp_at + 1));
        text.resize(exp_at);
    }
    const size_t dot_at = text.find('.');
    int fraction_digits = 0;
    if (dot_at != std::string::npos) {
        fraction_digits = static_cast<int>(text.size() - dot_at - 1);
        text.erase(dot_at, 1);
    }
    size_t first_nonzero = text.find_first_not_of('0');
    if (first_nonzero == std::string::npos) {
        out.append(negative ? "-0.0" : "0.0");
        return;
    }
    int e10 = exponent - fraction_digits;
    std::string digits = text.substr(first_nonzero);
    while (digits.size() > 1 && digits.back() == '0') {
        digits.pop_back();
        ++e10;
    }
    const int scientific_exponent = e10 + static_cast<int>(digits.size()) - 1;
    if (negative) {
        out.push_back('-');
    }
    if (scientific_exponent >= -5 && scientific_exponent <= 15) {
        if (e10 >= 0) {
            out.append(digits);
            out.append(static_cast<size_t>(e10), '0');
            out.append(".0");
        } else {
            const int point = static_cast<int>(digits.size()) + e10;
            if (point > 0) {
                out.append(digits, 0, static_cast<size_t>(point));
                out.push_back('.');
                out.append(digits, static_cast<size_t>(point), std::string::npos);
            } else {
                out.append("0.");
                out.append(static_cast<size_t>(-point), '0');
                out.append(digits);
            }
        }
        return;
    }
    out.push_back(digits[0]);
    if (digits.size() > 1) {
        out.push_back('.');
        out.append(digits, 1, std::string::npos);
    }
    out.push_back('e');
    out.push_back(scientific_exponent >= 0 ? '+' : '-');
    out.append(std::to_string(std::abs(scientific_exponent)));
}

void append_number(std::string& out, const Value& value) {
    if (value.is_number_unsigned()) {
        out.append(std::to_string(value.get<uint64_t>()));
        return;
    }
    if (value.is_number_integer()) {
        out.append(std::to_string(value.get<int64_t>()));
        return;
    }
    append_float(out, value.get<double>());
}

void append_compact(std::string& out, const Value& value) {
    if (value.is_null()) {
        out.append("null");
    } else if (value.is_boolean()) {
        out.append(value.get<bool>() ? "true" : "false");
    } else if (value.is_number()) {
        append_number(out, value);
    } else if (value.is_string()) {
        append_escaped(out, value.get_ref<const std::string&>());
    } else if (value.is_array()) {
        out.push_back('[');
        bool first = true;
        for (const auto& item : value) {
            if (!first) {
                out.push_back(',');
            }
            first = false;
            append_compact(out, item);
        }
        out.push_back(']');
    } else if (value.is_object()) {
        out.push_back('{');
        bool first = true;
        for (const auto& [key, item] : value.items()) {
            if (!first) {
                out.push_back(',');
            }
            first = false;
            append_escaped(out, key);
            out.push_back(':');
            append_compact(out, item);
        }
        out.push_back('}');
    } else {
        out.append("null");
    }
}

void append_pretty(std::string& out, const Value& value, int depth) {
    const auto indent = [&](int level) {
        out.append(static_cast<size_t>(level) * 2, ' ');
    };
    if (value.is_array()) {
        if (value.empty()) {
            out.append("[]");
            return;
        }
        out.append("[\n");
        bool first = true;
        for (const auto& item : value) {
            if (!first) {
                out.append(",\n");
            }
            first = false;
            indent(depth + 1);
            append_pretty(out, item, depth + 1);
        }
        out.push_back('\n');
        indent(depth);
        out.push_back(']');
        return;
    }
    if (value.is_object()) {
        if (value.empty()) {
            out.append("{}");
            return;
        }
        out.append("{\n");
        bool first = true;
        for (const auto& [key, item] : value.items()) {
            if (!first) {
                out.append(",\n");
            }
            first = false;
            indent(depth + 1);
            append_escaped(out, key);
            out.append(": ");
            append_pretty(out, item, depth + 1);
        }
        out.push_back('\n');
        indent(depth);
        out.push_back('}');
        return;
    }
    append_compact(out, value);
}

}  // namespace

namespace {

std::pair<size_t, size_t> line_column_at(std::string_view text, size_t index) {
    size_t line = 1;
    size_t line_start = 0;
    const size_t limit = index <= text.size() ? index : text.size();
    for (size_t i = 0; i < limit; ++i) {
        if (text[i] == '\n') {
            ++line;
            line_start = i + 1;
        }
    }
    return {line, limit - line_start + 1};
}

std::string location_text(std::string_view text, size_t index) {
    const auto [line, column] = line_column_at(text, index);
    return "line " + std::to_string(line) + " column " + std::to_string(column);
}

struct ScanOutcome {
    bool complete = false;
    bool in_string = false;
    char top = 0;
};

ScanOutcome scan_json(std::string_view text) {
    std::vector<char> stack;
    bool in_string = false;
    bool escaped = false;
    bool started = false;
    size_t index = 0;
    while (index < text.size()) {
        const char ch = text[index];
        if (in_string) {
            if (escaped) {
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == '"') {
                in_string = false;
                if (stack.empty() && started) {
                    return ScanOutcome{true, false, 0};
                }
            }
            ++index;
            continue;
        }
        if (ch == '"') {
            in_string = true;
            started = true;
            ++index;
            continue;
        }
        if (ch == '{' || ch == '[') {
            stack.push_back(ch == '{' ? '}' : ']');
            started = true;
            ++index;
            continue;
        }
        if (ch == '}' || ch == ']') {
            if (stack.empty() || stack.back() != ch) {
                break;
            }
            stack.pop_back();
            ++index;
            if (stack.empty()) {
                return ScanOutcome{true, false, 0};
            }
            continue;
        }
        if (stack.empty()) {
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                ++index;
                continue;
            }
            started = true;
            while (index < text.size()) {
                const char token = text[index];
                if (token == ' ' || token == '\t' || token == '\r' || token == '\n' ||
                    token == ',' || token == ']' || token == '}') {
                    break;
                }
                ++index;
            }
            return ScanOutcome{true, false, 0};
        }
        ++index;
    }
    return ScanOutcome{false, in_string, stack.empty() ? static_cast<char>(0) : stack.back()};
}

}  // namespace

std::string error_message(std::string_view text) {
    try {
        const auto parsed = Value::parse(text.begin(), text.end());
        (void)parsed;
    } catch (const nlohmann::json::parse_error& error) {
        const std::string detail = error.what();
        if (detail.find("expected end of input") != std::string::npos) {
            const ScanOutcome scan = scan_json(text);
            if (scan.complete) {
                size_t index = 0;
                while (index < text.size()) {
                    const char ch = text[index];
                    if (ch == '{' || ch == '[') {
                        int depth = 0;
                        bool in_string = false;
                        bool escaped = false;
                        while (index < text.size()) {
                            const char inner = text[index];
                            if (in_string) {
                                if (escaped) {
                                    escaped = false;
                                } else if (inner == '\\') {
                                    escaped = true;
                                } else if (inner == '"') {
                                    in_string = false;
                                }
                            } else if (inner == '"') {
                                in_string = true;
                            } else if (inner == '{' || inner == '[') {
                                ++depth;
                            } else if (inner == '}' || inner == ']') {
                                --depth;
                                if (depth == 0) {
                                    ++index;
                                    break;
                                }
                            }
                            ++index;
                        }
                        break;
                    }
                    if (ch == '"') {
                        ++index;
                        bool escaped = false;
                        while (index < text.size()) {
                            const char inner = text[index];
                            if (escaped) {
                                escaped = false;
                            } else if (inner == '\\') {
                                escaped = true;
                            } else if (inner == '"') {
                                ++index;
                                break;
                            }
                            ++index;
                        }
                        break;
                    }
                    if (ch != ' ' && ch != '\t' && ch != '\r' && ch != '\n') {
                        while (index < text.size() && text[index] != ' ' && text[index] != '\t' &&
                               text[index] != '\r' && text[index] != '\n') {
                            ++index;
                        }
                        break;
                    }
                    ++index;
                }
                while (index < text.size() && (text[index] == ' ' || text[index] == '\t' ||
                                               text[index] == '\r' || text[index] == '\n')) {
                    ++index;
                }
                if (index < text.size()) {
                    return "trailing characters at " + location_text(text, index);
                }
            }
        }
        if (detail.find("unexpected end of input") != std::string::npos) {
            const ScanOutcome scan = scan_json(text);
            std::string context = "a value";
            if (scan.in_string) {
                context = "a string";
            } else if (scan.top == '}') {
                context = "an object";
            } else if (scan.top == ']') {
                context = "a list";
            }
            const size_t index = text.empty() ? 0 : text.size() - 1;
            const auto [line, column] = line_column_at(text, index);
            return "EOF while parsing " + context + " at line " + std::to_string(line) +
                   " column " + std::to_string(column);
        }
        const size_t byte = error.byte == 0 ? 1 : error.byte;
        const size_t offset = byte <= text.size() ? byte - 1 : text.size();
        const std::string location = location_text(text, offset);
        if (detail.find("parsing object key") != std::string::npos) {
            return "key must be a string at " + location;
        }
        if (detail.find("object separator") != std::string::npos) {
            return "expected `:` at " + location;
        }
        return "expected value at " + location;
    } catch (...) {
        return "invalid JSON";
    }
    return "invalid JSON";
}

std::optional<Value> parse(std::string_view text) noexcept {
    if (!unicode::is_valid_utf8(text)) {
        return std::nullopt;
    }
    if (text.size() >= 3 && static_cast<unsigned char>(text[0]) == 0xEF &&
        static_cast<unsigned char>(text[1]) == 0xBB &&
        static_cast<unsigned char>(text[2]) == 0xBF) {
        return std::nullopt;
    }
    if (text.find('\0') != std::string_view::npos) {
        return std::nullopt;
    }
    try {
        auto parsed = Value::parse(text.begin(), text.end(), nullptr, false);
        if (parsed.is_discarded()) {
            return std::nullopt;
        }
        return parsed;
    } catch (...) {
        return std::nullopt;
    }
}

std::string dump(const Value& value) {
    std::string out;
    append_compact(out, value);
    return out;
}

std::string dump_pretty(const Value& value) {
    std::string out;
    append_pretty(out, value, 0);
    return out;
}

std::string value_to_string(const Value& value) {
    return dump(value);
}

const Value* member(const Value& value, std::string_view key) noexcept {
    if (!value.is_object()) {
        return nullptr;
    }
    const auto it = value.find(std::string(key));
    if (it == value.end()) {
        return nullptr;
    }
    return &(*it);
}

const Value* member(const Value* value, std::string_view key) noexcept {
    return value == nullptr ? nullptr : member(*value, key);
}

bool equal(const Value& left, const Value& right) noexcept {
    if (left.is_null() || right.is_null()) {
        return left.is_null() && right.is_null();
    }
    if (left.is_boolean() || right.is_boolean()) {
        return left.is_boolean() && right.is_boolean() && left.get<bool>() == right.get<bool>();
    }
    if (left.is_number() || right.is_number()) {
        if (!left.is_number() || !right.is_number()) {
            return false;
        }
        const bool left_float = left.is_number_float();
        const bool right_float = right.is_number_float();
        if (left_float != right_float) {
            return false;
        }
        if (left_float) {
            return left.get<double>() == right.get<double>();
        }
        const bool left_unsigned = left.is_number_unsigned();
        const bool right_unsigned = right.is_number_unsigned();
        if (left_unsigned && right_unsigned) {
            return left.get<uint64_t>() == right.get<uint64_t>();
        }
        if (!left_unsigned && !right_unsigned) {
            return left.get<int64_t>() == right.get<int64_t>();
        }
        const uint64_t unsigned_value =
            left_unsigned ? left.get<uint64_t>() : right.get<uint64_t>();
        const int64_t signed_value = left_unsigned ? right.get<int64_t>() : left.get<int64_t>();
        return signed_value >= 0 &&
               unsigned_value == static_cast<uint64_t>(signed_value);
    }
    if (left.is_string() || right.is_string()) {
        return left.is_string() && right.is_string() &&
               left.get_ref<const std::string&>() == right.get_ref<const std::string&>();
    }
    if (left.is_array() || right.is_array()) {
        if (!left.is_array() || !right.is_array() || left.size() != right.size()) {
            return false;
        }
        for (size_t i = 0; i < left.size(); ++i) {
            if (!equal(left[i], right[i])) {
                return false;
            }
        }
        return true;
    }
    if (left.is_object() || right.is_object()) {
        if (!left.is_object() || !right.is_object() || left.size() != right.size()) {
            return false;
        }
        auto left_it = left.begin();
        auto right_it = right.begin();
        for (; left_it != left.end(); ++left_it, ++right_it) {
            if (left_it.key() != right_it.key() || !equal(left_it.value(), right_it.value())) {
                return false;
            }
        }
        return true;
    }
    return false;
}

std::optional<bool> as_bool(const Value* value) noexcept {
    if (value == nullptr || !value->is_boolean()) {
        return std::nullopt;
    }
    return value->get<bool>();
}

std::optional<std::string_view> as_str(const Value* value) noexcept {
    if (value == nullptr || !value->is_string()) {
        return std::nullopt;
    }
    return std::string_view(value->get_ref<const std::string&>());
}

std::optional<int64_t> as_i64(const Value& value) noexcept {
    if (value.is_number_unsigned()) {
        const uint64_t number = value.get<uint64_t>();
        if (number > static_cast<uint64_t>(INT64_MAX)) {
            return std::nullopt;
        }
        return static_cast<int64_t>(number);
    }
    if (value.is_number_integer()) {
        return value.get<int64_t>();
    }
    return std::nullopt;
}

std::optional<int64_t> as_i64(const Value* value) noexcept {
    if (value == nullptr) {
        return std::nullopt;
    }
    return as_i64(*value);
}

std::optional<uint64_t> as_u64(const Value* value) noexcept {
    if (value == nullptr || !value->is_number_integer()) {
        return std::nullopt;
    }
    if (value->is_number_unsigned()) {
        return value->get<uint64_t>();
    }
    const int64_t number = value->get<int64_t>();
    if (number < 0) {
        return std::nullopt;
    }
    return static_cast<uint64_t>(number);
}

std::optional<double> as_f64(const Value* value) noexcept {
    if (value == nullptr || !value->is_number()) {
        return std::nullopt;
    }
    return value->get<double>();
}

bool is_object(const Value* value) noexcept {
    return value != nullptr && value->is_object();
}

bool is_array(const Value* value) noexcept {
    return value != nullptr && value->is_array();
}

bool is_string(const Value* value) noexcept {
    return value != nullptr && value->is_string();
}

bool is_number(const Value* value) noexcept {
    return value != nullptr && value->is_number();
}

bool is_boolean(const Value* value) noexcept {
    return value != nullptr && value->is_boolean();
}

bool is_null(const Value* value) noexcept {
    return value == nullptr || value->is_null();
}

}  // namespace diting::json
