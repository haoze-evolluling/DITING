#include "kernels/log/stats.hpp"

#include <algorithm>

#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

constexpr int64_t kMaxRateIntervalMs = 2000;
constexpr int64_t kRateStaleMs = 3000;

}  // namespace

void Stats::record_dns(const DnsInput& input) {
    if (is_blank(input.domain)) {
        return;
    }
    if (input.query_type == 0 || input.blocked_by == "connection" ||
        input.blocked_by.starts_with("firewall:")) {
        return;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.requests.total = wrapping_add(inner_.requests.total, 1);
    if (!is_blank(input.error)) {
        inner_.requests.failed = wrapping_add(inner_.requests.failed, 1);
        return;
    }
    if (input.blocked_by.starts_with("rewrite=")) {
        inner_.requests.rewritten = wrapping_add(inner_.requests.rewritten, 1);
        inner_.requests.passed = wrapping_add(inner_.requests.passed, 1);
        return;
    }
    if (input.blocked) {
        inner_.requests.filtered = wrapping_add(inner_.requests.filtered, 1);
        return;
    }
    inner_.requests.passed = wrapping_add(inner_.requests.passed, 1);
    if (input.cached) {
        inner_.requests.cached = wrapping_add(inner_.requests.cached, 1);
    }
}

void Stats::record_http(std::string_view outcome) {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.requests.total = wrapping_add(inner_.requests.total, 1);
    if (outcome == "allowed") {
        inner_.requests.passed = wrapping_add(inner_.requests.passed, 1);
    } else if (outcome == "rewritten") {
        inner_.requests.rewritten = wrapping_add(inner_.requests.rewritten, 1);
        inner_.requests.passed = wrapping_add(inner_.requests.passed, 1);
    } else if (outcome == "blocked" || outcome == "invalid") {
        inner_.requests.filtered = wrapping_add(inner_.requests.filtered, 1);
    } else if (outcome == "passthrough" || outcome == "bypassed" ||
               outcome == "unsupported_protocol" || outcome == "resource_bypass") {
    } else {
        inner_.requests.failed = wrapping_add(inner_.requests.failed, 1);
    }
}

RequestSnapshot Stats::request_snapshot() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return inner_.requests;
}

void Stats::reset_requests() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.requests = RequestSnapshot{};
}

void Stats::tick_rate(int64_t tx, int64_t rx, int64_t now_ms) {
    std::lock_guard<std::mutex> lock(mutex_);
    const int64_t previous = inner_.last_at_ms;
    if (previous > 0) {
        const int64_t elapsed = wrapping_sub(now_ms, previous);
        if (elapsed < 0) {
            inner_.last_at_ms = now_ms;
            inner_.tx_bps = 0;
            inner_.rx_bps = 0;
            return;
        }
        if (elapsed == 0) {
            return;
        }
        const int64_t interval = std::min(elapsed, kMaxRateIntervalMs);
        inner_.tx_bps = wrapping_mul(tx, 1000) / interval;
        inner_.rx_bps = wrapping_mul(rx, 1000) / interval;
        inner_.last_tx = tx;
        inner_.last_rx = rx;
    }
    inner_.last_at_ms = now_ms;
}

std::pair<int64_t, int64_t> Stats::rate_snapshot(int64_t now_ms) const {
    std::lock_guard<std::mutex> lock(mutex_);
    const int64_t age = wrapping_sub(now_ms, inner_.last_at_ms);
    if (inner_.last_at_ms == 0 || age < 0 || age > kRateStaleMs) {
        return {0, 0};
    }
    return {inner_.tx_bps, inner_.rx_bps};
}

void Stats::reset_rate() {
    std::lock_guard<std::mutex> lock(mutex_);
    inner_.last_tx = 0;
    inner_.last_rx = 0;
    inner_.last_at_ms = 0;
    inner_.tx_bps = 0;
    inner_.rx_bps = 0;
}

}  // namespace diting::log
