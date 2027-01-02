#pragma once

#include <cstdint>
#include <mutex>
#include <string_view>
#include <utility>

#include "kernels/log/row.hpp"

namespace diting::log {

struct RequestSnapshot {
    int64_t total = 0;
    int64_t passed = 0;
    int64_t filtered = 0;
    int64_t cached = 0;
    int64_t rewritten = 0;
    int64_t failed = 0;
    bool operator==(const RequestSnapshot&) const = default;
};

class Stats {
  public:
    Stats() = default;
    Stats(const Stats&) = delete;
    Stats& operator=(const Stats&) = delete;

    void record_dns(const DnsInput& input);
    void record_http(std::string_view outcome);
    RequestSnapshot request_snapshot() const;
    void reset_requests();
    void tick_rate(int64_t tx, int64_t rx, int64_t now_ms);
    std::pair<int64_t, int64_t> rate_snapshot(int64_t now_ms) const;
    void reset_rate();

  private:
    struct Inner {
        RequestSnapshot requests;
        int64_t last_tx = 0;
        int64_t last_rx = 0;
        int64_t last_at_ms = 0;
        int64_t tx_bps = 0;
        int64_t rx_bps = 0;
    };

    mutable std::mutex mutex_;
    Inner inner_;
};

}  // namespace diting::log
