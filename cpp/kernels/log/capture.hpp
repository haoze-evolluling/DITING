#pragma once

#include <cstdint>
#include <mutex>
#include <string>
#include <string_view>
#include <vector>

namespace diting::log {

inline constexpr int64_t kWatchIntervalMs = 1'000;
using Attempt = std::vector<std::string>;

std::vector<Attempt> capture_attempts(int32_t pid, int32_t uid, bool detailed);

struct LineCost {
    int64_t written = 0;
    bool rotate = false;
    bool operator==(const LineCost&) const = default;
};

class Session {
  public:
    Session() = default;
    Session(const Session&) = delete;
    Session& operator=(const Session&) = delete;

    LineCost on_line(std::string_view line);
    int64_t written() const;

  private:
    mutable std::mutex mutex_;
    int64_t written_ = 0;
};

}  // namespace diting::log
