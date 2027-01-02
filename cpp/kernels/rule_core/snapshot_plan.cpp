#include "kernels/rule_core/snapshot_plan.hpp"

#include "common/unicode.hpp"

namespace diting::rule_core::snapshot_plan {

std::optional<Outcome> outcome_from_tag(uint8_t tag) {
    switch (tag) {
        case 0:
            return Outcome::NotIndexed;
        case 1:
            return Outcome::Loaded;
        case 2:
            return Outcome::Compiled;
        case 3:
            return Outcome::Failed;
        default:
            return std::nullopt;
    }
}

uint8_t outcome_tag(Outcome outcome) {
    return static_cast<uint8_t>(outcome);
}

bool outcome_usable(Outcome outcome) {
    return outcome == Outcome::Loaded || outcome == Outcome::Compiled;
}

bool Half::special_rows_only() const {
    return outcome_usable(normal) && outcome_usable(important);
}

bool Half::attempted() const {
    return normal == Outcome::Compiled || normal == Outcome::Failed ||
           important == Outcome::Compiled || important == Outcome::Failed;
}

bool Half::failed() const {
    return normal == Outcome::Failed || important == Outcome::Failed;
}

Plan plan(Half block, Half allow) {
    Plan result;
    result.block = block;
    result.allow = allow;
    result.compiled = block.attempted() || allow.attempted();
    result.settled = result.compiled && !block.failed() && !allow.failed();
    return result;
}

std::array<std::optional<std::string>, 4> trie_paths(
    bool directory_ok, const std::vector<std::tuple<std::string, bool, int64_t>>& entries) {
    std::array<std::optional<std::string>, 4> paths;
    if (!directory_ok) {
        return paths;
    }
    const size_t count = entries.size() < 4 ? entries.size() : 4;
    for (size_t index = 0; index < count; ++index) {
        const auto& [path, exists, length] = entries[index];
        if (exists && length > 0) {
            paths[index] = path;
        }
    }
    return paths;
}

std::vector<std::pair<std::string, std::vector<std::string>>> app_allowlist(
    std::vector<std::pair<std::string, std::vector<std::string>>> entries) {
    std::vector<std::pair<std::string, std::vector<std::string>>> result;
    result.reserve(entries.size());
    for (auto& [package, domains] : entries) {
        std::vector<std::string> seen;
        seen.reserve(domains.size());
        for (const auto& domain : domains) {
            const std::string_view trimmed = unicode::trim(domain);
            if (trimmed.empty()) {
                continue;
            }
            bool duplicate = false;
            for (const auto& existing : seen) {
                if (existing == trimmed) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                seen.emplace_back(trimmed);
            }
        }
        if (seen.empty() || unicode::trim(package).empty()) {
            continue;
        }
        result.emplace_back(package, std::move(seen));
    }
    return result;
}

std::string fingerprint(
    const std::vector<std::pair<std::string, TableCounts>>& parts) {
    std::string out;
    for (size_t index = 0; index < parts.size(); ++index) {
        if (index != 0) {
            out.push_back('|');
        }
        const auto& [table, counts] = parts[index];
        out += table;
        out.push_back(':');
        if (!counts.has_value()) {
            out.push_back('-');
        } else {
            const auto& [rows, first, second] = *counts;
            out += std::to_string(rows);
            out.push_back(':');
            out += std::to_string(first);
            out.push_back(':');
            out += std::to_string(second);
        }
    }
    return out;
}

std::vector<std::pair<std::string, std::string>> rewrite_rules(
    std::vector<std::pair<std::string, std::string>> rows) {
    std::vector<std::pair<std::string, std::string>> result;
    result.reserve(rows.size());
    for (const auto& [raw_pattern, raw_target] : rows) {
        const std::string_view pattern = unicode::trim(raw_pattern);
        const std::string_view target = unicode::trim(raw_target);
        if (pattern.empty() || target.empty()) {
            continue;
        }
        bool exists = false;
        for (const auto& [existing, existing_target] : result) {
            (void)existing_target;
            if (existing == pattern) {
                exists = true;
                break;
            }
        }
        if (exists) {
            continue;
        }
        result.emplace_back(pattern, target);
    }
    return result;
}

}  // namespace diting::rule_core::snapshot_plan
