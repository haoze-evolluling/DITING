#pragma once

#include <expected>
#include <string>

#include "common/json.hpp"
#include "kernels/backup/groups.hpp"

namespace diting::backup::export_values {

std::expected<json::Value, const char*> build(Group group, const json::Value& source);
std::string normalize_kind(const json::Value* value);
std::string normalize_source(const json::Value* value);

}  // namespace diting::backup::export_values
