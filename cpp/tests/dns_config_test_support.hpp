#pragma once

#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <tuple>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "kernels/dns_config/dns_config.hpp"
#include "kernels/dns_config/input.hpp"
#include "kernels/dns_config/wire.hpp"

extern "C" {
uint32_t diting_dns_config_core_abi_version();
uint8_t* diting_dns_config_core_alloc(size_t size);
void diting_dns_config_core_free(uint8_t* pointer, size_t len);
uint8_t* diting_dns_config_core_tunnel(const uint8_t* input, size_t len, size_t* out_len);
uint8_t* diting_dns_config_core_server(const uint8_t* input, size_t len, size_t* out_len);
uint8_t* diting_dns_config_core_providers(const uint8_t* input, size_t len, size_t* out_len);
uint8_t* diting_dns_config_core_upstreams(const uint8_t* input, size_t len, size_t* out_len);
}

using namespace diting::dns_config;
using diting::json::Value;

namespace {

constexpr uint32_t kMagic = 0x31434444u;

Provider make_provider(std::string id, std::string name, Protocol protocol, std::string url,
                       std::string host, int32_t port) {
    return Provider{std::move(id), std::move(name), protocol, std::move(url), std::move(host),
                    port};
}

ServerUpstream make_upstream(std::string id, std::string name, Protocol protocol,
                             std::string address, int32_t port) {
    return ServerUpstream{std::move(id), std::move(name), protocol, std::move(address), port};
}

BootstrapEntry make_bootstrap(std::string id, std::string name, std::string ip) {
    return BootstrapEntry{std::move(id), std::move(name), std::move(ip)};
}

std::vector<Provider> preset_providers() {
    return {
        make_provider("preset_alidns_dns", "阿里云", Protocol::Plain, "", "223.5.5.5", 53),
        make_provider("preset_dnspod_dns", "腾讯云", Protocol::Plain, "", "119.29.29.29", 53),
        make_provider("preset_cloudflare_doh", "Cloudflare", Protocol::Doh,
                      "https://cloudflare-dns.com/dns-query", "", 53),
    };
}

std::vector<BootstrapEntry> preset_bootstrap() {
    return {
        make_bootstrap("preset_alidns", "阿里云", "223.5.5.5"),
        make_bootstrap("preset_dnspod", "腾讯云", "119.29.29.29"),
        make_bootstrap("preset_volcengine", "火山", "180.184.1.1"),
    };
}

TunnelSettings tunnel_settings_default() {
    TunnelSettings settings;
    settings.mode_raw = "single";
    settings.selected_provider_id = "preset_alidns_dns";
    settings.bootstrap_enabled = true;
    settings.bootstrap_preset_ids = {"preset_alidns", "preset_dnspod", "preset_volcengine"};
    settings.block_response_mode = "nxdomain";
    settings.cache = CacheInput{true, 130};
    settings.dynamic = DynamicInput{false, 5, 60, 300};
    settings.connection_rate_limit = ConnectionRateLimitInput{};
    return settings;
}

std::vector<ServerUpstream> preset_upstreams() {
    return {
        make_upstream("preset_alidns_dns", "阿里云", Protocol::Plain, "223.5.5.5", 53),
        make_upstream("preset_cloudflare_doh", "Cloudflare", Protocol::Doh,
                      "https://cloudflare-dns.com/dns-query", 443),
    };
}

ServerSettings server_settings_default() {
    ServerSettings settings;
    settings.resolution_mode_raw = "single";
    settings.selected_upstream_id = "preset_alidns_dns";
    settings.port = 1053;
    settings.cache_enabled = true;
    settings.block_response_mode = "nxdomain";
    settings.dynamic = DynamicInput{false, 5, 60, 300};
    return settings;
}

Value parse_document(const std::string& document) {
    const auto parsed = diting::json::parse(document);
    REQUIRE(parsed.has_value());
    return *parsed;
}

const Value& field(const Value& value, std::string_view key) {
    const Value* found = diting::json::member(value, key);
    REQUIRE(found != nullptr);
    return *found;
}

std::string string_field(const Value& value, std::string_view key) {
    const auto text = diting::json::as_str(diting::json::member(value, key));
    REQUIRE(text.has_value());
    return std::string(*text);
}

std::string record(const std::string& id, const std::string& name, const std::string& protocol,
                   const std::string& url, const std::string& host, int32_t port) {
    return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"protocol\":\"" + protocol +
           "\",\"url\":\"" + url + "\",\"host\":\"" + host + "\",\"port\":" +
           std::to_string(port) + "}";
}

using Entry = uint8_t* (*)(const uint8_t*, size_t, size_t*);

std::optional<std::vector<uint8_t>> call_entry(Entry entry, std::string_view payload) {
    size_t out_len = 0;
    uint8_t* pointer = entry(reinterpret_cast<const uint8_t*>(payload.data()), payload.size(),
                             &out_len);
    if (pointer == nullptr) {
        return std::nullopt;
    }
    std::vector<uint8_t> bytes(pointer, pointer + out_len);
    diting_dns_config_core_free(pointer, out_len);
    return bytes;
}

class Body : public wire::Reader {
public:
    explicit Body(std::optional<std::vector<uint8_t>> bytes)
        : wire::Reader(view(bytes)),
          bytes_(bytes.has_value() ? std::move(*bytes) : std::vector<uint8_t>{}) {
        const auto magic = u32();
        const auto abi = u32();
        REQUIRE(magic.has_value());
        REQUIRE(abi.has_value());
        CHECK(*magic == kMagic);
        CHECK(*abi == kAbiVersion);
    }
    Body(const Body&) = delete;
    Body& operator=(const Body&) = delete;
    Body(Body&&) = default;
    Body& operator=(Body&&) = default;

private:
    static std::string_view view(const std::optional<std::vector<uint8_t>>& bytes) {
        if (!bytes.has_value()) {
            return {};
        }
        return std::string_view(reinterpret_cast<const char*>(bytes->data()), bytes->size());
    }

    std::vector<uint8_t> bytes_;
};

Body body_of(std::optional<std::vector<uint8_t>> bytes) {
    return Body(std::move(bytes));
}

std::string tunnel_ffi_payload() {
    wire::Writer writer;
    writer.u8(0b1'0011);
    writer.u8(0b1);
    writer.string("single");
    writer.string("preset_alidns_dns");
    writer.strings({});
    writer.strings({});
    writer.strings({});
    writer.opt_string(std::nullopt);
    writer.strings({"preset_alidns"});
    writer.opt_string(std::nullopt);
    writer.string("nxdomain");
    writer.i32(130);
    writer.i32(80);
    writer.i32(160);
    writer.i32(5);
    writer.i32(60);
    writer.i32(300);
    writer.u32(1);
    writer.string("preset_alidns_dns");
    writer.string("阿里云");
    writer.string("DNS");
    writer.string("");
    writer.string("223.5.5.5");
    writer.i32(53);
    writer.u32(1);
    writer.string("preset_alidns");
    writer.string("阿里云");
    writer.string("223.5.5.5");
    return writer.finish();
}

}  // namespace

