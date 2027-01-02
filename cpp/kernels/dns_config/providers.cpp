#include "kernels/dns_config/dns_config.hpp"

#include <bit>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <tuple>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/dns_config/json_writer.hpp"

namespace diting::dns_config {
namespace {

std::optional<std::string> text_field(const json::Value& record, std::string_view key) {
    const auto text = json::as_str(json::member(record, key));
    if (!text.has_value()) {
        return std::nullopt;
    }
    return std::string(*text);
}

int32_t wrap_i64_to_i32(int64_t value) {
    return std::bit_cast<int32_t>(static_cast<uint32_t>(static_cast<uint64_t>(value)));
}

std::optional<int32_t> parse_i32_strict(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t pos = 0;
    bool negative = false;
    if (text[0] == '+' || text[0] == '-') {
        negative = text[0] == '-';
        pos = 1;
        if (pos == text.size()) {
            return std::nullopt;
        }
    }
    const uint64_t limit = negative ? 2147483648ull : 2147483647ull;
    uint64_t value = 0;
    for (; pos < text.size(); ++pos) {
        const char ch = text[pos];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        const uint64_t digit = static_cast<uint64_t>(ch - '0');
        if (value > (limit - digit) / 10) {
            return std::nullopt;
        }
        value = value * 10 + digit;
    }
    if (negative) {
        if (value == 2147483648ull) {
            return INT32_MIN;
        }
        return -static_cast<int32_t>(value);
    }
    return static_cast<int32_t>(value);
}

}  // namespace

std::string Provider::host_port() const {
    return join_host_port(host, port);
}

std::string Provider::address() const {
    if (protocol == Protocol::Doh) {
        return url;
    }
    return host_port();
}

std::tuple<std::string, std::string, int32_t> split_address(Protocol protocol,
                                                             std::string_view address) {
    const std::string_view trimmed = unicode::trim(address);
    if (protocol == Protocol::Doh) {
        return {std::string(trimmed), "", 853};
    }
    const size_t separator = trimmed.rfind(':');
    if (separator == std::string_view::npos || separator == 0) {
        return {"", std::string(trimmed), default_port(protocol)};
    }
    const std::string_view host = trimmed.substr(0, separator);
    const std::string_view port_text = trimmed.substr(separator + 1);
    const int32_t port = parse_i32_strict(port_text).value_or(default_port(protocol));
    return {"", std::string(host), port};
}

std::vector<Provider> parse_user_providers(const std::optional<std::string>& raw) {
    std::vector<Provider> providers;
    if (!raw.has_value() || raw->empty()) {
        return providers;
    }
    const auto parsed = json::parse(*raw);
    if (!parsed.has_value() || !parsed->is_array()) {
        return providers;
    }
    providers.reserve(parsed->size());
    for (const auto& item : *parsed) {
        if (!item.is_object()) {
            continue;
        }
        const auto protocol_text = text_field(item, "protocol");
        if (!protocol_text.has_value()) {
            continue;
        }
        const auto protocol = protocol_from_storage(*protocol_text);
        if (!protocol.has_value()) {
            continue;
        }
        const auto id = text_field(item, "id");
        const auto name = text_field(item, "name");
        if (!id.has_value() || !name.has_value() || id->empty() || name->empty()) {
            continue;
        }
        const std::string url =
            std::string(unicode::trim(text_field(item, "url").value_or("")));
        const std::string host =
            std::string(unicode::trim(text_field(item, "host").value_or("")));
        int32_t port = default_port(*protocol);
        if (const auto port_value = json::as_i64(json::member(item, "port"));
            port_value.has_value()) {
            port = wrap_i64_to_i32(*port_value);
        }
        if (*protocol == Protocol::Doh) {
            if (!unicode::to_lower(url).starts_with("https://")) {
                continue;
            }
            providers.push_back(Provider{*id, *name, *protocol, url, "", port});
        } else {
            if (host.empty() || port < 1 || port > 65535) {
                continue;
            }
            providers.push_back(Provider{*id, *name, *protocol, "", host, port});
        }
    }
    return providers;
}

std::string encode_user_providers(const std::vector<Provider>& providers) {
    std::string out;
    out.push_back('[');
    bool first_row = true;
    for (const auto& provider : providers) {
        json_writer::comma(out, first_row);
        out.push_back('{');
        bool first = true;
        json_writer::field_string(out, first, "id", provider.id);
        json_writer::field_string(out, first, "name", provider.name);
        json_writer::field_string(out, first, "protocol", storage_value(provider.protocol));
        json_writer::field_string(out, first, "url", provider.url);
        json_writer::field_string(out, first, "host", provider.host);
        json_writer::field_i32(out, first, "port", provider.port);
        out.push_back('}');
    }
    out.push_back(']');
    return out;
}

std::vector<Provider> upsert_user_provider(const std::vector<Provider>& providers,
                                           std::string_view id, std::string_view name,
                                           Protocol protocol, std::string_view address) {
    auto [url, host, port] = split_address(protocol, address);
    const Provider record{std::string(id), std::string(unicode::trim(name)), protocol, url, host,
                          port};
    std::vector<Provider> output;
    output.reserve(providers.size() + 1);
    bool replaced = false;
    for (const auto& provider : providers) {
        if (provider.id == id) {
            output.push_back(record);
            replaced = true;
        } else {
            output.push_back(provider);
        }
    }
    if (!replaced) {
        output.push_back(record);
    }
    return output;
}

}  // namespace diting::dns_config
