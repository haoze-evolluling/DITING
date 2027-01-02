#pragma once

#include <array>
#include <optional>
#include <string>
#include <utility>
#include <vector>

namespace diting::rule_core {

struct SnapshotRow {
    std::string pattern;
    std::string source;
    bool important = false;
    std::optional<std::string> app_scope;
    bool app_inverted = false;
    bool is_wildcard = false;
    std::optional<std::string> denyallow;
    bool is_regex = false;
    std::optional<std::string> dns_type;
};

struct SnapshotLoadInput {
    bool index_usable = false;
    bool important_usable = false;
    std::vector<SnapshotRow> custom;
    std::vector<SnapshotRow> subscription;
};

struct SnapshotInput {
    bool filter_enabled = false;
    std::array<std::optional<std::string>, 4> trie_paths;
    std::vector<std::pair<std::string, std::vector<std::string>>> app_allowlist;
    SnapshotLoadInput block;
    SnapshotLoadInput allow;
};

std::string build_snapshot(const SnapshotInput& input);
bool write_snapshot_file(const SnapshotInput& input, const std::string& path);

}  // namespace diting::rule_core
