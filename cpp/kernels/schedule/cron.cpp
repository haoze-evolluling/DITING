#include "kernels/schedule/cron.hpp"

#include <limits>
#include <string>

#include "common/unicode.hpp"

namespace diting::schedule {
namespace {

constexpr int64_t kMaxSearchMinutes = 366 * 24 * 60 * 5;

std::optional<int64_t> parse_i64_strict(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    bool negative = false;
    if (text[0] == '+' || text[0] == '-') {
        negative = text[0] == '-';
        index = 1;
    }
    if (index >= text.size()) {
        return std::nullopt;
    }
    __int128 value = 0;
    for (; index < text.size(); ++index) {
        const char ch = text[index];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        value = value * 10 + (ch - '0');
        if (value > static_cast<__int128>(std::numeric_limits<int64_t>::max()) + 1) {
            return std::nullopt;
        }
    }
    if (negative) {
        value = -value;
    }
    if (value < std::numeric_limits<int64_t>::min() ||
        value > std::numeric_limits<int64_t>::max()) {
        return std::nullopt;
    }
    return static_cast<int64_t>(value);
}

std::optional<std::vector<bool>> parse_field(std::string_view expression, int64_t low,
                                             int64_t high) {
    if (expression.empty()) {
        return std::nullopt;
    }
    std::vector<bool> set(static_cast<size_t>(high + 1), false);
    size_t part_start = 0;
    while (true) {
        const size_t comma = expression.find(',', part_start);
        const std::string_view part =
            comma == std::string_view::npos ? expression.substr(part_start)
                                            : expression.substr(part_start, comma - part_start);
        if (part.empty()) {
            return std::nullopt;
        }
        std::string_view range = part;
        int64_t step = 1;
        if (const size_t slash = part.find('/'); slash != std::string_view::npos) {
            range = part.substr(0, slash);
            const auto parsed_step = parse_i64_strict(part.substr(slash + 1));
            if (!parsed_step.has_value()) {
                return std::nullopt;
            }
            step = *parsed_step;
        }
        if (step <= 0) {
            return std::nullopt;
        }
        int64_t start = 0;
        int64_t end = 0;
        if (range == "*") {
            start = low;
            end = high;
        } else if (const size_t dash = range.find('-'); dash != std::string_view::npos) {
            const auto parsed_start = parse_i64_strict(range.substr(0, dash));
            const auto parsed_end = parse_i64_strict(range.substr(dash + 1));
            if (!parsed_start.has_value() || !parsed_end.has_value()) {
                return std::nullopt;
            }
            start = *parsed_start;
            end = *parsed_end;
        } else {
            const auto parsed = parse_i64_strict(range);
            if (!parsed.has_value()) {
                return std::nullopt;
            }
            start = *parsed;
            end = *parsed;
        }
        if (start < low || end > high || start > end) {
            return std::nullopt;
        }
        int64_t value = start;
        while (value <= end) {
            set[static_cast<size_t>(value)] = true;
            const __int128 next = static_cast<__int128>(value) + step;
            if (next > std::numeric_limits<int64_t>::max()) {
                break;
            }
            value = static_cast<int64_t>(next);
        }
        if (comma == std::string_view::npos) {
            break;
        }
        part_start = comma + 1;
    }
    return set;
}

std::optional<int64_t> first_minute_after(int64_t ms) {
    __int128 floor = static_cast<__int128>(ms) / kMinuteMs;
    if (static_cast<__int128>(ms) % kMinuteMs < 0) {
        floor -= 1;
    }
    const __int128 result = floor * kMinuteMs + kMinuteMs;
    if (result < std::numeric_limits<int64_t>::min() ||
        result > std::numeric_limits<int64_t>::max()) {
        return std::nullopt;
    }
    return static_cast<int64_t>(result);
}

std::optional<int64_t> minute_at_or_before(int64_t ms) {
    __int128 floor = static_cast<__int128>(ms) / kMinuteMs;
    if (static_cast<__int128>(ms) % kMinuteMs < 0) {
        floor -= 1;
    }
    const __int128 result = floor * kMinuteMs;
    if (result < std::numeric_limits<int64_t>::min() ||
        result > std::numeric_limits<int64_t>::max()) {
        return std::nullopt;
    }
    return static_cast<int64_t>(result);
}

}  // namespace

std::optional<Cron> Cron::parse(std::string_view expression) {
    const auto fields = unicode::split_whitespace(expression);
    if (fields.size() != 5) {
        return std::nullopt;
    }
    auto minutes = parse_field(fields[0], 0, 59);
    auto hours = parse_field(fields[1], 0, 23);
    auto days_of_month = parse_field(fields[2], 1, 31);
    auto months = parse_field(fields[3], 1, 12);
    auto raw_dow = parse_field(fields[4], 0, 7);
    if (!minutes.has_value() || !hours.has_value() || !days_of_month.has_value() ||
        !months.has_value() || !raw_dow.has_value()) {
        return std::nullopt;
    }
    std::vector<bool> days_of_week(7, false);
    for (size_t index = 0; index < 7; ++index) {
        days_of_week[index] = (*raw_dow)[index];
    }
    if ((*raw_dow)[7]) {
        days_of_week[0] = true;
    }
    Cron cron;
    cron.minutes_ = std::move(*minutes);
    cron.hours_ = std::move(*hours);
    cron.days_of_month_ = std::move(*days_of_month);
    cron.months_ = std::move(*months);
    cron.days_of_week_ = std::move(days_of_week);
    return cron;
}

bool Cron::matches(const Civil& civil) const noexcept {
    return minutes_[static_cast<size_t>(civil.minute)] &&
           hours_[static_cast<size_t>(civil.hour)] &&
           days_of_month_[static_cast<size_t>(civil.day)] &&
           months_[static_cast<size_t>(civil.month)] &&
           days_of_week_[static_cast<size_t>(civil.weekday)];
}

std::optional<int64_t> Cron::next_after(int64_t from_ms) const noexcept {
    auto moment = first_minute_after(from_ms);
    if (!moment.has_value()) {
        return std::nullopt;
    }
    for (int64_t i = 0; i < kMaxSearchMinutes; ++i) {
        if (matches(split(*moment))) {
            return moment;
        }
        if (*moment > std::numeric_limits<int64_t>::max() - kMinuteMs) {
            return std::nullopt;
        }
        *moment += kMinuteMs;
    }
    return std::nullopt;
}

std::optional<int64_t> Cron::latest_at_or_before(int64_t now_ms) const noexcept {
    auto moment = minute_at_or_before(now_ms);
    if (!moment.has_value()) {
        return std::nullopt;
    }
    for (int64_t i = 0; i < kMaxSearchMinutes; ++i) {
        if (matches(split(*moment))) {
            return moment;
        }
        if (*moment < std::numeric_limits<int64_t>::min() + kMinuteMs) {
            return std::nullopt;
        }
        *moment -= kMinuteMs;
    }
    return std::nullopt;
}

}  // namespace diting::schedule
