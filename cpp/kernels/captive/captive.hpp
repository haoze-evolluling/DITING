#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::captive {

enum class PortalState {
    Open,
    Portal,
    Unknown,
};

const char* portal_state_name(PortalState state);

struct Probe {
    std::optional<uint16_t> status_code;
    std::optional<std::string> redirect_url;
    std::optional<bool> body_matches_expected;
};

struct PortalVerdict {
    PortalState state = PortalState::Unknown;
    std::optional<std::string> portal_url;
    bool suspend_blocking = false;
};

std::optional<std::string> parse_portal_url(std::string_view option);
PortalVerdict evaluate(const Probe& probe);

struct GateDecision {
    bool suspend_blocking = false;
    std::optional<std::string> portal_url;
    std::string reason;
};

GateDecision gate(bool network_validated, bool captive_capability, const PortalVerdict& verdict);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::captive
