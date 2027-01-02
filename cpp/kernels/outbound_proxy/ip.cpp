#include <array>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/outbound_proxy/outbound_proxy.hpp"

namespace diting::outbound_proxy {
namespace {

using Ipv4 = std::array<uint8_t, 4>;
using Ipv6 = std::array<uint8_t, 16>;

std::optional<Ipv4> parse_ipv4(std::string_view text) {
    Ipv4 out{};
    size_t start = 0;
    for (int part = 0; part < 4; ++part) {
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
            if (ch < '0' || ch > '9') {
                return std::nullopt;
            }
            value = value * 10 + static_cast<uint32_t>(ch - '0');
        }
        if (value > 255) {
            return std::nullopt;
        }
        out[static_cast<size_t>(part)] = static_cast<uint8_t>(value);
        if (part < 3) {
            start = dot + 1;
        }
    }
    return out;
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
            const auto v4 = parse_ipv4(token);
            if (!v4.has_value()) {
                return std::nullopt;
            }
            groups.push_back(static_cast<uint16_t>(((*v4)[0] << 8) | (*v4)[1]));
            groups.push_back(static_cast<uint16_t>(((*v4)[2] << 8) | (*v4)[3]));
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

std::optional<Ipv6> parse_ipv6(std::string_view text) {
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
    Ipv6 bytes{};
    for (size_t index = 0; index < 8; ++index) {
        bytes[index * 2] = static_cast<uint8_t>(groups[index] >> 8);
        bytes[index * 2 + 1] = static_cast<uint8_t>(groups[index] & 0xFF);
    }
    return bytes;
}

std::string dotted(const uint8_t* octets) {
    return std::to_string(octets[0]) + "." + std::to_string(octets[1]) + "." +
           std::to_string(octets[2]) + "." + std::to_string(octets[3]);
}

}  // namespace

std::optional<std::string> normalize_host(std::string_view value) {
    const std::string_view trimmed = unicode::trim(value);
    if (const auto v4 = parse_ipv4(trimmed); v4.has_value()) {
        if ((*v4)[0] != 127) {
            return std::nullopt;
        }
        return dotted(v4->data());
    }
    const auto v6 = parse_ipv6(trimmed);
    if (!v6.has_value()) {
        return std::nullopt;
    }
    bool mapped = true;
    for (size_t index = 0; index < 10; ++index) {
        if ((*v6)[index] != 0) {
            mapped = false;
            break;
        }
    }
    if (mapped && (*v6)[10] == 0xFF && (*v6)[11] == 0xFF) {
        if ((*v6)[12] != 127) {
            return std::nullopt;
        }
        return dotted(v6->data() + 12);
    }
    bool loopback = true;
    for (size_t index = 0; index < 15; ++index) {
        if ((*v6)[index] != 0) {
            loopback = false;
            break;
        }
    }
    if (loopback && (*v6)[15] == 1) {
        return "::1";
    }
    return std::nullopt;
}

}  // namespace diting::outbound_proxy
