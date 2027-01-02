#include "kernels/rule_core/search.hpp"

#include <array>
#include <iterator>
#include <utility>

#include "common/unicode.hpp"

namespace diting::rule_core {
namespace {

constexpr std::pair<uint32_t, uint32_t> kDartUnmapped[] = {
    {0x37F, 0x37F},   {0x524, 0x524},   {0x526, 0x526},   {0x528, 0x528},
    {0x52A, 0x52A},   {0x52C, 0x52C},   {0x52E, 0x52E},   {0x10C7, 0x10C7},
    {0x10CD, 0x10CD}, {0x13A0, 0x13F5}, {0x1C89, 0x1C89}, {0x1C90, 0x1CBA},
    {0x1CBD, 0x1CBF}, {0x2C2F, 0x2C2F}, {0x2C70, 0x2C70}, {0x2C7E, 0x2C7F},
    {0x2CEB, 0x2CEB}, {0x2CED, 0x2CED}, {0x2CF2, 0x2CF2}, {0xA660, 0xA660},
    {0xA698, 0xA698}, {0xA69A, 0xA69A}, {0xA78D, 0xA78D}, {0xA790, 0xA790},
    {0xA792, 0xA792}, {0xA796, 0xA796}, {0xA798, 0xA798}, {0xA79A, 0xA79A},
    {0xA79C, 0xA79C}, {0xA79E, 0xA79E}, {0xA7A0, 0xA7A0}, {0xA7A2, 0xA7A2},
    {0xA7A4, 0xA7A4}, {0xA7A6, 0xA7A6}, {0xA7A8, 0xA7A8}, {0xA7AA, 0xA7AE},
    {0xA7B0, 0xA7B4}, {0xA7B6, 0xA7B6}, {0xA7B8, 0xA7B8}, {0xA7BA, 0xA7BA},
    {0xA7BC, 0xA7BC}, {0xA7BE, 0xA7BE}, {0xA7C0, 0xA7C0}, {0xA7C2, 0xA7C2},
    {0xA7C4, 0xA7C7}, {0xA7C9, 0xA7C9}, {0xA7CB, 0xA7CC}, {0xA7CE, 0xA7CE},
    {0xA7D0, 0xA7D0}, {0xA7D2, 0xA7D2}, {0xA7D4, 0xA7D4}, {0xA7D6, 0xA7D6},
    {0xA7D8, 0xA7D8}, {0xA7DA, 0xA7DA}, {0xA7DC, 0xA7DC}, {0xA7F5, 0xA7F5},
    {0x104B0, 0x104D3}, {0x10570, 0x1057A}, {0x1057C, 0x1058A}, {0x1058C, 0x10592},
    {0x10594, 0x10595}, {0x10C80, 0x10CB2}, {0x10D50, 0x10D65}, {0x118A0, 0x118BF},
    {0x16E40, 0x16E5F}, {0x16EA0, 0x16EB8}, {0x1E900, 0x1E921},
};

bool dart_leaves_unmapped(char32_t cp) {
    const uint32_t code = static_cast<uint32_t>(cp);
    size_t low = 0;
    size_t high = std::size(kDartUnmapped);
    while (low < high) {
        const size_t mid = low + (high - low) / 2;
        if (code < kDartUnmapped[mid].first) {
            high = mid;
        } else if (code > kDartUnmapped[mid].second) {
            low = mid + 1;
        } else {
            return true;
        }
    }
    return false;
}

}  // namespace

std::string fold_search_text(std::string_view text) {
    bool ascii = true;
    bool has_upper = false;
    for (const char ch : text) {
        const unsigned char byte = static_cast<unsigned char>(ch);
        if (byte >= 0x80) {
            ascii = false;
        } else if (byte >= 'A' && byte <= 'Z') {
            has_upper = true;
        }
    }
    if (ascii) {
        if (!has_upper) {
            return std::string(text);
        }
        return unicode::ascii_lower(text);
    }
    std::string folded;
    folded.reserve(text.size());
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        unicode::decode_next(text, pos, cp);
        if (cp == 0x130) {
            folded.push_back('i');
        } else if (dart_leaves_unmapped(cp)) {
            unicode::append_utf8(folded, cp);
        } else {
            folded += unicode::to_lower_char(cp);
        }
    }
    return folded;
}

RuleSearchIndex::Span RuleSearchIndex::store(std::string_view text) {
    const uint32_t start = static_cast<uint32_t>(text_.size());
    text_ += fold_search_text(text);
    return Span{start, static_cast<uint32_t>(text_.size()) - start};
}

std::string_view RuleSearchIndex::text_of(Span span) const {
    return std::string_view(text_).substr(span.start, span.len);
}

void RuleSearchIndex::push(std::string_view pattern, std::optional<std::string_view> target) {
    const Span pattern_span = store(pattern);
    std::optional<Span> target_span;
    if (target.has_value()) {
        target_span = store(*target);
    }
    rows_.push_back(Row{pattern_span, target_span});
}

size_t RuleSearchIndex::len() const {
    return rows_.size();
}

bool RuleSearchIndex::is_empty() const {
    return rows_.empty();
}

std::vector<uint32_t> RuleSearchIndex::matching(std::string_view needle) const {
    const std::string folded = fold_search_text(needle);
    std::vector<uint32_t> hits;
    for (size_t index = 0; index < rows_.size(); ++index) {
        const Row& row = rows_[index];
        bool hit = text_of(row.pattern).find(folded) != std::string_view::npos;
        if (!hit && row.target.has_value()) {
            hit = text_of(*row.target).find(folded) != std::string_view::npos;
        }
        if (hit) {
            hits.push_back(static_cast<uint32_t>(index));
        }
    }
    return hits;
}

}  // namespace diting::rule_core
