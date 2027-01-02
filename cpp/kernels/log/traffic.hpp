#pragma once

#include <cstdint>
#include <map>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace diting::log {

inline constexpr int64_t kFlushThresholdBytes = 1024 * 1024;
inline constexpr int64_t kMaxBufferedBytes = 8 * 1024 * 1024;
inline constexpr int64_t kTrafficMinBackoffMs = 2'000;
inline constexpr int64_t kTrafficMaxBackoffMs = 60'000;

struct TickRow {
    int32_t uid = 0;
    int64_t tx = 0;
    int64_t rx = 0;
    std::string package;
};

struct Delta {
    int64_t tx = 0;
    int64_t rx = 0;
    bool operator==(const Delta&) const = default;
};

struct TickOutcome {
    bool flush = false;
    int64_t tick_tx = 0;
    int64_t tick_rx = 0;
    std::optional<std::string> dropped_date;
    uint32_t dropped_packages = 0;
    bool operator==(const TickOutcome&) const = default;
};

using Bucket = std::vector<std::pair<std::string, Delta>>;

class Traffic {
  public:
    Traffic() = default;
    Traffic(const Traffic&) = delete;
    Traffic& operator=(const Traffic&) = delete;

    TickOutcome on_tick(std::string_view today, const std::vector<TickRow>& rows);
    std::vector<std::pair<std::string, Bucket>> take();
    void requeue(const std::vector<std::pair<std::string, Bucket>>& failed);
    uint32_t clear();
    int64_t backoff(int64_t now_ms);
    void reset_backoff();
    bool in_backoff(int64_t now_ms) const;
    int64_t buffered_bytes() const;

  private:
    using DateBucket = std::pair<std::string, std::map<std::string, Delta>>;
    using DateBuckets = std::vector<DateBucket>;

    static std::map<std::string, Delta>& bucket_mut(DateBuckets& buckets, std::string_view date);

    struct Inner {
        DateBuckets buckets;
        int64_t buffered_bytes = 0;
        int64_t backoff_ms = 0;
        int64_t retry_at_ms = 0;
    };

    mutable std::mutex mutex_;
    Inner inner_;
};

}  // namespace diting::log
