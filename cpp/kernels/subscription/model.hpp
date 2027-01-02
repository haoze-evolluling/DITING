#pragma once

#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::subscription {

const char* source_type(std::optional<std::string_view> value) noexcept;
const char* kind(std::optional<std::string_view> value);
const char* import_state(std::optional<std::string_view> value) noexcept;
const char* auto_update_status(std::optional<std::string_view> value) noexcept;

json::Value record_from_row(const json::Value& row);
json::Value group_from_row(const json::Value& row);
json::Value item_from_row(const json::Value& row);
std::optional<std::string> local_name_of(std::string_view uri);

json::Value prepare_add(const json::Value& request);
json::Value prepare_edit(const json::Value& request);
json::Value prepare_mirror(const json::Value& request);
json::Value rows(const json::Value& request, std::string_view table);

}  // namespace diting::subscription
