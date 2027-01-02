#include "common/ip_address.hpp"

#include <vector>

namespace diting::ip {
namespace {

bool is_digit(char value) {
    return value >= '0' && value <= '9';
}

std::optional<uint16_t> parse_hex_group(std::string_view text) {
    if (text.empty() || text.size() > 4) {
        return std::nullopt;
    }
    uint32_t value = 0;
    for (const char ch : text) {
        uint32_t digit = 0;
        if (ch >= '0' && ch <= '9') {
            digit = static_cast<uint32_t>(ch - '0');
        } else if (ch >= 'a' && ch <= 'f') {
            digit = static_cast<uint32_t>(ch - 'a' + 10);
        } else if (ch >= 'A' && ch <= 'F') {
            digit = static_cast<uint32_t>(ch - 'A' + 10);
        } else {
            return std::nullopt;
        }
        value = (value << 4) | digit;
    }
    return static_cast<uint16_t>(value);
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
            const auto v4 = parse_v4(token);
            if (!v4.has_value()) {
                return std::nullopt;
            }
            groups.push_back(static_cast<uint16_t>((v4->octets[0] << 8) | v4->octets[1]));
            groups.push_back(static_cast<uint16_t>((v4->octets[2] << 8) | v4->octets[3]));
            return groups;
        }
        const auto group = parse_hex_group(token);
        if (!group.has_value()) {
            return std::nullopt;
        }
        groups.push_back(*group);
        if (colon == std::string_view::npos) {
            return groups;
        }
        start = colon + 1;
    }
}

}  // namespace

std::optional<V4> parse_v4(std::string_view text) {
    V4 out;
    size_t start = 0;
    for (size_t part = 0; part < 4; ++part) {
        const size_t dot = text.find('.', start);
        if (part < 3 && dot == std::string_view::npos) {
            return std::nullopt;
        }
        if (part == 3 && dot != std::string_view::npos) {
            return std::nullopt;
        }
        const std::string_view segment =
            dot == std::string_view::npos ? text.substr(start) : text.substr(start, dot - start);
        if (segment.empty() || segment.size() > 3) {
            return std::nullopt;
        }
        if (segment.size() > 1 && segment[0] == '0') {
            return std::nullopt;
        }
        uint32_t value = 0;
        for (const char ch : segment) {
            if (!is_digit(ch)) {
                return std::nullopt;
            }
            value = value * 10 + static_cast<uint32_t>(ch - '0');
        }
        if (value > 255) {
            return std::nullopt;
        }
        out.octets[part] = static_cast<uint8_t>(value);
        if (part < 3) {
            start = dot + 1;
        }
    }
    return out;
}

std::optional<V6> parse_v6(std::string_view text) {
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
        if ((!left_text.empty() && left_text.front() == ':') ||
            (!right_text.empty() && right_text.back() == ':')) {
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
    std::array<uint16_t, 8> groups{};
    for (size_t index = 0; index < left.size(); ++index) {
        groups[index] = left[index];
    }
    const size_t right_offset = 8 - right.size();
    for (size_t index = 0; index < right.size(); ++index) {
        groups[right_offset + index] = right[index];
    }
    V6 result;
    for (size_t index = 0; index < 8; ++index) {
        result.octets[index * 2] = static_cast<uint8_t>(groups[index] >> 8);
        result.octets[index * 2 + 1] = static_cast<uint8_t>(groups[index] & 0xFF);
    }
    return result;
}

std::optional<Address> parse(std::string_view text) {
    if (const auto v4 = parse_v4(text); v4.has_value()) {
        return Address{*v4};
    }
    if (const auto v6 = parse_v6(text); v6.has_value()) {
        return Address{*v6};
    }
    return std::nullopt;
}

std::string format_v4(const V4& address) {
    return std::to_string(address.octets[0]) + "." + std::to_string(address.octets[1]) + "." +
           std::to_string(address.octets[2]) + "." + std::to_string(address.octets[3]);
}

std::optional<V4> to_ipv4_mapped(const V6& address) {
    for (size_t index = 0; index < 10; ++index) {
        if (address.octets[index] != 0) {
            return std::nullopt;
        }
    }
    if (address.octets[10] != 0xFF || address.octets[11] != 0xFF) {
        return std::nullopt;
    }
    return V4{{address.octets[12], address.octets[13], address.octets[14], address.octets[15]}};
}

std::string format_v6(const V6& address) {
    if (const auto mapped = to_ipv4_mapped(address); mapped.has_value()) {
        return "::ffff:" + format_v4(*mapped);
    }
    std::array<uint16_t, 8> groups{};
    for (size_t index = 0; index < 8; ++index) {
        groups[index] = static_cast<uint16_t>(
            (static_cast<uint16_t>(address.octets[index * 2]) << 8) | address.octets[index * 2 + 1]);
    }
    size_t best_start = 8;
    size_t best_length = 0;
    size_t index = 0;
    while (index < 8) {
        if (groups[index] != 0) {
            ++index;
            continue;
        }
        const size_t start = index;
        while (index < 8 && groups[index] == 0) {
            ++index;
        }
        const size_t length = index - start;
        if (length > best_length) {
            best_length = length;
            best_start = start;
        }
    }
    if (best_length < 2) {
        best_start = 8;
        best_length = 0;
    }
    std::string out;
    for (size_t position = 0; position < 8;) {
        if (position == best_start) {
            out += "::";
            position += best_length;
            continue;
        }
        if (!out.empty() && out.back() != ':') {
            out.push_back(':');
        }
        static constexpr char kHex[] = "0123456789abcdef";
        const uint16_t value = groups[position];
        bool started = false;
        for (int shift = 12; shift >= 0; shift -= 4) {
            const uint8_t digit = static_cast<uint8_t>((value >> shift) & 0xF);
            if (digit != 0 || started || shift == 0) {
                out.push_back(kHex[digit]);
                started = true;
            }
        }
        ++position;
    }
    return out;
}

}  // namespace diting::ip
