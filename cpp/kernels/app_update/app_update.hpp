#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::app_update {

bool is_newer_version(std::string_view remote, std::string_view current);
json::Value parse_latest_release(std::string_view payload, std::string_view current_version);
json::Value status_message(int64_t status, std::string_view body);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::app_update
