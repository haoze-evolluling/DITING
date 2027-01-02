#include "kernels/dns_config/dns_config.hpp"

#include <cstdint>
#include <expected>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/dns_config/json_writer.hpp"

namespace diting::dns_config {
namespace {

bool parse_decimal_octet(std::string_view text, uint32_t& value) {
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

std::optional<uint32_t> parse_ipv4(std::string_view text) {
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
        if (!parse_decimal_octet(segment, parts[part])) {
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
            const auto ipv4 = parse_ipv4(token);
            if (!ipv4.has_value()) {
                return std::nullopt;
            }
            groups.push_back(static_cast<uint16_t>((*ipv4 >> 16) & 0xFFFF));
            groups.push_back(static_cast<uint16_t>(*ipv4 & 0xFFFF));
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

bool valid_ipv6(std::string_view text) {
    if (text.empty() || text.find('%') != std::string_view::npos) {
        return false;
    }
    const size_t double_colon = text.find("::");
    if (double_colon != std::string_view::npos &&
        text.find("::", double_colon + 2) != std::string_view::npos) {
        return false;
    }
    if (double_colon == std::string_view::npos) {
        const auto parsed = parse_groups(text, true);
        return parsed.has_value() && parsed->size() == 8;
    }
    const std::string_view left_text = text.substr(0, double_colon);
    const std::string_view right_text = text.substr(double_colon + 2);
    if (left_text.starts_with(':') || (!right_text.empty() && right_text.back() == ':')) {
        return false;
    }
    const auto left = parse_groups(left_text, false);
    const auto right = parse_groups(right_text, true);
    if (!left.has_value() || !right.has_value()) {
        return false;
    }
    return left->size() + right->size() < 8;
}

bool contains_whitespace(std::string_view text) {
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        unicode::decode_next(text, pos, cp);
        if (unicode::is_whitespace(cp)) {
            return true;
        }
    }
    return false;
}

bool https_host_present(std::string_view address) {
    const std::string_view rest = address.substr(8);
    const size_t delimiter = rest.find_first_of("/?#");
    const std::string_view authority =
        delimiter == std::string_view::npos ? rest : rest.substr(0, delimiter);
    const size_t at = authority.rfind('@');
    const std::string_view host_port = at == std::string_view::npos ? authority : authority.substr(at + 1);
    if (!host_port.empty() && host_port.front() == '[') {
        const std::string_view inner = host_port.substr(1);
        const size_t close = inner.find(']');
        if (close == std::string_view::npos) {
            return false;
        }
        const std::string_view inner_address = inner.substr(0, close);
        const std::string_view tail = inner.substr(close + 1);
        if (!tail.empty() && tail.front() != ':') {
            return false;
        }
        return valid_ipv6(inner_address);
    }
    std::string_view host = host_port;
    const size_t colon = host_port.rfind(':');
    if (colon != std::string_view::npos) {
        const std::string_view tail = host_port.substr(colon + 1);
        bool all_digits = true;
        for (const char ch : tail) {
            if (ch < '0' || ch > '9') {
                all_digits = false;
                break;
            }
        }
        if (all_digits) {
            host = host_port.substr(0, colon);
        }
    }
    return !host.empty() && !contains_whitespace(host);
}

std::optional<std::string> text_field(const json::Value& record, std::string_view key) {
    const auto text = json::as_str(json::member(record, key));
    if (!text.has_value()) {
        return std::nullopt;
    }
    return std::string(*text);
}

}  // namespace

std::string ServerUpstream::host_port() const {
    return server_host_port(address, port);
}

std::vector<ServerUpstream> parse_custom_upstreams(const std::optional<std::string>& raw) {
    std::vector<ServerUpstream> upstreams;
    if (!raw.has_value() || raw->empty()) {
        return upstreams;
    }
    const auto parsed = json::parse(*raw);
    if (!parsed.has_value() || !parsed->is_array()) {
        return upstreams;
    }
    upstreams.reserve(parsed->size());
    for (const auto& item : *parsed) {
        if (!item.is_object()) {
            continue;
        }
        const auto id_text = text_field(item, "id");
        const auto name_text = text_field(item, "name");
        const auto address_text = text_field(item, "address");
        if (!id_text.has_value() || !name_text.has_value() || !address_text.has_value()) {
            continue;
        }
        const std::string_view id = unicode::trim(*id_text);
        const std::string_view name = unicode::trim(*name_text);
        const std::string_view address = unicode::trim(*address_text);
        if (id.empty() || name.empty() || address.empty()) {
            continue;
        }
        const Protocol protocol =
            text_field(item, "protocol")
                .and_then([](const std::string& value) { return protocol_from_storage(value); })
                .value_or(Protocol::Plain);
        int32_t port = default_port(protocol);
        if (const auto raw_port = json::as_i64(json::member(item, "port"));
            raw_port.has_value() && *raw_port >= INT32_MIN && *raw_port <= INT32_MAX) {
            port = static_cast<int32_t>(*raw_port);
        }
        if (protocol == Protocol::Doh) {
            if (!unicode::to_lower(address).starts_with("https://")) {
                continue;
            }
            upstreams.push_back(
                ServerUpstream{std::string(id), std::string(name), protocol, std::string(address),
                               port});
        } else {
            if (port < 1 || port > 65535) {
                continue;
            }
            upstreams.push_back(
                ServerUpstream{std::string(id), std::string(name), protocol, std::string(address),
                               port});
        }
    }
    return upstreams;
}

std::string encode_custom_upstreams(const std::vector<ServerUpstream>& upstreams) {
    std::string out;
    out.push_back('[');
    bool first_row = true;
    for (const auto& upstream : upstreams) {
        json_writer::comma(out, first_row);
        out.push_back('{');
        bool first = true;
        json_writer::field_string(out, first, "id", upstream.id);
        json_writer::field_string(out, first, "name", upstream.name);
        json_writer::field_string(out, first, "protocol", storage_value(upstream.protocol));
        json_writer::field_string(out, first, "address", upstream.address);
        json_writer::field_i32(out, first, "port", upstream.port);
        out.push_back('}');
    }
    out.push_back(']');
    return out;
}

std::string normalize_address(Protocol protocol, std::string_view address) {
    if (protocol == Protocol::Doh) {
        return std::string(unicode::trim(address));
    }
    return strip_brackets(unicode::trim(address));
}

std::expected<void, UpstreamInvalid> validate_upstream(std::string_view name, Protocol protocol,
                                                       std::string_view address, int32_t port) {
    if (unicode::trim(name).empty()) {
        return std::unexpected(UpstreamInvalid::NameRequired);
    }
    const std::string_view trimmed = unicode::trim(address);
    if (trimmed.empty()) {
        return std::unexpected(UpstreamInvalid::AddressRequired);
    }
    if (protocol == Protocol::Doh) {
        if (!unicode::to_lower(trimmed).starts_with("https://")) {
            return std::unexpected(UpstreamInvalid::DohNeedsHttps);
        }
        if (!https_host_present(trimmed)) {
            return std::unexpected(UpstreamInvalid::DohInvalidUrl);
        }
        return {};
    }
    if (port < 1 || port > 65535) {
        return std::unexpected(UpstreamInvalid::PortRange);
    }
    const std::string bare = strip_brackets(trimmed);
    if (bare.find(':') != std::string::npos && !valid_ipv6(bare)) {
        return std::unexpected(UpstreamInvalid::Ipv6Invalid);
    }
    return {};
}

}  // namespace diting::dns_config
