#pragma once

#include <cstdint>
#include <optional>
#include <string_view>

#include "common/json.hpp"

namespace diting::recognition {

constexpr int64_t kMaxSponsorCount = 9999;

json::Value plan();
bool is_avatar_file_name(std::string_view name);
json::Value parse_members(std::string_view raw);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::recognition
