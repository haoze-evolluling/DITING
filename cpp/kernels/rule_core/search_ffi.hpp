#pragma once

#include <cstdint>
#include <optional>
#include <vector>

#include "kernels/rule_core/search.hpp"

namespace diting::rule_core {

inline constexpr uint32_t kSearchAbiVersion = 1;
std::optional<RuleSearchIndex> decode_build_payload(std::string_view payload);
std::vector<uint8_t> encode_hits(const std::vector<uint32_t>& hits);
uint64_t register_search_index(RuleSearchIndex index);
bool unregister_search_index(uint64_t handle);

}  // namespace diting::rule_core
