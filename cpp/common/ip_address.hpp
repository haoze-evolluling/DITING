#pragma once

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <variant>

namespace diting::ip {

struct V4 {
    std::array<uint8_t, 4> octets{};
    bool operator==(const V4&) const = default;
};

struct V6 {
    std::array<uint8_t, 16> octets{};
    bool operator==(const V6&) const = default;
};

using Address = std::variant<V4, V6>;

std::optional<V4> parse_v4(std::string_view text);
std::optional<V6> parse_v6(std::string_view text);
std::optional<Address> parse(std::string_view text);
std::string format_v4(const V4& address);
std::string format_v6(const V6& address);
std::optional<V4> to_ipv4_mapped(const V6& address);

}  // namespace diting::ip
