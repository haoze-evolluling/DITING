#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string_view>

namespace diting::probe {

bool is_space_byte(char value);
bool is_space_cp(char32_t cp);
bool is_line_terminator_cp(char32_t cp);
bool is_any_cp(char32_t cp);

size_t line_limit(std::string_view text, size_t start);

struct TimeMatch {
    std::string_view value;
    size_t end = 0;
};

std::optional<TimeMatch> find_time_after(std::string_view text, size_t start, size_t limit);

struct ReplyPrefix {
    std::string_view address;
    std::string_view sequence;
    size_t after_sequence = 0;
    size_t line_limit = 0;
};

std::optional<ReplyPrefix> match_reply_prefix_at(std::string_view text, size_t start);

std::optional<int32_t> parse_i32_text(std::string_view text);
std::optional<double> parse_f64_text(std::string_view text);

}  // namespace diting::probe
