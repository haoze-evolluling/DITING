#include "kernels/rule_core/ip.hpp"

#include <limits>

#include "common/ip_address.hpp"
#include "common/unicode.hpp"

namespace diting::rule_core {
namespace {

std::optional<uint8_t> parse_u8(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    if (text[0] == '+') {
        index = 1;
    }
    if (index >= text.size()) {
        return std::nullopt;
    }
    uint32_t value = 0;
    for (; index < text.size(); ++index) {
        const char ch = text[index];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        value = value * 10 + static_cast<uint32_t>(ch - '0');
        if (value > 255) {
            return std::nullopt;
        }
    }
    return static_cast<uint8_t>(value);
}

bool all_whitespace_or_separator(std::string_view value) {
    size_t pos = 0;
    while (pos < value.size()) {
        char32_t cp = 0;
        unicode::decode_next(value, pos, cp);
        if (unicode::is_whitespace(cp) || cp == ',' || cp == ';' || cp == '!') {
            return true;
        }
    }
    return false;
}

std::optional<std::string> ip_literal_candidate(std::string_view value) {
    std::string_view stripped;
    if (value.starts_with("||")) {
        stripped = value.substr(2);
    } else {
        size_t index = 0;
        while (index < value.size() && value[index] == '|') {
            ++index;
        }
        stripped = value.substr(index);
    }
    size_t end = stripped.size();
    while (end > 0 && (stripped[end - 1] == '|' || stripped[end - 1] == '^')) {
        --end;
    }
    const std::string_view candidate = unicode::trim(stripped.substr(0, end));
    if (candidate.empty() || all_whitespace_or_separator(candidate)) {
        return std::nullopt;
    }
    const size_t slash = candidate.find('/');
    const std::string_view base =
        slash == std::string_view::npos ? candidate : candidate.substr(0, slash);
    if (!ip::parse(base).has_value()) {
        return std::nullopt;
    }
    return std::string(candidate);
}

bool is_public_blockable_v4(const ip::V4& address) {
    const auto& o = address.octets;
    if (o[0] == 127) {
        return false;
    }
    if (o[0] == 10 || (o[0] == 172 && o[1] >= 16 && o[1] <= 31) ||
        (o[0] == 192 && o[1] == 168)) {
        return false;
    }
    if (o[0] == 169 && o[1] == 254) {
        return false;
    }
    if (o[0] == 255 && o[1] == 255 && o[2] == 255 && o[3] == 255) {
        return false;
    }
    if ((o[0] == 192 && o[1] == 0 && o[2] == 2) || (o[0] == 198 && o[1] == 51 && o[2] == 100) ||
        (o[0] == 203 && o[1] == 0 && o[2] == 113)) {
        return false;
    }
    if (o[0] >= 224 && o[0] <= 239) {
        return false;
    }
    if (o[0] == 0 && o[1] == 0 && o[2] == 0 && o[3] == 0) {
        return false;
    }
    if (o[0] == 0 || (o[0] == 100 && (o[1] & 0xC0) == 64)) {
        return false;
    }
    return true;
}

bool is_public_blockable_v6(const ip::V6& address) {
    const auto& o = address.octets;
    bool loopback = true;
    for (size_t index = 0; index < 15; ++index) {
        if (o[index] != 0) {
            loopback = false;
            break;
        }
    }
    if (loopback && o[15] == 1) {
        return false;
    }
    bool unspecified = true;
    for (const uint8_t byte : o) {
        if (byte != 0) {
            unspecified = false;
            break;
        }
    }
    if (unspecified) {
        return false;
    }
    if (o[0] == 0xFF) {
        return false;
    }
    if (o[0] == 0xFE && (o[1] & 0xC0) == 0x80) {
        return false;
    }
    if ((o[0] & 0xFE) == 0xFC) {
        return false;
    }
    if (ip::to_ipv4_mapped(address).has_value()) {
        return false;
    }
    return true;
}

uint32_t mask4(uint8_t prefix) {
    if (prefix == 0) {
        return 0;
    }
    return prefix >= 32 ? 0xFFFFFFFFu : (0xFFFFFFFFu << (32 - prefix));
}

unsigned __int128 mask6(uint8_t prefix) {
    if (prefix == 0) {
        return 0;
    }
    if (prefix >= 128) {
        return ~static_cast<unsigned __int128>(0);
    }
    return (~static_cast<unsigned __int128>(0)) << (128 - prefix);
}

std::optional<std::string> public_ip_cidr(std::string_view text) {
    const size_t slash = text.find('/');
    std::string_view base = text;
    std::optional<uint8_t> prefix;
    if (slash != std::string_view::npos) {
        base = text.substr(0, slash);
        prefix = parse_u8(text.substr(slash + 1));
        if (!prefix.has_value()) {
            return std::nullopt;
        }
    }
    const auto parsed = ip::parse(base);
    if (!parsed.has_value()) {
        return std::nullopt;
    }
    if (const auto* v6_ptr = std::get_if<ip::V6>(&*parsed)) {
        if (const auto mapped = ip::to_ipv4_mapped(*v6_ptr); mapped.has_value()) {
            const uint8_t bits = prefix.value_or(32);
            if (bits > 32 || bits < 8 || !is_public_blockable_v4(*mapped)) {
                return std::nullopt;
            }
            if (bits == 32) {
                return ip::format_v4(*mapped);
            }
            ip::V4 network;
            for (size_t index = 0; index < 4; ++index) {
                network.octets[index] = mapped->octets[index];
            }
            uint32_t value = (static_cast<uint32_t>(network.octets[0]) << 24) |
                             (static_cast<uint32_t>(network.octets[1]) << 16) |
                             (static_cast<uint32_t>(network.octets[2]) << 8) |
                             static_cast<uint32_t>(network.octets[3]);
            value &= mask4(bits);
            network.octets[0] = static_cast<uint8_t>((value >> 24) & 0xFF);
            network.octets[1] = static_cast<uint8_t>((value >> 16) & 0xFF);
            network.octets[2] = static_cast<uint8_t>((value >> 8) & 0xFF);
            network.octets[3] = static_cast<uint8_t>(value & 0xFF);
            return ip::format_v4(network) + "/" + std::to_string(bits);
        }
        const ip::V6& v6 = *v6_ptr;
        const uint8_t bits = prefix.value_or(128);
        if (bits > 128 || bits < 16 || !is_public_blockable_v6(v6)) {
            return std::nullopt;
        }
        if (bits == 128) {
            return ip::format_v6(v6);
        }
        unsigned __int128 value = 0;
        for (const uint8_t byte : v6.octets) {
            value = (value << 8) | byte;
        }
        value &= mask6(bits);
        ip::V6 network;
        for (size_t index = 0; index < 16; ++index) {
            network.octets[15 - index] = static_cast<uint8_t>(value & 0xFF);
            value >>= 8;
        }
        return ip::format_v6(network) + "/" + std::to_string(bits);
    }
    const ip::V4& v4 = std::get<ip::V4>(*parsed);
    const uint8_t bits = prefix.value_or(32);
    if (bits > 32 || bits < 8 || !is_public_blockable_v4(v4)) {
        return std::nullopt;
    }
    if (bits == 32) {
        return ip::format_v4(v4);
    }
    uint32_t value = (static_cast<uint32_t>(v4.octets[0]) << 24) |
                     (static_cast<uint32_t>(v4.octets[1]) << 16) |
                     (static_cast<uint32_t>(v4.octets[2]) << 8) |
                     static_cast<uint32_t>(v4.octets[3]);
    value &= mask4(bits);
    ip::V4 network;
    network.octets[0] = static_cast<uint8_t>((value >> 24) & 0xFF);
    network.octets[1] = static_cast<uint8_t>((value >> 16) & 0xFF);
    network.octets[2] = static_cast<uint8_t>((value >> 8) & 0xFF);
    network.octets[3] = static_cast<uint8_t>(value & 0xFF);
    return ip::format_v4(network) + "/" + std::to_string(bits);
}

}  // namespace

const char* rewrite_type_for(std::string_view address) {
    return address.find(':') != std::string_view::npos ? kRewriteIpv6 : kRewriteIpv4;
}

IpCandidate IpCandidate::not_ip() {
    return IpCandidate{};
}

IpCandidate IpCandidate::ignored() {
    IpCandidate candidate;
    candidate.kind = Kind::Ignored;
    return candidate;
}

IpCandidate IpCandidate::from_rule(ParsedIpRule rule) {
    IpCandidate candidate;
    candidate.kind = Kind::Rule;
    candidate.rule = std::move(rule);
    return candidate;
}

IpCandidate parse_ip_rule(std::string_view value, std::string_view original, bool is_allow) {
    const auto candidate = ip_literal_candidate(value);
    if (!candidate.has_value()) {
        return IpCandidate::not_ip();
    }
    const auto cidr = public_ip_cidr(*candidate);
    if (!cidr.has_value()) {
        return IpCandidate::ignored();
    }
    ParsedIpRule rule;
    rule.cidr = *cidr;
    rule.raw_line = std::string(original);
    rule.is_allow = is_allow;
    return IpCandidate::from_rule(std::move(rule));
}

}  // namespace diting::rule_core
