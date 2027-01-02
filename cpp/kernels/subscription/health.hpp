#pragma once

#include <optional>
#include <string_view>

#include "common/json.hpp"

namespace diting::subscription {

const char* health_classify(std::string_view import_state, int64_t rule_count,
                            int64_t last_updated,
                            std::optional<std::string_view> last_result) noexcept;
json::Value health_classify_request(const json::Value& request);
json::Value health_summary_request(const json::Value& request);

}  // namespace diting::subscription
