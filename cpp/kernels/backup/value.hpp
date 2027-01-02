#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::backup::value {

const json::Value* get(const json::Value& value, std::string_view key);
std::optional<std::string> text(const json::Value& value, std::string_view key);
std::optional<std::string> trimmed(const json::Value& value, std::string_view key);
std::optional<bool> boolean(const json::Value& value, std::string_view key);
std::optional<bool> truthy(const json::Value& value, std::string_view key);
std::optional<int64_t> integer(const json::Value& value, std::string_view key);
std::optional<double> number(const json::Value& value, std::string_view key);
const json::Value* list(const json::Value& value, std::string_view key);
json::Value array(const json::Value& value, std::string_view key);

std::vector<std::string> string_set_keys(const json::Value& value);
json::Value sorted_strings(const json::Value& value);
bool same_string_set(const json::Value& left, const json::Value& right);

std::string config_signature(const json::Value& value);
std::string slug_of(std::string_view value);
std::optional<double> parse_f64(std::string_view text);
std::optional<double> decimal(const json::Value& value, std::string_view key);
json::Value round_opacity(double value);
int64_t f64_trunc_to_i64(double value) noexcept;
int64_t f64_round_to_i64(double value) noexcept;

}  // namespace diting::backup::value
