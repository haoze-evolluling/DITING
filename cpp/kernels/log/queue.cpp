#include "kernels/log/queue.hpp"

#include <algorithm>

#include "kernels/log/wrap.hpp"

namespace diting::log {

Queue::Queue(QueueSettings settings) : settings_(settings) {}

std::optional<Submit> Queue::submit(std::vector<uint8_t> row, int64_t now_ms) {
    (void)now_ms;
    std::vector<std::vector<uint8_t>> rows;
    rows.push_back(std::move(row));
    return enqueue(std::move(rows));
}

std::optional<Submit> Queue::submit_many(std::vector<std::vector<uint8_t>> rows,
                                         int64_t now_ms) {
    (void)now_ms;
    return enqueue(std::move(rows));
}

std::optional<Submit> Queue::enqueue(std::vector<std::vector<uint8_t>> rows) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (inner_.closed) {
        return std::nullopt;
    }
    uint32_t overflow = 0;
    for (auto& row : rows) {
        inner_.pending.push_back(std::move(row));
        if (inner_.pending.size() > settings_.max_pending) {
            inner_.pending.pop_front();
            overflow = saturating_add_u32(overflow, 1);
        }
    }
    return Submit{overflow, inner_.pending.size() >= settings_.batch_size};
}

std::optional<std::vector<std::vector<uint8_t>>> Queue::take() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (inner_.pending.empty()) {
        return std::nullopt;
    }
    const size_t count = std::min(inner_.pending.size(), settings_.max_per_transaction);
    std::vector<std::vector<uint8_t>> rows;
    rows.reserve(count);
    for (size_t index = 0; index < count; ++index) {
        rows.push_back(std::move(inner_.pending.front()));
        inner_.pending.pop_front();
    }
    return rows;
}

uint32_t Queue::requeue(std::vector<std::vector<uint8_t>> batch) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto it = batch.rbegin(); it != batch.rend(); ++it) {
        inner_.pending.push_front(std::move(*it));
    }
    uint32_t overflow = 0;
    while (inner_.pending.size() > settings_.max_pending) {
        inner_.pending.pop_front();
        overflow = saturating_add_u32(overflow, 1);
    }
    return overflow;
}

int64_t Queue::backoff(int64_t now_ms) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (inner_.backoff_ms <= 0) {
        inner_.backoff_ms = settings_.min_backoff_ms;
    } else {
        inner_.backoff_ms =
            std::min(saturating_mul(inner_.backoff_ms, 2), settings_.max_backoff_ms);
    }
    inner_.retry_at_ms = saturating_add(now_ms, inner_.backoff_ms);
    return inner_.backoff_ms;
}

void Queue::reset_backoff() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.backoff_ms = 0;
    inner_.retry_at_ms = 0;
}

int64_t Queue::retry_wait_ms(int64_t now_ms) const {
    std::lock_guard<std::mutex> lock(mutex_);
    return std::max<int64_t>(0, saturating_sub(inner_.retry_at_ms, now_ms));
}

bool Queue::in_backoff(int64_t now_ms) const {
    std::lock_guard<std::mutex> lock(mutex_);
    return now_ms < inner_.retry_at_ms;
}

bool Queue::missing_latched(int64_t now_ms) const {
    if (settings_.missing_recheck_ms == 0) {
        return false;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    return now_ms < inner_.missing_until_ms;
}

void Queue::latch_missing(int64_t now_ms) {
    if (settings_.missing_recheck_ms == 0) {
        return;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.missing_until_ms = saturating_add(now_ms, settings_.missing_recheck_ms);
}

bool Queue::is_closed() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return inner_.closed;
}

void Queue::mark_closed() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.closed = true;
}

uint32_t Queue::close() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.closed = true;
    const uint32_t remaining = static_cast<uint32_t>(inner_.pending.size());
    inner_.pending.clear();
    return remaining;
}

uint32_t Queue::pending_len() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return static_cast<uint32_t>(inner_.pending.size());
}

}  // namespace diting::log
