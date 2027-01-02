#pragma once

#include <cstdint>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/log_query/payload.hpp"

namespace diting::log_query::util {

inline int64_t i(const json::Value& map, std::string_view key) {
    return payload::integer_in(map, key).value_or(0);
}

inline double n(const json::Value& map, std::string_view key) {
    const json::Value* field = json::member(map, key);
    if (field == nullptr) {
        return 0.0;
    }
    return json::as_f64(field).value_or(0.0);
}

inline std::string s(const json::Value& map, std::string_view key) {
    return payload::text_in_or_empty(map, key);
}

inline bool b(const json::Value& map, std::string_view key) {
    return json::as_bool(json::member(map, key)).value_or(false);
}

inline const json::Value& child(const json::Value& request, std::string_view key) {
    return payload::child(request, key);
}

inline const json::Value& names(const json::Value& request) {
    return child(request, "names");
}

inline std::string resolved_name(const json::Value& request, std::string_view id) {
    return payload::text_in_or_empty(names(request), id);
}

inline int dart_cmp(std::string_view left, std::string_view right) {
    return unicode::compare_utf16(left, right);
}

inline double percent(int64_t part, int64_t total) {
    if (total == 0) {
        return 0.0;
    }
    return static_cast<double>(part) / static_cast<double>(total);
}

}  // namespace diting::log_query::util
