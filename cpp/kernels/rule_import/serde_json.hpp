#pragma once

#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::rule_import {

std::optional<json::Value> parse_serde_json(std::string_view input, std::string& error);
bool valid_utf8(std::string_view text);

}  // namespace diting::rule_import
