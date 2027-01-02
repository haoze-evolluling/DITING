#pragma once

#include <cstddef>
#include <optional>
#include <string>
#include <unordered_set>
#include <vector>

#include "kernels/rule_core/hierarchy.hpp"
#include "kernels/rule_core/models.hpp"

namespace diting::rule_core {

class StreamParse {
  public:
    StreamParse(std::string text, size_t chunk_lines);
    std::optional<CategorizedRules> next_rules();
    std::optional<std::vector<uint8_t>> next_chunk();

  private:
    std::optional<std::pair<size_t, size_t>> take_line();

    std::string text_;
    size_t cursor_ = 0;
    size_t chunk_lines_ = 1;
    std::unordered_set<std::string> badfilter_keys_;
    PlainAncestors plain_ancestors_;
    bool done_ = false;
};

}  // namespace diting::rule_core
