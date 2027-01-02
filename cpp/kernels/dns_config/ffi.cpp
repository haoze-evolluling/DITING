#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/export.hpp"
#include "common/ffi_abi.hpp"
#include "kernels/dns_config/dns_config.hpp"
#include "kernels/dns_config/input.hpp"
#include "kernels/dns_config/wire.hpp"

namespace diting::dns_config {
namespace {

constexpr uint32_t kMagic = 0x31434444u;
constexpr uint8_t kOpSplitAddress = 0;
constexpr uint8_t kOpParseProviders = 1;
constexpr uint8_t kOpEncodeProviders = 2;
constexpr uint8_t kOpUpsertProvider = 3;
constexpr uint8_t kOpJoinHostPort = 4;
constexpr uint8_t kOpParseBootstrap = 5;
constexpr uint8_t kOpEncodeBootstrap = 6;
constexpr uint8_t kOpParseUpstreams = 0;
constexpr uint8_t kOpEncodeUpstreams = 1;
constexpr uint8_t kOpValidateUpstream = 2;
constexpr uint8_t kOpNormalizeAddress = 3;
constexpr uint8_t kOpServerHostPort = 4;

void header(wire::Writer& writer) {
    writer.u32(kMagic);
    writer.u32(kAbiVersion);
}

std::string_view input_view(const uint8_t* input, size_t len) {
    if (input == nullptr || len == 0) {
        return {};
    }
    return {reinterpret_cast<const char*>(input), len};
}

void write_providers(wire::Writer& writer, const std::vector<Provider>& providers) {
    writer.u32(static_cast<uint32_t>(providers.size()));
    for (const auto& provider : providers) {
        writer.string(provider.id);
        writer.string(provider.name);
        writer.string(storage_value(provider.protocol));
        writer.string(provider.url);
        writer.string(provider.host);
        writer.i32(provider.port);
    }
}

void write_bootstrap(wire::Writer& writer, const std::vector<BootstrapEntry>& entries) {
    writer.u32(static_cast<uint32_t>(entries.size()));
    for (const auto& entry : entries) {
        writer.string(entry.id);
        writer.string(entry.name);
        writer.string(entry.ip);
    }
}

void write_bootstrap_rows(wire::Writer& writer, const std::vector<BootstrapRow>& rows) {
    writer.u32(static_cast<uint32_t>(rows.size()));
    for (const auto& row : rows) {
        writer.string(row.id);
        writer.string(row.name);
        writer.string(row.ip);
        writer.boolean(row.enabled);
    }
}

void write_upstreams(wire::Writer& writer, const std::vector<ServerUpstream>& upstreams) {
    writer.u32(static_cast<uint32_t>(upstreams.size()));
    for (const auto& upstream : upstreams) {
        writer.string(upstream.id);
        writer.string(upstream.name);
        writer.string(storage_value(upstream.protocol));
        writer.string(upstream.address);
        writer.i32(upstream.port);
    }
}

std::optional<Protocol> read_protocol(wire::Reader& reader) {
    const auto storage = reader.string();
    if (!storage.has_value()) {
        return std::nullopt;
    }
    return protocol_from_storage(*storage).value_or(Protocol::Plain);
}

std::optional<std::string> handle_tunnel(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto settings = input::tunnel_settings(reader);
    if (!settings.has_value()) {
        return std::nullopt;
    }
    const auto preset_providers = input::read_providers(reader);
    if (!preset_providers.has_value()) {
        return std::nullopt;
    }
    const auto preset_bootstrap = input::read_bootstrap(reader);
    if (!preset_bootstrap.has_value()) {
        return std::nullopt;
    }
    const TunnelConfig config = build_tunnel(*settings, *preset_providers, *preset_bootstrap);
    wire::Writer writer;
    header(writer);
    writer.string(config.mode);
    writer.string(config.document);
    write_providers(writer, config.providers);
    write_bootstrap(writer, config.bootstrap);
    return writer.finish();
}

std::optional<std::string> handle_server(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto settings = input::server_settings(reader);
    if (!settings.has_value()) {
        return std::nullopt;
    }
    const auto preset_upstreams = input::read_upstreams(reader);
    if (!preset_upstreams.has_value()) {
        return std::nullopt;
    }
    const auto config = build_server(*settings, *preset_upstreams);
    if (!config.has_value()) {
        return std::nullopt;
    }
    wire::Writer writer;
    header(writer);
    writer.i32(config->port);
    writer.string(config->mode);
    writer.string(config->document);
    write_upstreams(writer, config->providers);
    return writer.finish();
}

std::optional<std::string> handle_providers(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    wire::Writer writer;
    header(writer);
    switch (*op) {
        case kOpSplitAddress: {
            const auto protocol = read_protocol(reader);
            const auto address = reader.string();
            if (!protocol.has_value() || !address.has_value()) {
                return std::nullopt;
            }
            const auto [url, host, port] = split_address(*protocol, *address);
            writer.string(url);
            writer.string(host);
            writer.i32(port);
            break;
        }
        case kOpParseProviders: {
            const auto raw = reader.opt_string();
            if (!raw.has_value()) {
                return std::nullopt;
            }
            write_providers(writer, parse_user_providers(*raw));
            break;
        }
        case kOpEncodeProviders: {
            const auto records = input::read_providers(reader);
            if (!records.has_value()) {
                return std::nullopt;
            }
            writer.string(encode_user_providers(*records));
            break;
        }
        case kOpUpsertProvider: {
            const auto records = input::read_providers(reader);
            const auto id = reader.string();
            const auto name = reader.string();
            const auto protocol = read_protocol(reader);
            const auto address = reader.string();
            if (!records.has_value() || !id.has_value() || !name.has_value() ||
                !protocol.has_value() || !address.has_value()) {
                return std::nullopt;
            }
            write_providers(writer,
                            upsert_user_provider(*records, *id, *name, *protocol, *address));
            break;
        }
        case kOpJoinHostPort: {
            const auto host = reader.string();
            const auto port = reader.i32();
            if (!host.has_value() || !port.has_value()) {
                return std::nullopt;
            }
            writer.string(join_host_port(*host, *port));
            break;
        }
        case kOpParseBootstrap: {
            const auto raw = reader.opt_string();
            if (!raw.has_value()) {
                return std::nullopt;
            }
            write_bootstrap_rows(writer, parse_custom_bootstrap(*raw));
            break;
        }
        case kOpEncodeBootstrap: {
            const auto rows = input::read_bootstrap_rows(reader);
            if (!rows.has_value()) {
                return std::nullopt;
            }
            writer.string(encode_custom_bootstrap(*rows));
            break;
        }
        default:
            return std::nullopt;
    }
    return writer.finish();
}

std::optional<std::string> handle_upstreams(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    wire::Writer writer;
    header(writer);
    switch (*op) {
        case kOpParseUpstreams: {
            const auto raw = reader.opt_string();
            if (!raw.has_value()) {
                return std::nullopt;
            }
            write_upstreams(writer, parse_custom_upstreams(*raw));
            break;
        }
        case kOpEncodeUpstreams: {
            const auto records = input::read_upstreams(reader);
            if (!records.has_value()) {
                return std::nullopt;
            }
            writer.string(encode_custom_upstreams(*records));
            break;
        }
        case kOpValidateUpstream: {
            const auto name = reader.string();
            const auto protocol = read_protocol(reader);
            const auto address = reader.string();
            const auto port = reader.i32();
            if (!name.has_value() || !protocol.has_value() || !address.has_value() ||
                !port.has_value()) {
                return std::nullopt;
            }
            const auto valid = validate_upstream(*name, *protocol, *address, *port);
            writer.u8(valid.has_value() ? kUpstreamOk
                                        : static_cast<uint8_t>(valid.error()));
            break;
        }
        case kOpNormalizeAddress: {
            const auto protocol = read_protocol(reader);
            const auto address = reader.string();
            if (!protocol.has_value() || !address.has_value()) {
                return std::nullopt;
            }
            writer.string(normalize_address(*protocol, *address));
            break;
        }
        case kOpServerHostPort: {
            const auto address = reader.string();
            const auto port = reader.i32();
            if (!address.has_value() || !port.has_value()) {
                return std::nullopt;
            }
            writer.string(server_host_port(*address, *port));
            break;
        }
        default:
            return std::nullopt;
    }
    return writer.finish();
}

template <typename Handler>
uint8_t* run_entry(const uint8_t* input, size_t len, size_t* out_len, Handler&& handler) noexcept {
    try {
        return ffi::respond(handler(input_view(input, len)), out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

}  // namespace
}  // namespace diting::dns_config

extern "C" {

DITING_EXPORT uint32_t diting_dns_config_core_abi_version() {
    return diting::dns_config::kAbiVersion;
}

DITING_EXPORT uint8_t* diting_dns_config_core_alloc(size_t size) {
    return diting::ffi::alloc_bytes(size);
}

DITING_EXPORT void diting_dns_config_core_free(uint8_t* pointer, size_t len) {
    diting::ffi::free_bytes(pointer, len);
}

DITING_EXPORT uint8_t* diting_dns_config_core_tunnel(const uint8_t* input, size_t len,
                                                     size_t* out_len) noexcept {
    return diting::dns_config::run_entry(input, len, out_len,
                                         diting::dns_config::handle_tunnel);
}

DITING_EXPORT uint8_t* diting_dns_config_core_server(const uint8_t* input, size_t len,
                                                     size_t* out_len) noexcept {
    return diting::dns_config::run_entry(input, len, out_len,
                                         diting::dns_config::handle_server);
}

DITING_EXPORT uint8_t* diting_dns_config_core_providers(const uint8_t* input, size_t len,
                                                        size_t* out_len) noexcept {
    return diting::dns_config::run_entry(input, len, out_len,
                                         diting::dns_config::handle_providers);
}

DITING_EXPORT uint8_t* diting_dns_config_core_upstreams(const uint8_t* input, size_t len,
                                                        size_t* out_len) noexcept {
    return diting::dns_config::run_entry(input, len, out_len,
                                         diting::dns_config::handle_upstreams);
}

}  // extern "C"
