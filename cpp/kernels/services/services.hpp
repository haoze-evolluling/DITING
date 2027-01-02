#pragma once

#include <optional>

#include "common/json.hpp"

namespace diting::services {

std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::services
