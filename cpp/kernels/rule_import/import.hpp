#pragma once

#include <stdexcept>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::rule_import {

struct ImportError : std::runtime_error {
    using std::runtime_error::runtime_error;
};

json::Value run(const json::Value& request);
json::Value run_request(std::string_view payload);

}  // namespace diting::rule_import
