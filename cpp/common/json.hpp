#pragma once

#include <nlohmann/json.hpp>

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace diting::json {

using Value = nlohmann::json;

std::optional<Value> parse(std::string_view text) noexcept;
std::string error_message(std::string_view text);
std::string dump(const Value& value);
std::string dump_pretty(const Value& value);
std::string value_to_string(const Value& value);

const Value* member(const Value& value, std::string_view key) noexcept;
const Value* member(const Value* value, std::string_view key) noexcept;

bool equal(const Value& left, const Value& right) noexcept;

std::optional<bool> as_bool(const Value* value) noexcept;
std::optional<std::string_view> as_str(const Value* value) noexcept;
std::optional<int64_t> as_i64(const Value& value) noexcept;
std::optional<int64_t> as_i64(const Value* value) noexcept;
std::optional<uint64_t> as_u64(const Value* value) noexcept;
std::optional<double> as_f64(const Value* value) noexcept;

bool is_object(const Value* value) noexcept;
bool is_array(const Value* value) noexcept;
bool is_string(const Value* value) noexcept;
bool is_number(const Value* value) noexcept;
bool is_boolean(const Value* value) noexcept;
bool is_null(const Value* value) noexcept;

}  // namespace diting::json
