#pragma once

#include <array>
#include <cstdint>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>

namespace diting::log {

inline constexpr int64_t kWarnWindowMs = 60'000;

enum class DropReason : uint8_t {
    Overflow = 0,
    TableMissing = 1,
    NoDatabase = 2,
    Closed = 3,
};

inline constexpr std::array<DropReason, 4> kDropReasons = {
    DropReason::Overflow,
    DropReason::TableMissing,
    DropReason::NoDatabase,
    DropReason::Closed,
};

std::optional<DropReason> drop_reason_from_tag(uint8_t tag) noexcept;
uint8_t drop_reason_tag(DropReason reason) noexcept;
std::string_view drop_reason_key(DropReason reason) noexcept;

struct HealthSnapshot {
    int64_t dropped_rows = 0;
    std::array<int64_t, 4> dropped_by_reason{};
    std::string last_drop;
    int64_t open_failures = 0;
    int64_t suppressed = 0;
    std::string last_cause;
    bool operator==(const HealthSnapshot&) const = default;
};

class Health {
  public:
    Health() = default;
    Health(const Health&) = delete;
    Health& operator=(const Health&) = delete;

    std::optional<std::string> on_dropped(int32_t rows, DropReason reason,
                                          std::string_view table, int64_t now_ms);
    std::optional<std::string> on_open_failure(std::string_view message,
                                               std::optional<std::string_view> cause,
                                               int64_t now_ms);
    std::optional<std::string> warn(std::string_view message,
                                    std::optional<std::string_view> cause, int64_t now_ms);
    HealthSnapshot snapshot() const;

  private:
    struct Inner {
        int64_t dropped_rows = 0;
        std::array<int64_t, 4> dropped_by_reason{};
        std::string last_drop;
        int64_t open_failures = 0;
        int64_t suppressed = 0;
        int64_t last_warn_at = 0;
        std::optional<std::string> last_cause;
    };

    std::optional<std::string> warn_locked(std::string message,
                                           std::optional<std::string_view> cause,
                                           int64_t now_ms);

    mutable std::mutex mutex_;
    Inner inner_;
};

}  // namespace diting::log
