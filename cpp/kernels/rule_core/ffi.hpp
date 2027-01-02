#pragma once

#include <cstdint>
#include <vector>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

inline constexpr uint32_t kAbiVersion = 4;
inline constexpr uint32_t kNoneLen = 0xFFFFFFFFu;

std::vector<uint8_t> encode_rules(const CategorizedRules& rules);

}  // namespace diting::rule_core
