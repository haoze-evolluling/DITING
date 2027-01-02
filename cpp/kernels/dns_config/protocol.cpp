#include "kernels/dns_config/dns_config.hpp"

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"

namespace diting::dns_config {

std::optional<Protocol> protocol_from_storage(std::string_view value) {
    const std::string upper = unicode::to_upper(value);
    if (upper == "DNS") {
        return Protocol::Plain;
    }
    if (upper == "DOH") {
        return Protocol::Doh;
    }
    if (upper == "DOT") {
        return Protocol::Dot;
    }
    return std::nullopt;
}

std::string_view storage_value(Protocol protocol) {
    if (protocol == Protocol::Doh) {
        return "DOH";
    }
    if (protocol == Protocol::Dot) {
        return "DOT";
    }
    return "DNS";
}

std::string_view go_value(Protocol protocol) {
    if (protocol == Protocol::Doh) {
        return "DOH";
    }
    if (protocol == Protocol::Dot) {
        return "DOT";
    }
    return "PLAIN";
}

int32_t default_port(Protocol protocol) {
    return protocol == Protocol::Dot ? 853 : 53;
}

std::string_view block_response(std::string_view storage) {
    if (storage == "nodata") {
        return "NODATA";
    }
    if (storage == "refused") {
        return "REFUSED";
    }
    if (storage == "zero_address") {
        return "CUSTOM_IP";
    }
    return "NXDOMAIN";
}

std::string join_host_port(std::string_view host, int32_t port) {
    if (host.find(':') != std::string_view::npos && !host.starts_with('[')) {
        return "[" + std::string(host) + "]:" + std::to_string(port);
    }
    return std::string(host) + ":" + std::to_string(port);
}

std::string server_host_port(std::string_view address, int32_t port) {
    if (address.find(':') != std::string_view::npos) {
        return "[" + strip_brackets(address) + "]:" + std::to_string(port);
    }
    return std::string(address) + ":" + std::to_string(port);
}

std::string strip_brackets(std::string_view value) {
    size_t start = 0;
    size_t end = value.size();
    if (start < end && value[start] == '[') {
        ++start;
    }
    if (end > start && value[end - 1] == ']') {
        --end;
    }
    return std::string(value.substr(start, end - start));
}

}  // namespace diting::dns_config
