#pragma once

#include <optional>

#include "common/json.hpp"

namespace diting::cleanup {

json::Value plan();
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::cleanup
