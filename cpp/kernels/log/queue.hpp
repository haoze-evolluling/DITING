#pragma once

#include <cstdint>
#include <deque>
#include <mutex>
#include <optional>
#include <vector>

namespace diting::log {

struct QueueSettings {
    size_t batch_size = 0;
    int64_t flush_interval_ms = 0;
    size_t max_pending = 0;
    size_t max_per_transaction = 0;
    int64_t min_backoff_ms = 0;
    int64_t max_backoff_ms = 0;
    int64_t missing_recheck_ms = 0;
    bool operator==(const QueueSettings&) const = default;
};

inline constexpr QueueSettings kLogTableSettings{200, 1000, 10000, 500, 1000, 30000, 30000};
inline constexpr QueueSettings kHttpSettings{10, 500, 5000, 5000, 2000, 30000, 0};

struct Submit {
    uint32_t overflow = 0;
    bool batch_full = false;
    int64_t flush_delay_ms(QueueSettings settings) const noexcept {
        return batch_full ? 0 : settings.flush_interval_ms;
    }
    bool operator==(const Submit&) const = default;
};

class Queue {
  public:
    explicit Queue(QueueSettings settings);

    QueueSettings settings() const noexcept { return settings_; }
    std::optional<Submit> submit(std::vector<uint8_t> row, int64_t now_ms);
    std::optional<Submit> submit_many(std::vector<std::vector<uint8_t>> rows, int64_t now_ms);
    std::optional<std::vector<std::vector<uint8_t>>> take();
    uint32_t requeue(std::vector<std::vector<uint8_t>> batch);
    int64_t backoff(int64_t now_ms);
    void reset_backoff();
    int64_t retry_wait_ms(int64_t now_ms) const;
    bool in_backoff(int64_t now_ms) const;
    bool missing_latched(int64_t now_ms) const;
    void latch_missing(int64_t now_ms);
    bool is_closed() const;
    void mark_closed();
    uint32_t close();
    uint32_t pending_len() const;

  private:
    struct Inner {
        std::deque<std::vector<uint8_t>> pending;
        bool closed = false;
        int64_t backoff_ms = 0;
        int64_t retry_at_ms = 0;
        int64_t missing_until_ms = 0;
    };

    std::optional<Submit> enqueue(std::vector<std::vector<uint8_t>> rows);

    QueueSettings settings_;
    mutable std::mutex mutex_;
    Inner inner_;
};

}  // namespace diting::log
