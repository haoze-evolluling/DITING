#include "kernels/rule_core/document.hpp"

#include <optional>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <utility>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/rule_core/hierarchy.hpp"
#include "kernels/rule_core/hosts.hpp"
#include "kernels/rule_core/keys.hpp"
#include "kernels/rule_core/line.hpp"

namespace diting::rule_core {
namespace {

constexpr std::string_view kBom = "\xEF\xBB\xBF";

template <typename T>
class Dedupe {
  public:
    uint32_t add(std::string key, T value) {
        if (index_.find(key) != index_.end()) {
            return 1;
        }
        index_.emplace(std::move(key), entries_.size());
        entries_.push_back(std::move(value));
        return 0;
    }

    uint32_t remove_keys(const std::unordered_set<std::string>& keys) {
        uint32_t removed = 0;
        for (const auto& key : keys) {
            const auto found = index_.find(key);
            if (found == index_.end()) {
                continue;
            }
            const size_t position = found->second;
            index_.erase(found);
            if (entries_[position].has_value()) {
                entries_[position].reset();
                ++removed;
            }
        }
        return removed;
    }

    std::vector<T> into_values() {
        std::vector<T> values;
        values.reserve(entries_.size());
        for (auto& entry : entries_) {
            if (entry.has_value()) {
                values.push_back(std::move(*entry));
            }
        }
        return values;
    }

  private:
    std::unordered_map<std::string, size_t> index_;
    std::vector<std::optional<T>> entries_;
};

}  // namespace

CategorizedLine parse_categorized_line(std::string_view original_line) {
    std::string_view line = unicode::trim(original_line);
    while (line.starts_with(kBom)) {
        line.remove_prefix(kBom.size());
    }
    if (line.empty() || line.starts_with('!') ||
        (line.starts_with('#') && !is_cosmetic_rule_line(line)) ||
        (line.starts_with('[') && line.ends_with(']'))) {
        return CategorizedLine::ignored();
    }
    if (line.starts_with("address=/") || line.starts_with("server=/")) {
        return parse_dnsmasq_line(line, original_line);
    }
    if (const auto hosts = parse_hosts_line_detailed(line, original_line); hosts.has_value()) {
        return *hosts;
    }
    const bool allow = line.starts_with("@@");
    return parse_line_without_state(line, original_line, allow);
}

CategorizedRules parse_document(std::string_view text) {
    Dedupe<ParsedRule> block_rules;
    Dedupe<ParsedRule> allow_rules;
    Dedupe<ParsedRewriteRule> rewrite_rules;
    Dedupe<ParsedUrlRule> url_block_rules;
    Dedupe<ParsedUrlRule> url_allow_rules;
    Dedupe<ParsedCosmeticRule> cosmetic_rules;
    Dedupe<ParsedScriptletRule> scriptlet_rules;
    Dedupe<ParsedRemoveParamRule> removeparam_rules;
    Dedupe<ParsedIpRule> ip_rules;
    std::unordered_set<std::string> badfilter_keys;

    uint32_t duplicates = 0;
    uint32_t invalid = 0;
    uint32_t unsupported = 0;
    uint32_t ignored = 0;
    uint32_t total = 0;

    size_t start = 0;
    while (true) {
        const size_t newline = text.find('\n', start);
        const std::string_view line =
            newline == std::string_view::npos ? text.substr(start)
                                              : text.substr(start, newline - start);
        ++total;
        CategorizedLine line_result = parse_categorized_line(line);
        invalid += line_result.invalid_count;
        unsupported += line_result.unsupported_count;
        ignored += line_result.ignored_count;
        for (const auto& key : line_result.badfilter_keys) {
            badfilter_keys.insert(key);
        }
        for (auto& rule : line_result.block_rules) {
            const std::string key = block_key_of(rule);
            duplicates += block_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.allow_rules) {
            const std::string key = allow_key_of(rule);
            duplicates += allow_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.rewrite_rules) {
            const std::string key = rewrite_key_of(rule);
            duplicates += rewrite_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.url_block_rules) {
            std::optional<std::string_view> scope;
            if (rule.app_scope.has_value()) {
                scope = *rule.app_scope;
            }
            const std::string key = url_key("url_block", rule.pattern, scope);
            duplicates += url_block_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.url_allow_rules) {
            std::optional<std::string_view> scope;
            if (rule.app_scope.has_value()) {
                scope = *rule.app_scope;
            }
            const std::string key = url_key("url_allow", rule.pattern, scope);
            duplicates += url_allow_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.cosmetic_rules) {
            const std::string key = cosmetic_key(rule.domain, rule.selector, rule.is_exception);
            duplicates += cosmetic_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.scriptlet_rules) {
            const std::string key =
                scriptlet_key(rule.domain, rule.name, rule.args_json, rule.is_exception);
            duplicates += scriptlet_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.removeparam_rules) {
            const std::string key = removeparam_key(rule.pattern, rule.param);
            duplicates += removeparam_rules.add(key, std::move(rule));
        }
        for (auto& rule : line_result.ip_rules) {
            const std::string key = ip_key(rule.cidr, rule.is_allow);
            duplicates += ip_rules.add(key, std::move(rule));
        }
        if (newline == std::string_view::npos) {
            break;
        }
        start = newline + 1;
    }

    uint32_t badfiltered = 0;
    if (!badfilter_keys.empty()) {
        badfiltered += block_rules.remove_keys(badfilter_keys);
        badfiltered += allow_rules.remove_keys(badfilter_keys);
        badfiltered += rewrite_rules.remove_keys(badfilter_keys);
        badfiltered += ip_rules.remove_keys(badfilter_keys);
    }

    auto [kept_block, hierarchy_duplicates] =
        drop_covered_block_rules(block_rules.into_values());
    duplicates += hierarchy_duplicates;

    CategorizedRules rules;
    rules.block_rules = std::move(kept_block);
    rules.allow_rules = allow_rules.into_values();
    rules.rewrite_rules = rewrite_rules.into_values();
    rules.url_block_rules = url_block_rules.into_values();
    rules.url_allow_rules = url_allow_rules.into_values();
    rules.cosmetic_rules = cosmetic_rules.into_values();
    rules.scriptlet_rules = scriptlet_rules.into_values();
    rules.removeparam_rules = removeparam_rules.into_values();
    rules.ip_rules = ip_rules.into_values();
    rules.duplicate_count = duplicates;
    rules.invalid_count = invalid;
    rules.unsupported_count = unsupported;
    rules.ignored_count = ignored;
    rules.badfiltered_count = badfiltered;
    rules.total_lines = total;
    return rules;
}

}  // namespace diting::rule_core
