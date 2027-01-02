#pragma once

#include <cstdint>
#include <expected>
#include <optional>
#include <string_view>

#include "common/json.hpp"

namespace diting::event {

inline constexpr std::string_view kSchemaVersion = "diting.event/1";
inline constexpr std::string_view kEventStateChanged = "state_changed";

std::string_view normalize_work_mode(std::string_view work_mode);

json::Value state_changed(std::string_view work_mode, bool running, bool reclaiming,
                          bool persisted, int64_t started_at, int64_t paused_until,
                          std::optional<std::string_view> error, int64_t ts_ms);
std::expected<void, std::string_view> validate(const json::Value& value);

}  // namespace diting::event
