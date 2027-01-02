#include "kernels/vpn/cidr.hpp"

#include <algorithm>
#include <limits>
#include <string>

#include "common/unicode.hpp"

namespace diting::vpn {
namespace {

constexpr u128 kU128Max = ~static_cast<u128>(0);

u128 family_max(uint8_t bits) {
    return bits == 32 ? static_cast<u128>(0xFFFFFFFFu) : kU128Max;
}

std::optional<Range> range_for(uint8_t bits, u128 value, uint8_t prefix) {
    if (prefix > bits) {
        return std::nullopt;
    }
    const uint32_t host_bits = static_cast<uint32_t>(bits - prefix);
    if (host_bits == bits) {
        return Range{0, family_max(bits)};
    }
    const u128 size = static_cast<u128>(1) << host_bits;
    const u128 start = value & (~static_cast<u128>(0) << host_bits);
    return Range{start, start + (size - 1)};
}

std::vector<Range> merge_ranges(std::vector<Range> ranges) {
    std::sort(ranges.begin(), ranges.end(), [](const Range& left, const Range& right) {
        if (left.start != right.start) {
            return left.start < right.start;
        }
        return left.end < right.end;
    });
    std::vector<Range> merged;
    merged.reserve(ranges.size());
    for (const Range& range : ranges) {
        if (!merged.empty()) {
            Range& last = merged.back();
            const u128 limit = last.end == kU128Max ? kU128Max : last.end + 1;
            if (range.start <= limit) {
                if (range.end > last.end) {
                    last.end = range.end;
                }
                continue;
            }
        }
        merged.push_back(range);
    }
    return merged;
}

std::vector<Range> subtract_ranges(const std::vector<Range>& included,
                                   const std::vector<Range>& excluded) {
    std::vector<Range> remaining;
    for (const Range& include : included) {
        u128 cursor = include.start;
        bool consumed = false;
        for (const Range& exclude : excluded) {
            if (exclude.end < cursor || exclude.start > include.end) {
                continue;
            }
            if (exclude.start > cursor) {
                remaining.push_back(Range{cursor, exclude.start - 1});
            }
            if (exclude.end >= include.end) {
                consumed = true;
                break;
            }
            cursor = exclude.end + 1;
        }
        if (!consumed && cursor <= include.end) {
            remaining.push_back(Range{cursor, include.end});
        }
    }
    return remaining;
}

void range_to_blocks(uint8_t bits, Range range, std::vector<Block>& out) {
    u128 start = range.start;
    while (true) {
        bool emitted = false;
        for (int prefix_value = 0; prefix_value <= static_cast<int>(bits); ++prefix_value) {
            const uint8_t prefix = static_cast<uint8_t>(prefix_value);
            const uint32_t host_bits = static_cast<uint32_t>(bits - prefix);
            if (host_bits == 128) {
                if (start == 0 && range.end == kU128Max) {
                    out.push_back(Block{bits, start, prefix});
                    return;
                }
                continue;
            }
            const u128 size = static_cast<u128>(1) << host_bits;
            if (start % size != 0 || size - 1 > range.end - start) {
                continue;
            }
            out.push_back(Block{bits, start, prefix});
            if (size - 1 == range.end - start) {
                return;
            }
            start += size;
            emitted = true;
            break;
        }
        if (!emitted) {
            return;
        }
    }
}

std::pair<std::vector<Range>, std::vector<Range>> collect(
    const std::vector<std::string>& addresses) {
    std::vector<Range> v4;
    std::vector<Range> v6;
    for (const std::string& text : addresses) {
        const auto parsed = parse_cidr(text);
        if (!parsed.has_value()) {
            continue;
        }
        if (parsed->first == 32) {
            v4.push_back(parsed->second);
        } else {
            v6.push_back(parsed->second);
        }
    }
    return {std::move(v4), std::move(v6)};
}

bool covers(const Block& block, u128 value) {
    if (block.prefix == 0) {
        return true;
    }
    const uint32_t host_bits = static_cast<uint32_t>(block.bits - block.prefix);
    const u128 size = static_cast<u128>(1) << host_bits;
    return value >= block.start && value - block.start < size;
}

bool parse_decimal_part(std::string_view text, uint32_t& value) {
    if (text.empty() || text.size() > 3) {
        return false;
    }
    if (text.size() > 1 && text[0] == '0') {
        return false;
    }
    uint32_t result = 0;
    for (const char ch : text) {
        if (ch < '0' || ch > '9') {
            return false;
        }
        result = result * 10 + static_cast<uint32_t>(ch - '0');
    }
    if (result > 255) {
        return false;
    }
    value = result;
    return true;
}

std::optional<uint32_t> parse_ipv4_at(std::string_view text) {
    uint32_t parts[4] = {0, 0, 0, 0};
    size_t start = 0;
    for (int part = 0; part < 4; ++part) {
        const size_t dot = text.find('.', start);
        const std::string_view segment =
            dot == std::string_view::npos ? text.substr(start) : text.substr(start, dot - start);
        if (part < 3 && dot == std::string_view::npos) {
            return std::nullopt;
        }
        if (part == 3 && dot != std::string_view::npos) {
            return std::nullopt;
        }
        if (!parse_decimal_part(segment, parts[part])) {
            return std::nullopt;
        }
        if (part < 3) {
            start = dot + 1;
        }
    }
    return (parts[0] << 24) | (parts[1] << 16) | (parts[2] << 8) | parts[3];
}

bool parse_hex_group(std::string_view text, uint16_t& value) {
    if (text.empty() || text.size() > 4) {
        return false;
    }
    uint32_t result = 0;
    for (const char ch : text) {
        uint32_t digit = 0;
        if (ch >= '0' && ch <= '9') {
            digit = static_cast<uint32_t>(ch - '0');
        } else if (ch >= 'a' && ch <= 'f') {
            digit = static_cast<uint32_t>(ch - 'a' + 10);
        } else if (ch >= 'A' && ch <= 'F') {
            digit = static_cast<uint32_t>(ch - 'A' + 10);
        } else {
            return false;
        }
        result = (result << 4) | digit;
    }
    value = static_cast<uint16_t>(result);
    return true;
}

std::optional<std::vector<uint16_t>> parse_groups(std::string_view text, bool allow_ipv4_tail) {
    std::vector<uint16_t> groups;
    if (text.empty()) {
        return groups;
    }
    size_t start = 0;
    while (true) {
        const size_t colon = text.find(':', start);
        const std::string_view token =
            colon == std::string_view::npos ? text.substr(start) : text.substr(start, colon - start);
        if (token.empty()) {
            return std::nullopt;
        }
        if (token.find('.') != std::string_view::npos) {
            if (!allow_ipv4_tail || colon != std::string_view::npos) {
                return std::nullopt;
            }
            const auto v4 = parse_ipv4_at(token);
            if (!v4.has_value()) {
                return std::nullopt;
            }
            groups.push_back(static_cast<uint16_t>((*v4 >> 16) & 0xFFFF));
            groups.push_back(static_cast<uint16_t>(*v4 & 0xFFFF));
            return groups;
        }
        uint16_t group = 0;
        if (!parse_hex_group(token, group)) {
            return std::nullopt;
        }
        groups.push_back(group);
        if (colon == std::string_view::npos) {
            return groups;
        }
        start = colon + 1;
    }
}

}  // namespace

std::optional<uint32_t> parse_ipv4(std::string_view text) {
    return parse_ipv4_at(text);
}

std::optional<u128> parse_ipv6(std::string_view text) {
    if (text.empty() || text.find('%') != std::string_view::npos) {
        return std::nullopt;
    }
    const size_t double_colon = text.find("::");
    if (double_colon != std::string_view::npos &&
        text.find("::", double_colon + 2) != std::string_view::npos) {
        return std::nullopt;
    }
    std::vector<uint16_t> left;
    std::vector<uint16_t> right;
    if (double_colon == std::string_view::npos) {
        const auto parsed = parse_groups(text, true);
        if (!parsed.has_value() || parsed->size() != 8) {
            return std::nullopt;
        }
        left = *parsed;
    } else {
        const std::string_view left_text = text.substr(0, double_colon);
        const std::string_view right_text = text.substr(double_colon + 2);
        if (left_text.find(':') == 0 || right_text.size() > 0 && right_text.back() == ':') {
            return std::nullopt;
        }
        const auto parsed_left = parse_groups(left_text, false);
        const auto parsed_right = parse_groups(right_text, true);
        if (!parsed_left.has_value() || !parsed_right.has_value()) {
            return std::nullopt;
        }
        if (parsed_left->size() + parsed_right->size() >= 8) {
            return std::nullopt;
        }
        left = *parsed_left;
        right = *parsed_right;
    }
    std::vector<uint16_t> groups(8, 0);
    for (size_t i = 0; i < left.size(); ++i) {
        groups[i] = left[i];
    }
    const size_t right_offset = 8 - right.size();
    for (size_t i = 0; i < right.size(); ++i) {
        groups[right_offset + i] = right[i];
    }
    u128 value = 0;
    for (const uint16_t group : groups) {
        value = (value << 16) | group;
    }
    return value;
}

std::string format_ipv4(uint32_t address) {
    return std::to_string((address >> 24) & 0xFF) + "." +
           std::to_string((address >> 16) & 0xFF) + "." +
           std::to_string((address >> 8) & 0xFF) + "." + std::to_string(address & 0xFF);
}

std::string format_ipv6(u128 address) {
    uint16_t groups[8];
    for (int i = 7; i >= 0; --i) {
        groups[i] = static_cast<uint16_t>(address & 0xFFFF);
        address >>= 16;
    }
    if (groups[0] == 0 && groups[1] == 0 && groups[2] == 0 && groups[3] == 0 &&
        groups[4] == 0 && groups[5] == 0xFFFF) {
        const uint32_t v4 = (static_cast<uint32_t>(groups[6]) << 16) | groups[7];
        return "::ffff:" + format_ipv4(v4);
    }
    int best_start = -1;
    int best_length = 0;
    int current_start = -1;
    int current_length = 0;
    for (int i = 0; i < 8; ++i) {
        if (groups[i] == 0) {
            if (current_start < 0) {
                current_start = i;
                current_length = 1;
            } else {
                current_length += 1;
            }
            if (current_length > best_length) {
                best_start = current_start;
                best_length = current_length;
            }
        } else {
            current_start = -1;
            current_length = 0;
        }
    }
    if (best_length < 2) {
        best_start = -1;
        best_length = 0;
    }
    static constexpr char kHex[] = "0123456789abcdef";
    auto append_group = [&](std::string& out, uint16_t group) {
        bool started = false;
        for (int shift = 12; shift >= 0; shift -= 4) {
            const int digit = (group >> shift) & 0xF;
            if (digit != 0 || started) {
                out.push_back(kHex[digit]);
                started = true;
            }
        }
        if (!started) {
            out.push_back('0');
        }
    };
    std::string out;
    int index = 0;
    while (index < 8) {
        if (best_start >= 0 && index == best_start) {
            out.append("::");
            index += best_length;
            continue;
        }
        if (!out.empty() && out.back() != ':') {
            out.push_back(':');
        }
        append_group(out, groups[index]);
        index += 1;
    }
    if (out.empty()) {
        return "::";
    }
    return out;
}

std::optional<std::pair<uint8_t, Range>> parse_cidr(std::string_view text) {
    text = unicode::trim(text);
    const size_t slash = text.find('/');
    if (slash == std::string_view::npos) {
        return std::nullopt;
    }
    const std::string_view address = text.substr(0, slash);
    const std::string_view prefix_text = text.substr(slash + 1);
    if (prefix_text.empty()) {
        return std::nullopt;
    }
    for (const char ch : prefix_text) {
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
    }
    if (prefix_text.size() > 1 && prefix_text[0] == '0') {
        return std::nullopt;
    }
    if (prefix_text.size() > 3) {
        return std::nullopt;
    }
    uint32_t prefix_value = 0;
    for (const char ch : prefix_text) {
        prefix_value = prefix_value * 10 + static_cast<uint32_t>(ch - '0');
    }
    if (prefix_value > 255) {
        return std::nullopt;
    }
    const uint8_t prefix = static_cast<uint8_t>(prefix_value);
    if (const auto v4 = parse_ipv4(address); v4.has_value()) {
        const auto range = range_for(32, static_cast<u128>(*v4), prefix);
        if (!range.has_value()) {
            return std::nullopt;
        }
        return std::make_pair(static_cast<uint8_t>(32), *range);
    }
    const auto v6 = parse_ipv6(address);
    if (!v6.has_value()) {
        return std::nullopt;
    }
    const auto range = range_for(128, *v6, prefix);
    if (!range.has_value()) {
        return std::nullopt;
    }
    return std::make_pair(static_cast<uint8_t>(128), *range);
}

std::vector<Block> subtract_cidrs(const std::vector<std::string>& include,
                                  const std::vector<std::string>& exclude,
                                  bool whole_when_empty) {
    const auto [include_v4, include_v6] = collect(include);
    const auto [exclude_v4, exclude_v6] = collect(exclude);
    std::vector<Block> blocks;
    struct Family {
        uint8_t bits;
        const std::vector<Range>& include;
        const std::vector<Range>& exclude;
    };
    const Family families[2] = {
        {32, include_v4, exclude_v4},
        {128, include_v6, exclude_v6},
    };
    for (const Family& family : families) {
        const std::vector<Range> included =
            family.include.empty() && whole_when_empty
                ? std::vector<Range>{Range{0, family_max(family.bits)}}
                : merge_ranges(family.include);
        const std::vector<Range> excluded = merge_ranges(family.exclude);
        for (const Range& range : subtract_ranges(included, excluded)) {
            range_to_blocks(family.bits, range, blocks);
        }
    }
    return blocks;
}

void force_host(std::vector<Block>& blocks, uint8_t bits, u128 value) {
    for (const Block& block : blocks) {
        if (block.bits == bits && covers(block, value)) {
            return;
        }
    }
    blocks.push_back(Block{bits, value, bits});
}

std::string format_address(const Block& block) {
    if (block.bits == 32) {
        return format_ipv4(static_cast<uint32_t>(block.start));
    }
    return format_ipv6(block.start);
}

}  // namespace diting::vpn
