#include "kernels/log/traffic.hpp"

#include "kernels/log/row.hpp"
#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

int64_t delta_total(const Delta& delta) noexcept { return wrapping_add(delta.tx, delta.rx); }

}  // namespace

std::map<std::string, Delta>& Traffic::bucket_mut(DateBuckets& buckets, std::string_view date) {
    for (auto& [existing, bucket] : buckets) {
        if (existing == date) {
            return bucket;
        }
    }
    buckets.emplace_back(std::string(date), std::map<std::string, Delta>{});
    return buckets.back().second;
}

TickOutcome Traffic::on_tick(std::string_view today, const std::vector<TickRow>& rows) {
    std::lock_guard<std::mutex> lock(mutex_);
    TickOutcome outcome;
    int64_t added_bytes = 0;
    {
        auto& bucket = bucket_mut(inner_.buckets, today);
        for (const TickRow& row : rows) {
            if (row.uid <= 0 || (row.tx <= 0 && row.rx <= 0)) {
                continue;
            }
            outcome.tick_tx = wrapping_add(outcome.tick_tx, row.tx);
            outcome.tick_rx = wrapping_add(outcome.tick_rx, row.rx);
            if (is_blank(row.package)) {
                continue;
            }
            Delta& delta = bucket[row.package];
            delta.tx = wrapping_add(delta.tx, row.tx);
            delta.rx = wrapping_add(delta.rx, row.rx);
            added_bytes = wrapping_add(wrapping_add(added_bytes, row.tx), row.rx);
        }
    }
    inner_.buffered_bytes = wrapping_add(inner_.buffered_bytes, added_bytes);
    outcome.flush = inner_.buffered_bytes > kFlushThresholdBytes;
    while (inner_.buffered_bytes > kMaxBufferedBytes && inner_.buckets.size() > 1) {
        DateBucket dropped = std::move(inner_.buckets.front());
        inner_.buckets.erase(inner_.buckets.begin());
        int64_t dropped_bytes = 0;
        for (const auto& [package, delta] : dropped.second) {
            (void)package;
            dropped_bytes = wrapping_add(dropped_bytes, delta_total(delta));
        }
        inner_.buffered_bytes = wrapping_sub(inner_.buffered_bytes, dropped_bytes);
        outcome.dropped_packages = saturating_add_u32(
            outcome.dropped_packages, static_cast<uint32_t>(dropped.second.size()));
        if (!outcome.dropped_date.has_value()) {
            outcome.dropped_date = std::move(dropped.first);
        }
    }
    return outcome;
}

std::vector<std::pair<std::string, Bucket>> Traffic::take() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.buffered_bytes = 0;
    DateBuckets buckets = std::move(inner_.buckets);
    inner_.buckets.clear();
    std::vector<std::pair<std::string, Bucket>> out;
    out.reserve(buckets.size());
    for (auto& [date, bucket] : buckets) {
        Bucket rows;
        rows.reserve(bucket.size());
        for (auto& [package, delta] : bucket) {
            rows.emplace_back(package, delta);
        }
        out.emplace_back(std::move(date), std::move(rows));
    }
    return out;
}

void Traffic::requeue(const std::vector<std::pair<std::string, Bucket>>& failed) {
    std::lock_guard<std::mutex> lock(mutex_);
    int64_t added_bytes = 0;
    for (const auto& [date, bucket] : failed) {
        auto& target = bucket_mut(inner_.buckets, date);
        for (const auto& [package, delta] : bucket) {
            Delta& merged = target[package];
            merged.tx = wrapping_add(merged.tx, delta.tx);
            merged.rx = wrapping_add(merged.rx, delta.rx);
            added_bytes = wrapping_add(added_bytes, delta_total(delta));
        }
    }
    inner_.buffered_bytes = wrapping_add(inner_.buffered_bytes, added_bytes);
}

uint32_t Traffic::clear() {
    std::lock_guard<std::mutex> lock(mutex_);
    size_t remaining = 0;
    for (const auto& [date, bucket] : inner_.buckets) {
        (void)date;
        remaining += bucket.size();
    }
    inner_.buckets.clear();
    inner_.buffered_bytes = 0;
    return static_cast<uint32_t>(remaining);
}

int64_t Traffic::backoff(int64_t now_ms) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (inner_.backoff_ms <= 0) {
        inner_.backoff_ms = kTrafficMinBackoffMs;
    } else {
        inner_.backoff_ms =
            std::min(saturating_mul(inner_.backoff_ms, 2), kTrafficMaxBackoffMs);
    }
    inner_.retry_at_ms = saturating_add(now_ms, inner_.backoff_ms);
    return inner_.backoff_ms;
}

void Traffic::reset_backoff() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.backoff_ms = 0;
    inner_.retry_at_ms = 0;
}

bool Traffic::in_backoff(int64_t now_ms) const {
    std::lock_guard<std::mutex> lock(mutex_);
    return now_ms < inner_.retry_at_ms;
}

int64_t Traffic::buffered_bytes() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return inner_.buffered_bytes;
}

}  // namespace diting::log
