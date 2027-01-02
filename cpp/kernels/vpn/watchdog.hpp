#pragma once

#include <cstdint>
#include <string_view>

namespace diting::vpn {

inline constexpr int64_t kGraceMs = 2000;
inline constexpr int64_t kConfirmWindowMs = 15000;
inline constexpr int64_t kConfirmPollMs = 1000;
inline constexpr int64_t kWatchPollMs = 5000;
inline constexpr int64_t kReleaseDebounceMs = 3000;

enum class Phase : uint8_t {
    Inactive = 0,
    Confirming = 1,
    Occupied = 2,
    Released = 3,
};

enum class Event : uint8_t {
    None = 0,
    Occupied = 1,
    Released = 2,
    UserDisconnect = 3,
};

struct Step {
    Event event = Event::None;
    int64_t next_delay_ms = 0;
};

enum class ReconnectAction : int32_t {
    Reconnect = 0,
    UserDisconnect = 1,
    NeedsConsent = 2,
    GiveUp = 3,
};

class Watchdog {
  public:
    int64_t start(int64_t now_ms);
    void stop();
    Step evaluate(int64_t now_ms, bool occupied);

    Phase phase() const noexcept { return phase_; }
    bool active() const noexcept { return active_; }
    int64_t confirm_deadline() const noexcept { return confirm_deadline_; }
    int64_t free_since() const noexcept { return free_since_; }

  private:
    static Step idle(int64_t delay_ms);
    void enter_occupied();

    Phase phase_ = Phase::Inactive;
    bool active_ = false;
    int64_t confirm_deadline_ = 0;
    int64_t free_since_ = 0;
};

bool should_follow(bool enabled,
                   std::string_view current_mode,
                   std::string_view expected_mode,
                   bool has_intent);
bool reclaim_allowed(bool enabled,
                     std::string_view current_mode,
                     std::string_view expected_mode);
ReconnectAction reconnect_decision(bool enabled,
                                   std::string_view current_mode,
                                   std::string_view expected_mode,
                                   bool consent_missing,
                                   bool has_intent);

}  // namespace diting::vpn
