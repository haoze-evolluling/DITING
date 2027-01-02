#pragma once

#include <cstdint>

namespace diting::schedule {

inline constexpr int64_t kDayMs = 86'400'000;
inline constexpr int64_t kMinuteMs = 60'000;
inline constexpr int64_t kHourMs = 3'600'000;

struct Civil {
    int64_t days = 0;
    int64_t year = 0;
    int64_t month = 0;
    int64_t day = 0;
    int64_t hour = 0;
    int64_t minute = 0;
    int64_t weekday = 0;
    int64_t minute_of_day = 0;
};

int64_t sat_add(int64_t left, int64_t right) noexcept;
int64_t sat_sub(int64_t left, int64_t right) noexcept;
int64_t sat_mul(int64_t left, int64_t right) noexcept;
int64_t rem_euclid(int64_t value, int64_t divisor) noexcept;

Civil civil_from_days(int64_t days) noexcept;
int64_t days_from_civil(int64_t year, int64_t month, int64_t day) noexcept;
Civil split(int64_t ms) noexcept;
int64_t epoch_ms(int64_t days, int64_t minute_of_day) noexcept;

}  // namespace diting::schedule
