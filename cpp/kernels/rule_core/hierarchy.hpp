#pragma once

#include <functional>
#include <string>
#include <string_view>
#include <unordered_set>
#include <utility>
#include <vector>

#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

bool is_plain_domain_rule(const ParsedRule& rule);
bool has_strict_ancestor(std::string_view pattern,
                         const std::function<bool(std::string_view)>& contains);

class PlainAncestors {
  public:
    void insert(const ParsedRule& rule);
    void insert_pattern(bool important, std::string_view pattern);
    void insert_owned_pattern(bool important, std::string pattern);
    void remove_pattern(bool important, std::string_view pattern);
    bool covers(const ParsedRule& rule) const;
    bool covers_pattern(bool important, std::string_view pattern) const;

  private:
    std::unordered_set<std::string> normal_;
    std::unordered_set<std::string> important_;
};

std::pair<std::vector<ParsedRule>, uint32_t> drop_covered_block_rules(
    std::vector<ParsedRule> rules);

}  // namespace diting::rule_core
