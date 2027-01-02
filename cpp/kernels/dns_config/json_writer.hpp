#pragma once

#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::dns_config::json_writer {

inline void string(std::string& out, std::string_view value) {
    out.append(json::dump(json::Value(std::string(value))));
}

inline void key(std::string& out, std::string_view name) {
    string(out, name);
    out.push_back(':');
}

inline void comma(std::string& out, bool& first) {
    if (!first) {
        out.push_back(',');
    }
    first = false;
}

inline void field_string(std::string& out, bool& first, std::string_view name,
                         std::string_view value) {
    comma(out, first);
    key(out, name);
    string(out, value);
}

inline void field_bool(std::string& out, bool& first, std::string_view name, bool value) {
    comma(out, first);
    key(out, name);
    out.append(value ? "true" : "false");
}

inline void field_i32(std::string& out, bool& first, std::string_view name, int32_t value) {
    comma(out, first);
    key(out, name);
    out.append(std::to_string(value));
}

inline void field_raw(std::string& out, bool& first, std::string_view name,
                      std::string_view raw) {
    comma(out, first);
    key(out, name);
    out.append(raw);
}

inline void append_strings(std::string& out, const std::vector<std::string>& values) {
    out.push_back('[');
    bool first = true;
    for (const auto& value : values) {
        comma(out, first);
        string(out, value);
    }
    out.push_back(']');
}

}  // namespace diting::dns_config::json_writer
