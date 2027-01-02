#include "kernels/log/health.hpp"

#include "kernels/log/wrap.hpp"

namespace diting::log {

std::optional<DropReason> drop_reason_from_tag(uint8_t tag) noexcept {
    if (tag >= kDropReasons.size()) {
        return std::nullopt;
    }
    return kDropReasons[tag];
}

uint8_t drop_reason_tag(DropReason reason) noexcept { return static_cast<uint8_t>(reason); }

std::string_view drop_reason_key(DropReason reason) noexcept {
    switch (reason) {
        case DropReason::Overflow:
            return "overflow";
        case DropReason::TableMissing:
            return "tableMissing";
        case DropReason::NoDatabase:
            return "noDatabase";
        case DropReason::Closed:
            return "closed";
    }
    return "overflow";
}

std::optional<std::string> Health::on_dropped(int32_t rows, DropReason reason,
                                              std::string_view table, int64_t now_ms) {
    if (rows <= 0) {
        return std::nullopt;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    const int64_t added = static_cast<int64_t>(rows);
    inner_.dropped_rows = wrapping_add(inner_.dropped_rows, added);
    const size_t tag = static_cast<size_t>(drop_reason_tag(reason));
    inner_.dropped_by_reason[tag] = wrapping_add(inner_.dropped_by_reason[tag], added);
    inner_.last_drop.clear();
    inner_.last_drop.reserve(table.size() + 1 + drop_reason_key(reason).size());
    inner_.last_drop.append(table);
    inner_.last_drop.push_back(':');
    inner_.last_drop.append(drop_reason_key(reason));
    std::string message = "dropped ";
    message.append(std::to_string(rows));
    message.append(" row(s) from ");
    message.append(table);
    message.append(" (");
    message.append(drop_reason_key(reason));
    message.push_back(')');
    return warn_locked(std::move(message), std::nullopt, now_ms);
}

std::optional<std::string> Health::on_open_failure(std::string_view message,
                                                   std::optional<std::string_view> cause,
                                                   int64_t now_ms) {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.open_failures = wrapping_add(inner_.open_failures, 1);
    return warn_locked(std::string(message), cause, now_ms);
}

std::optional<std::string> Health::warn(std::string_view message,
                                        std::optional<std::string_view> cause, int64_t now_ms) {
    std::lock_guard<std::mutex> lock(mutex_);
    return warn_locked(std::string(message), cause, now_ms);
}

HealthSnapshot Health::snapshot() const {
    std::lock_guard<std::mutex> lock(mutex_);
    HealthSnapshot snapshot;
    snapshot.dropped_rows = inner_.dropped_rows;
    snapshot.dropped_by_reason = inner_.dropped_by_reason;
    snapshot.last_drop = inner_.last_drop;
    snapshot.open_failures = inner_.open_failures;
    snapshot.suppressed = inner_.suppressed;
    snapshot.last_cause = inner_.last_cause.value_or(std::string());
    return snapshot;
}

std::optional<std::string> Health::warn_locked(std::string message,
                                               std::optional<std::string_view> cause,
                                               int64_t now_ms) {
    if (cause.has_value()) {
        inner_.last_cause = std::string(*cause);
    }
    if (wrapping_sub(now_ms, inner_.last_warn_at) < kWarnWindowMs) {
        inner_.suppressed = wrapping_add(inner_.suppressed, 1);
        return std::nullopt;
    }
    const int64_t more = inner_.suppressed;
    inner_.suppressed = 0;
    inner_.last_warn_at = now_ms;
    if (more > 0) {
        message.append(" (+");
        message.append(std::to_string(more));
        message.append(" suppressed in ");
        message.append(std::to_string(kWarnWindowMs / 1000));
        message.append("s)");
    }
    return message;
}

}  // namespace diting::log
