#pragma once

#include <optional>
#include <string>
#include <string_view>

namespace diting::rule_import {

std::optional<std::string> read_file_to_string(const std::string& path, std::string& error);
bool write_file_bytes(const std::string& path, std::string_view bytes, std::string& error);

}  // namespace diting::rule_import
