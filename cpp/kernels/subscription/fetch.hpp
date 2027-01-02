#pragma once

#include "common/json.hpp"

namespace diting::subscription {

json::Value fetch_targets(const json::Value& request);
json::Value fetch_verdict(const json::Value& request);
json::Value fetch_headers(const json::Value& request);

}  // namespace diting::subscription
