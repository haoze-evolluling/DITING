#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::rule_store {

const json::Value* get(const json::Value& value, std::string_view key);
std::optional<std::string> text(const json::Value& value, std::string_view key);
std::optional<std::string_view> text_ref(const json::Value& value, std::string_view key);
std::optional<bool> flag(const json::Value& value, std::string_view key);
std::optional<int64_t> integer(const json::Value& value, std::string_view key);
const json::Value* list(const json::Value& value, std::string_view key);

}  // namespace diting::rule_store
