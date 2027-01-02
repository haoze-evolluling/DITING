#pragma once

#include <optional>

#include "common/json.hpp"

namespace diting::subscription {

std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::subscription
