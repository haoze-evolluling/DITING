#pragma once

#include <cstdint>
#include <optional>

#include "common/json.hpp"

namespace diting::schedule {

std::optional<json::Value> evaluate(const json::Value& request);
std::optional<json::Value> handle_operation(const json::Value& request);
json::Value evaluate_rules(int64_t now_ms, const json::Value& document);

}  // namespace diting::schedule
