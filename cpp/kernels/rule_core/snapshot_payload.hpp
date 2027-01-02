#pragma once

#include <cstdint>
#include <optional>
#include <string_view>

#include "kernels/rule_core/snapshot.hpp"

namespace diting::rule_core::snapshot_payload {

inline constexpr uint8_t kLayoutVersion = 1;
std::optional<SnapshotInput> decode(std::string_view payload);

}  // namespace diting::rule_core::snapshot_payload
