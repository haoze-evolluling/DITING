#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace diting::vpn {

using u128 = unsigned __int128;

struct Range {
    u128 start = 0;
    u128 end = 0;
};

struct Block {
    uint8_t bits = 0;
    u128 start = 0;
    uint8_t prefix = 0;
};

std::optional<uint32_t> parse_ipv4(std::string_view text);
std::optional<u128> parse_ipv6(std::string_view text);
std::string format_ipv4(uint32_t address);
std::string format_ipv6(u128 address);

std::optional<std::pair<uint8_t, Range>> parse_cidr(std::string_view text);
std::vector<Block> subtract_cidrs(const std::vector<std::string>& include,
                                  const std::vector<std::string>& exclude,
                                  bool whole_when_empty);
void force_host(std::vector<Block>& blocks, uint8_t bits, u128 value);
std::string format_address(const Block& block);

}  // namespace diting::vpn
