#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

namespace diting::unicode {

bool is_valid_utf8(std::string_view text) noexcept;
bool decode_next(std::string_view text, size_t& pos, char32_t& cp) noexcept;
void append_utf8(std::string& out, char32_t cp);

bool is_whitespace(char32_t cp) noexcept;
std::string_view trim(std::string_view text) noexcept;
std::vector<std::string_view> split_whitespace(std::string_view text);

std::string to_lower(std::string_view text);
std::string to_lower_char(char32_t cp);
std::string to_upper(std::string_view text);
std::string ascii_lower(std::string_view text);
std::string ascii_upper(std::string_view text);

int compare_utf16(std::string_view left, std::string_view right);

}  // namespace diting::unicode
