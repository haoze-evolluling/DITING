#include "kernels/log/retention.hpp"

#include <algorithm>

#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

int32_t resolve_days(StoredDays days, int32_t fallback, int32_t maximum) noexcept {
    const int32_t raw = days.present ? days.value : fallback;
    return std::clamp(raw, int32_t{1}, maximum);
}

}  // namespace

RetentionPlan retention_plan(StoredDays log_days, StoredDays traffic_days, int64_t now_ms) {
    const int32_t resolved_log = resolve_days(log_days, kDefaultLogRetentionDays,
                                              kMaxLogRetentionDays);
    const int32_t resolved_traffic = resolve_days(
        traffic_days, kDefaultTrafficRetentionDays, kMaxTrafficRetentionDays);
    return RetentionPlan{
        resolved_log,
        wrapping_sub(now_ms, static_cast<int64_t>(resolved_log) * kDayMs),
        resolved_traffic,
        wrapping_sub(now_ms, static_cast<int64_t>(resolved_traffic) * kDayMs),
    };
}

}  // namespace diting::log
