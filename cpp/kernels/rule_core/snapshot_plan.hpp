#pragma once

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <tuple>
#include <utility>
#include <vector>

namespace diting::rule_core::snapshot_plan {

enum class Outcome { NotIndexed = 0, Loaded = 1, Compiled = 2, Failed = 3 };

std::optional<Outcome> outcome_from_tag(uint8_t tag);
uint8_t outcome_tag(Outcome outcome);
bool outcome_usable(Outcome outcome);

struct Half {
    Outcome normal = Outcome::NotIndexed;
    Outcome important = Outcome::NotIndexed;

    Half() = default;
    Half(Outcome normal_value, Outcome important_value)
        : normal(normal_value), important(important_value) {}
    bool special_rows_only() const;
    bool attempted() const;
    bool failed() const;
};

struct Plan {
    Half block;
    Half allow;
    bool compiled = false;
    bool settled = false;
};

Plan plan(Half block, Half allow);
std::array<std::optional<std::string>, 4> trie_paths(
    bool directory_ok, const std::vector<std::tuple<std::string, bool, int64_t>>& entries);
std::vector<std::pair<std::string, std::vector<std::string>>> app_allowlist(
    std::vector<std::pair<std::string, std::vector<std::string>>> entries);
using TableCounts = std::optional<std::tuple<int64_t, int64_t, int64_t>>;
std::string fingerprint(
    const std::vector<std::pair<std::string, TableCounts>>& parts);
std::vector<std::pair<std::string, std::string>> rewrite_rules(
    std::vector<std::pair<std::string, std::string>> rows);

}  // namespace diting::rule_core::snapshot_plan
