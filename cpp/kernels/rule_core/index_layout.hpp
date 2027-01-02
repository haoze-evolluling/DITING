#pragma once

#include <cstdint>
#include <optional>
#include <string_view>

namespace diting::rule_core::index_layout {

struct Layout {
    std::string_view root;
    std::string_view domain;
    std::string_view hosts;
    std::string_view block;
    std::string_view block_important;
    std::string_view allow;
    std::string_view allow_important;
};

inline std::optional<Layout> layout(uint8_t dataset) {
    std::string_view root;
    if (dataset == 0) {
        root = "rule-index";
    } else if (dataset == 1) {
        root = "rule-index/express";
    } else if (dataset == 2) {
        root = "rule-index/server";
    } else {
        return std::nullopt;
    }
    return Layout{root,
                  "domain",
                  "hosts",
                  "block.trie",
                  "block.important.trie",
                  "allow.trie",
                  "allow.important.trie"};
}

}  // namespace diting::rule_core::index_layout
