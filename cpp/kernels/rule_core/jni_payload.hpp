#pragma once

#include <cstdint>
#include <optional>
#include <string_view>
#include <vector>

namespace diting::rule_core::jni_payload {

std::optional<std::vector<uint8_t>> layout_paths(uint8_t dataset);
std::optional<std::vector<uint8_t>> dtri_validate(std::string_view payload);
std::optional<std::vector<uint8_t>> snapshot_plan_payload(std::string_view payload);
std::optional<std::vector<uint8_t>> trie_paths_payload(std::string_view payload);
std::optional<std::vector<uint8_t>> app_allowlist_payload(std::string_view payload);
std::optional<std::vector<uint8_t>> rule_fingerprint_payload(std::string_view payload);
std::optional<std::vector<uint8_t>> rewrite_rules_payload(std::string_view payload);

}  // namespace diting::rule_core::jni_payload
