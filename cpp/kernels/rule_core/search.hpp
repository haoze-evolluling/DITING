#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::rule_core {

std::string fold_search_text(std::string_view text);

class RuleSearchIndex {
  public:
    void push(std::string_view pattern, std::optional<std::string_view> target);
    size_t len() const;
    bool is_empty() const;
    std::vector<uint32_t> matching(std::string_view needle) const;

  private:
    struct Span {
        uint32_t start = 0;
        uint32_t len = 0;
    };
    struct Row {
        Span pattern;
        std::optional<Span> target;
    };

    Span store(std::string_view text);
    std::string_view text_of(Span span) const;

    std::string text_;
    std::vector<Row> rows_;
};

}  // namespace diting::rule_core
