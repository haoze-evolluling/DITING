#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::notification {

struct Stats {
    int64_t total = 0;
    int64_t passed = 0;
    int64_t filtered = 0;
    int64_t failed = 0;
    int64_t cached = 0;
    int64_t rewritten = 0;
};

std::optional<std::string> compose(std::string_view items, std::string_view labels_json,
                                   const Stats& stats, bool with_speed, int64_t tx_bps,
                                   int64_t rx_bps);
std::string format_number(int64_t value);
std::string format_rates(int64_t tx_bps, int64_t rx_bps);
std::vector<std::string> stats_items(std::string_view raw, bool has_raw, bool legacy_speed);
std::string running_text(std::string_view custom, std::string_view mode_default,
                         std::string_view fallback);

}  // namespace diting::notification
