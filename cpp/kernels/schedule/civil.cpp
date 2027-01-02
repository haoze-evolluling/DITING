#include "kernels/schedule/civil.hpp"

#include <limits>

namespace diting::schedule {

int64_t sat_add(int64_t left, int64_t right) noexcept {
    if (right > 0 && left > std::numeric_limits<int64_t>::max() - right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right < 0 && left < std::numeric_limits<int64_t>::min() - right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left + right;
}

int64_t sat_sub(int64_t left, int64_t right) noexcept {
    if (right < 0 && left > std::numeric_limits<int64_t>::max() + right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right > 0 && left < std::numeric_limits<int64_t>::min() + right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left - right;
}

int64_t sat_mul(int64_t left, int64_t right) noexcept {
    const __int128 product = static_cast<__int128>(left) * static_cast<__int128>(right);
    if (product > std::numeric_limits<int64_t>::max()) {
        return std::numeric_limits<int64_t>::max();
    }
    if (product < std::numeric_limits<int64_t>::min()) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(product);
}

int64_t rem_euclid(int64_t value, int64_t divisor) noexcept {
    const int64_t remainder = value % divisor;
    return remainder < 0 ? remainder + divisor : remainder;
}

Civil civil_from_days(int64_t days) noexcept {
    const int64_t z = days + 719'468;
    const int64_t era = (z >= 0 ? z : z - 146'096) / 146'097;
    const int64_t doe = z - era * 146'097;
    const int64_t yoe = (doe - doe / 1'460 + doe / 36'524 - doe / 146'096) / 365;
    const int64_t year = yoe + era * 400;
    const int64_t doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    const int64_t mp = (5 * doy + 2) / 153;
    const int64_t day = doy - (153 * mp + 2) / 5 + 1;
    const int64_t month = mp < 10 ? mp + 3 : mp - 9;
    const int64_t adjusted_year = month <= 2 ? year + 1 : year;

    Civil civil;
    civil.days = days;
    civil.year = adjusted_year;
    civil.month = month;
    civil.day = day;
    return civil;
}

int64_t days_from_civil(int64_t year, int64_t month, int64_t day) noexcept {
    const int64_t adjusted_year = month <= 2 ? year - 1 : year;
    const int64_t era = (adjusted_year >= 0 ? adjusted_year : adjusted_year - 399) / 400;
    const int64_t yoe = adjusted_year - era * 400;
    const int64_t doy = (153 * (month > 2 ? month - 3 : month + 9) + 2) / 5 + day - 1;
    const int64_t doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    return era * 146'097 + doe - 719'468;
}

Civil split(int64_t ms) noexcept {
    int64_t days = ms / kDayMs;
    int64_t remainder = ms % kDayMs;
    if (remainder < 0) {
        days -= 1;
        remainder += kDayMs;
    }
    const int64_t minute_of_day = remainder / kMinuteMs;
    Civil civil = civil_from_days(days);
    civil.days = days;
    civil.minute_of_day = minute_of_day;
    civil.hour = minute_of_day / 60;
    civil.minute = minute_of_day % 60;
    civil.weekday = rem_euclid(days + 4, 7);
    return civil;
}

int64_t epoch_ms(int64_t days, int64_t minute_of_day) noexcept {
    return sat_add(sat_mul(days, kDayMs), sat_mul(minute_of_day, kMinuteMs));
}

}  // namespace diting::schedule
