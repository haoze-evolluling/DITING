#pragma once

#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::leak {

enum class LeakStatus {
    Pass,
    Leak,
    Unknown,
};

const char* leak_status_name(LeakStatus status);

struct Probe {
    std::optional<std::string> observed_exit_id;
    std::optional<std::string> expected_exit_id;
    bool plaintext_dns_seen = false;
    std::optional<bool> used_configured_upstream;
};

struct Verdict {
    LeakStatus status = LeakStatus::Unknown;
    std::string reason;

    bool is_leak() const { return status == LeakStatus::Leak; }
};

Verdict evaluate(const Probe& probe);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::leak
