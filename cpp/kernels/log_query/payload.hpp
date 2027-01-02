#pragma once

#include <cmath>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::log_query::payload {

inline const json::Value& empty_object() {
    static const json::Value empty = json::Value::object();
    return empty;
}

inline const json::Value& object(const json::Value& value) {
    return value.is_object() ? value : empty_object();
}

inline const json::Value& child(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr || !field->is_object()) {
        return empty_object();
    }
    return *field;
}

inline const json::Value& child_in(const json::Value& map, std::string_view key) {
    return child(map, key);
}

inline std::optional<std::string> text(const json::Value& value, std::string_view key) {
    const auto str = json::as_str(json::member(value, key));
    if (!str.has_value()) {
        return std::nullopt;
    }
    return std::string(*str);
}

inline std::string text_or_empty(const json::Value& value, std::string_view key) {
    return text(value, key).value_or(std::string());
}

inline std::optional<std::string> text_in(const json::Value& map, std::string_view key) {
    const auto str = json::as_str(json::member(map, key));
    if (!str.has_value()) {
        return std::nullopt;
    }
    return std::string(*str);
}

inline std::string text_in_or_empty(const json::Value& map, std::string_view key) {
    return text_in(map, key).value_or(std::string());
}

inline int64_t trunc_to_i64(double number) noexcept {
    if (std::isnan(number)) {
        return 0;
    }
    const double truncated = std::trunc(number);
    if (truncated >= 9223372036854775808.0) {
        return std::numeric_limits<int64_t>::max();
    }
    if (truncated < -9223372036854775808.0) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(truncated);
}

inline int64_t round_to_i64(double number) noexcept {
    if (std::isnan(number)) {
        return 0;
    }
    if (number >= 9223372036854775808.0) {
        return std::numeric_limits<int64_t>::max();
    }
    if (number <= -9223372036854775808.0) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(std::round(number));
}

inline std::optional<int64_t> integer_field(const json::Value* field) {
    if (field == nullptr) {
        return std::nullopt;
    }
    if (const auto exact = json::as_i64(*field); exact.has_value()) {
        return exact;
    }
    if (const auto number = json::as_f64(field); number.has_value()) {
        return trunc_to_i64(*number);
    }
    return std::nullopt;
}

inline std::optional<int64_t> integer(const json::Value& value, std::string_view key) {
    return integer_field(json::member(value, key));
}

inline std::optional<int64_t> integer_in(const json::Value& map, std::string_view key) {
    return integer_field(json::member(map, key));
}

inline int64_t integer_or(const json::Value& value, std::string_view key, int64_t fallback) {
    return integer(value, key).value_or(fallback);
}

inline bool flag_or(const json::Value& value, std::string_view key, bool fallback) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr) {
        return fallback;
    }
    if (field->is_boolean()) {
        return field->get<bool>();
    }
    if (field->is_number()) {
        const auto number = json::as_f64(field);
        if (number.has_value()) {
            return *number != 0.0;
        }
    }
    return fallback;
}

inline const json::Value* list(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr || !field->is_array()) {
        return nullptr;
    }
    return field;
}

inline json::Value nullable_text(const json::Value* field) {
    if (field == nullptr || field->is_null()) {
        return json::Value(nullptr);
    }
    return *field;
}

inline json::Value nullable_member(const json::Value& map, std::string_view key) {
    return nullable_text(json::member(map, key));
}

inline json::Value optional_integer(const std::optional<int64_t>& value) {
    if (!value.has_value()) {
        return json::Value(nullptr);
    }
    return json::Value(*value);
}

inline json::Value optional_text(const std::optional<std::string>& value) {
    if (!value.has_value()) {
        return json::Value(nullptr);
    }
    return json::Value(*value);
}

inline std::optional<double> number(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr) {
        return std::nullopt;
    }
    return json::as_f64(field);
}

}  // namespace diting::log_query::payload
