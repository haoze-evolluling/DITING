#pragma once

#include <array>
#include <cstdint>
#include <string_view>

namespace diting::log {

inline constexpr int32_t kDefaultLogRetentionDays = 7;
inline constexpr int32_t kMaxLogRetentionDays = 30;
inline constexpr int32_t kDefaultTrafficRetentionDays = 30;
inline constexpr int32_t kMaxTrafficRetentionDays = 90;
inline constexpr int64_t kDayMs = 24 * 60 * 60 * 1000;
inline constexpr int64_t kRetentionBatchRows = 5000;
inline constexpr std::array<std::string_view, 4> kPrunedTables = {
    "dns_log",
    "http_request_log",
    "dns_race_log",
    "bootstrap_log",
};
inline constexpr std::string_view kTrafficTable = "app_traffic_daily";

struct StoredDays {
    bool present = false;
    int32_t value = 0;

    static StoredDays with_value(int32_t stored) noexcept { return {true, stored}; }
    static StoredDays absent() noexcept { return {false, 0}; }
    bool operator==(const StoredDays&) const = default;
};

struct RetentionPlan {
    int32_t log_days = 0;
    int64_t log_cutoff_ms = 0;
    int32_t traffic_days = 0;
    int64_t traffic_cutoff_ms = 0;
    bool operator==(const RetentionPlan&) const = default;
};

RetentionPlan retention_plan(StoredDays log_days, StoredDays traffic_days, int64_t now_ms);

}  // namespace diting::log
