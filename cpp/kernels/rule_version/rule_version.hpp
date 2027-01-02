#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::rule_version {

constexpr size_t kDefaultMaxVersions = 10;
constexpr size_t kMaxVersionsLimit = 50;
constexpr size_t kSampleLimit = 200;

struct VersionEntry {
    std::string hash;
    int64_t rule_count = 0;
    int64_t created_at = 0;

    bool operator==(const VersionEntry& other) const = default;
};

struct RuleDiff {
    std::vector<std::string> added;
    std::vector<std::string> removed;
    int64_t added_count = 0;
    int64_t removed_count = 0;
    int64_t unchanged_count = 0;
    int64_t delta = 0;
};

RuleDiff diff(const std::vector<std::string>& old_rules,
              const std::vector<std::string>& new_rules);
std::vector<VersionEntry> record(const std::vector<VersionEntry>& existing,
                                 std::string_view hash, int64_t rule_count,
                                 int64_t created_at, std::optional<size_t> max);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::rule_version
