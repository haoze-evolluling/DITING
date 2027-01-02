#pragma once

#include <cmath>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::payload {

inline const json::Value& empty_object() {
    static const json::Value empty = json::Value::object();
    return empty;
}

inline const json::Value& child_object(const json::Value& value, std::string_view key) {
    const json::Value* child = json::member(value, key);
    if (child == nullptr || !child->is_object()) {
        return empty_object();
    }
    return *child;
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

inline int64_t trunc_to_i64(double number) noexcept {
    if (std::isnan(number)) {
        return 0;
    }
    const double truncated = std::trunc(number);
    if (truncated >= 9223372036854775808.0) {
        return INT64_MAX;
    }
    if (truncated < -9223372036854775808.0) {
        return INT64_MIN;
    }
    return static_cast<int64_t>(truncated);
}

inline std::optional<int64_t> integer(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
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

inline int64_t integer_or(const json::Value& value, std::string_view key, int64_t fallback) {
    return integer(value, key).value_or(fallback);
}

inline std::optional<bool> flag(const json::Value* value) {
    if (value == nullptr) {
        return std::nullopt;
    }
    if (value->is_boolean()) {
        return value->get<bool>();
    }
    if (value->is_number()) {
        const auto number = json::as_f64(value);
        if (number.has_value()) {
            return *number != 0.0;
        }
    }
    return std::nullopt;
}

inline bool flag_or(const json::Value& value, std::string_view key, bool fallback) {
    return flag(json::member(value, key)).value_or(fallback);
}

inline const json::Value* list(const json::Value& value, std::string_view key) {
    const json::Value* field = json::member(value, key);
    if (field == nullptr || !field->is_array()) {
        return nullptr;
    }
    return field;
}

}  // namespace diting::payload
