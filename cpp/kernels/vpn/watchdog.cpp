#include "kernels/vpn/watchdog.hpp"

#include <limits>

namespace diting::vpn {
namespace {

int64_t saturating_add(int64_t left, int64_t right) {
    if (right > 0 && left > std::numeric_limits<int64_t>::max() - right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right < 0 && left < std::numeric_limits<int64_t>::min() - right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left + right;
}

int64_t saturating_sub(int64_t left, int64_t right) {
    if (right < 0 && left > std::numeric_limits<int64_t>::max() + right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right > 0 && left < std::numeric_limits<int64_t>::min() + right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left - right;
}

}  // namespace

int64_t Watchdog::start(int64_t now_ms) {
    active_ = true;
    phase_ = Phase::Confirming;
    free_since_ = 0;
    confirm_deadline_ = saturating_add(now_ms, kConfirmWindowMs);
    return kGraceMs;
}

void Watchdog::stop() {
    active_ = false;
    phase_ = Phase::Inactive;
    free_since_ = 0;
}

Step Watchdog::idle(int64_t delay_ms) {
    return Step{Event::None, delay_ms};
}

void Watchdog::enter_occupied() {
    phase_ = Phase::Occupied;
    free_since_ = 0;
}

Step Watchdog::evaluate(int64_t now_ms, bool occupied) {
    if (!active_) {
        return idle(0);
    }
    switch (phase_) {
        case Phase::Inactive:
            return idle(0);
        case Phase::Confirming:
            if (occupied) {
                enter_occupied();
                return Step{Event::Occupied, kWatchPollMs};
            }
            if (now_ms >= confirm_deadline_) {
                stop();
                return Step{Event::UserDisconnect, 0};
            }
            return idle(kConfirmPollMs);
        case Phase::Occupied:
            if (occupied) {
                free_since_ = 0;
                return idle(kWatchPollMs);
            }
            if (free_since_ == 0) {
                free_since_ = now_ms;
                return idle(kReleaseDebounceMs);
            }
            {
                const int64_t elapsed = saturating_sub(now_ms, free_since_);
                if (elapsed >= kReleaseDebounceMs) {
                    phase_ = Phase::Released;
                    return Step{Event::Released, kWatchPollMs};
                }
                return idle(saturating_sub(kReleaseDebounceMs, elapsed));
            }
        case Phase::Released:
            if (occupied) {
                enter_occupied();
                return Step{Event::Occupied, kWatchPollMs};
            }
            return idle(kWatchPollMs);
    }
    return idle(0);
}

bool reclaim_allowed(bool enabled,
                     std::string_view current_mode,
                     std::string_view expected_mode) {
    return enabled && current_mode == expected_mode;
}

bool should_follow(bool enabled,
                   std::string_view current_mode,
                   std::string_view expected_mode,
                   bool has_intent) {
    return reclaim_allowed(enabled, current_mode, expected_mode) && has_intent;
}

ReconnectAction reconnect_decision(bool enabled,
                                   std::string_view current_mode,
                                   std::string_view expected_mode,
                                   bool consent_missing,
                                   bool has_intent) {
    if (!reclaim_allowed(enabled, current_mode, expected_mode)) {
        return ReconnectAction::UserDisconnect;
    }
    if (consent_missing) {
        return ReconnectAction::NeedsConsent;
    }
    if (!has_intent) {
        return ReconnectAction::GiveUp;
    }
    return ReconnectAction::Reconnect;
}

}  // namespace diting::vpn
