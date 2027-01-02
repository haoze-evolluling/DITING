#pragma once

#include <cstddef>
#include <cstdint>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace diting::log {

inline constexpr size_t kMaxDedupEntries = 1024;
inline constexpr size_t kMaxFields = 24;
inline constexpr size_t kMaxFieldValueChars = 240;
inline constexpr size_t kMaxTokenChars = 48;

enum class Level : uint8_t {
    Debug = 0,
    Info = 1,
    Warn = 2,
    Error = 3,
    Fatal = 4,
};

std::optional<Level> level_from_tag(uint8_t tag) noexcept;
uint8_t level_tag(Level level) noexcept;
std::string_view level_str(Level level) noexcept;
bool level_at_least(Level minimum, Level level) noexcept;

struct Event {
    std::string time_text;
    Level level = Level::Info;
    std::string module;
    std::string code;
    std::vector<std::pair<std::string, std::string>> fields;
};

std::string redact(std::string_view text);
std::string format_event(const Event& event);

class Gate {
  public:
    Gate(Level min_level, int64_t dedup_window_ms);

    Level min_level() const noexcept { return min_level_; }
    void set_min_level(Level level) noexcept { min_level_ = level; }
    std::optional<std::string> admit(const Event& event, int64_t now_ms);
    size_t dedup_size() const noexcept { return last_seen_.size(); }

  private:
    void prune(int64_t now_ms);

    Level min_level_;
    int64_t dedup_window_ms_;
    std::map<std::string, int64_t> last_seen_;
};

}  // namespace diting::log
