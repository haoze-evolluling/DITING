#include "kernels/dns_config/input.hpp"

#include <algorithm>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/unicode.hpp"

namespace diting::dns_config::input {
namespace {

std::optional<Protocol> read_protocol(wire::Reader& reader) {
    const auto storage = reader.string();
    if (!storage.has_value()) {
        return std::nullopt;
    }
    return protocol_from_storage(*storage).value_or(Protocol::Plain);
}

PrivacyInput privacy_from_flags(uint8_t flags, uint8_t block_bit, uint8_t rebinding_bit) {
    PrivacyInput privacy;
    if ((flags & block_bit) != 0) {
        privacy.block_record_types = {"HTTPS", "SVCB"};
    }
    privacy.rebinding_protection = (flags & rebinding_bit) != 0;
    return privacy;
}

std::vector<std::string> split_exempt(std::string_view text) {
    std::vector<std::string> entries;
    size_t start = 0;
    while (true) {
        const size_t comma = text.find(',', start);
        const std::string_view item =
            comma == std::string_view::npos ? text.substr(start) : text.substr(start, comma - start);
        const std::string_view trimmed = unicode::trim(item);
        if (!trimmed.empty()) {
            entries.emplace_back(trimmed);
        }
        if (comma == std::string_view::npos) {
            break;
        }
        start = comma + 1;
    }
    return entries;
}

}  // namespace

std::optional<std::vector<Provider>> read_providers(wire::Reader& reader) {
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    std::vector<Provider> providers;
    providers.reserve(std::min<uint32_t>(*count, 512));
    for (uint32_t index = 0; index < *count; ++index) {
        auto id = reader.string();
        auto name = reader.string();
        const auto protocol = read_protocol(reader);
        auto url = reader.string();
        auto host = reader.string();
        const auto port = reader.i32();
        if (!id.has_value() || !name.has_value() || !protocol.has_value() || !url.has_value() ||
            !host.has_value() || !port.has_value()) {
            return std::nullopt;
        }
        providers.push_back(Provider{std::move(*id), std::move(*name), *protocol,
                                     std::move(*url), std::move(*host), *port});
    }
    return providers;
}

std::optional<std::vector<BootstrapEntry>> read_bootstrap(wire::Reader& reader) {
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    std::vector<BootstrapEntry> entries;
    entries.reserve(std::min<uint32_t>(*count, 256));
    for (uint32_t index = 0; index < *count; ++index) {
        auto id = reader.string();
        auto name = reader.string();
        auto ip = reader.string();
        if (!id.has_value() || !name.has_value() || !ip.has_value()) {
            return std::nullopt;
        }
        entries.push_back(BootstrapEntry{std::move(*id), std::move(*name), std::move(*ip)});
    }
    return entries;
}

std::optional<std::vector<ServerUpstream>> read_upstreams(wire::Reader& reader) {
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    std::vector<ServerUpstream> upstreams;
    upstreams.reserve(std::min<uint32_t>(*count, 512));
    for (uint32_t index = 0; index < *count; ++index) {
        auto id = reader.string();
        auto name = reader.string();
        const auto protocol = read_protocol(reader);
        auto address = reader.string();
        const auto port = reader.i32();
        if (!id.has_value() || !name.has_value() || !protocol.has_value() || !address.has_value() ||
            !port.has_value()) {
            return std::nullopt;
        }
        upstreams.push_back(ServerUpstream{std::move(*id), std::move(*name), *protocol,
                                           std::move(*address), *port});
    }
    return upstreams;
}

std::optional<std::vector<BootstrapRow>> read_bootstrap_rows(wire::Reader& reader) {
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    std::vector<BootstrapRow> rows;
    rows.reserve(std::min<uint32_t>(*count, 256));
    for (uint32_t index = 0; index < *count; ++index) {
        auto id = reader.string();
        auto name = reader.string();
        auto ip = reader.string();
        const auto enabled = reader.boolean();
        if (!id.has_value() || !name.has_value() || !ip.has_value() || !enabled.has_value()) {
            return std::nullopt;
        }
        rows.push_back(BootstrapRow{std::move(*id), std::move(*name), std::move(*ip), *enabled});
    }
    return rows;
}

std::optional<TunnelSettings> tunnel_settings(wire::Reader& reader) {
    const auto flags = reader.u8();
    const auto connection_flags = reader.u8();
    if (!flags.has_value() || !connection_flags.has_value()) {
        return std::nullopt;
    }
    TunnelSettings settings;
    auto mode_raw = reader.string();
    auto selected_provider_id = reader.string();
    auto smart_prediction_provider_ids = reader.strings();
    auto parallel_race_provider_ids = reader.strings();
    auto primary_backup_provider_ids = reader.strings();
    auto user_providers_json = reader.opt_string();
    auto bootstrap_preset_ids = reader.strings();
    auto bootstrap_custom_json = reader.opt_string();
    auto block_response_mode = reader.string();
    const auto ttl_scale_percent = reader.i32();
    const auto request_threshold = reader.i32();
    const auto window_seconds = reader.i32();
    const auto nxdomain_seconds = reader.i32();
    const auto connection_rate = reader.i32();
    const auto connection_burst = reader.i32();
    if (!mode_raw.has_value() || !selected_provider_id.has_value() ||
        !smart_prediction_provider_ids.has_value() || !parallel_race_provider_ids.has_value() ||
        !primary_backup_provider_ids.has_value() || !user_providers_json.has_value() ||
        !bootstrap_preset_ids.has_value() || !bootstrap_custom_json.has_value() ||
        !block_response_mode.has_value() || !ttl_scale_percent.has_value() ||
        !request_threshold.has_value() || !window_seconds.has_value() ||
        !nxdomain_seconds.has_value() || !connection_rate.has_value() ||
        !connection_burst.has_value()) {
        return std::nullopt;
    }
    settings.mode_raw = std::move(*mode_raw);
    settings.selected_provider_id = std::move(*selected_provider_id);
    settings.smart_prediction_provider_ids = std::move(*smart_prediction_provider_ids);
    settings.parallel_race_provider_ids = std::move(*parallel_race_provider_ids);
    settings.primary_backup_provider_ids = std::move(*primary_backup_provider_ids);
    settings.user_providers_json = std::move(*user_providers_json);
    settings.bootstrap_enabled = (*flags & 0b1) != 0;
    settings.bootstrap_preset_ids = std::move(*bootstrap_preset_ids);
    settings.bootstrap_custom_json = std::move(*bootstrap_custom_json);
    settings.block_response_mode = std::move(*block_response_mode);
    settings.cache = CacheInput{(*flags & 0b10) != 0, *ttl_scale_percent};
    settings.dynamic = DynamicInput{(*flags & 0b10000) != 0, *request_threshold, *window_seconds,
                                    *nxdomain_seconds};
    settings.privacy = privacy_from_flags(*flags, 0b100000, 0b1000000);
    settings.dns64 = Dns64Input{(*flags & 0b10000000) != 0};
    settings.connection_rate_limit = ConnectionRateLimitInput{
        (*connection_flags & 0b1) != 0, *connection_rate, *connection_burst};
    return settings;
}

std::optional<ServerSettings> server_settings(wire::Reader& reader) {
    const auto flags = reader.u8();
    if (!flags.has_value()) {
        return std::nullopt;
    }
    ServerSettings settings;
    auto resolution_mode_raw = reader.string();
    auto selected_upstream_id = reader.string();
    auto smart_prediction_provider_ids = reader.strings();
    auto parallel_race_provider_ids = reader.strings();
    auto primary_backup_provider_ids = reader.strings();
    const auto port = reader.i32();
    auto cache_preset_raw = reader.string();
    auto block_response_mode = reader.string();
    const auto request_threshold = reader.i32();
    const auto window_seconds = reader.i32();
    const auto nxdomain_seconds = reader.i32();
    auto custom_upstreams_json = reader.opt_string();
    const auto rate = reader.i32();
    const auto burst = reader.i32();
    const auto ipv4_prefix = reader.i32();
    const auto ipv6_prefix = reader.i32();
    auto exempt = reader.string();
    if (!resolution_mode_raw.has_value() || !selected_upstream_id.has_value() ||
        !smart_prediction_provider_ids.has_value() || !parallel_race_provider_ids.has_value() ||
        !primary_backup_provider_ids.has_value() || !port.has_value() ||
        !cache_preset_raw.has_value() || !block_response_mode.has_value() ||
        !request_threshold.has_value() || !window_seconds.has_value() ||
        !nxdomain_seconds.has_value() || !custom_upstreams_json.has_value() || !rate.has_value() ||
        !burst.has_value() || !ipv4_prefix.has_value() || !ipv6_prefix.has_value() ||
        !exempt.has_value()) {
        return std::nullopt;
    }
    settings.resolution_mode_raw = std::move(*resolution_mode_raw);
    settings.selected_upstream_id = std::move(*selected_upstream_id);
    settings.smart_prediction_provider_ids = std::move(*smart_prediction_provider_ids);
    settings.parallel_race_provider_ids = std::move(*parallel_race_provider_ids);
    settings.primary_backup_provider_ids = std::move(*primary_backup_provider_ids);
    settings.port = *port;
    settings.ad_block_enabled = (*flags & 0b1) != 0;
    settings.cache_preset_raw = std::move(*cache_preset_raw);
    settings.cache_enabled = (*flags & 0b10) != 0;
    settings.block_response_mode = std::move(*block_response_mode);
    settings.dynamic = DynamicInput{(*flags & 0b100) != 0, *request_threshold, *window_seconds,
                                    *nxdomain_seconds};
    settings.privacy = privacy_from_flags(*flags, 0b1000, 0b10000);
    settings.dns64 = Dns64Input{(*flags & 0b100000) != 0};
    settings.custom_upstreams_json = std::move(*custom_upstreams_json);
    settings.rate_limit = RateLimitInput{(*flags & 0b1000000) != 0, *rate, *burst, *ipv4_prefix,
                                         *ipv6_prefix, split_exempt(*exempt)};
    return settings;
}

}  // namespace diting::dns_config::input
