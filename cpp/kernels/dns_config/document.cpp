#include "kernels/dns_config/dns_config.hpp"

#include <algorithm>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "kernels/dns_config/json_writer.hpp"

namespace diting::dns_config {
namespace {

constexpr std::string_view kDefaultSelectedProviderId = "preset_alidns_dns";
constexpr std::string_view kDefaultRaceIds[] = {"preset_alidns_dns", "preset_dnspod_dns"};
constexpr int32_t kMaxTtlSeconds = 86400;
constexpr int32_t kStaleFallbackSeconds = 300;
constexpr int32_t kNegativeTtlSeconds = 30;
constexpr int32_t kMinScalePercent = 10;
constexpr int32_t kMaxScalePercent = 500;

int32_t clamp(int32_t value, int32_t low, int32_t high) {
    return std::clamp(value, low, high);
}

const Provider* find_provider(const std::vector<Provider>& catalog, std::string_view id) {
    for (auto it = catalog.rbegin(); it != catalog.rend(); ++it) {
        if (it->id == id) {
            return &*it;
        }
    }
    return nullptr;
}

std::vector<Provider> pick(const std::vector<Provider>& catalog,
                           const std::vector<std::string>& ids) {
    std::vector<Provider> picked;
    for (const auto& id : ids) {
        if (const Provider* provider = find_provider(catalog, id); provider != nullptr) {
            picked.push_back(*provider);
        }
    }
    return picked;
}

std::string valid_mode(std::string_view raw) {
    if (raw == kModeSingle || raw == kModeSmartPrediction || raw == kModeParallelRace ||
        raw == kModePrimaryBackup) {
        return std::string(raw);
    }
    return std::string(kModeSingle);
}

std::vector<std::string> race_ids(const std::vector<std::string>& ids) {
    if (ids.empty()) {
        return {std::string(kDefaultRaceIds[0]), std::string(kDefaultRaceIds[1])};
    }
    return ids;
}

std::vector<BootstrapEntry> bootstrap_entries(
    bool enabled, const std::vector<BootstrapEntry>& preset_bootstrap,
    const std::vector<std::string>& selected_ids, const std::optional<std::string>& custom_json) {
    if (!enabled) {
        return {};
    }
    std::vector<BootstrapEntry> entries;
    for (const auto& entry : preset_bootstrap) {
        const bool selected =
            std::any_of(selected_ids.begin(), selected_ids.end(),
                        [&](const std::string& id) { return id == entry.id; });
        if (selected) {
            entries.push_back(entry);
        }
    }
    for (const auto& row : parse_custom_bootstrap(custom_json)) {
        if (!row.enabled) {
            continue;
        }
        entries.push_back(BootstrapEntry{row.id, row.name, row.ip});
    }
    return entries;
}

void write_provider_document(std::string& out, bool& first, const Provider& provider) {
    json_writer::comma(out, first);
    out.push_back('{');
    bool field_first = true;
    json_writer::field_string(out, field_first, "id", provider.id);
    json_writer::field_string(out, field_first, "protocol", go_value(provider.protocol));
    json_writer::field_string(out, field_first, "server",
                              provider.protocol == Protocol::Doh ? std::string_view()
                                                                 : std::string_view(provider.host_port()));
    json_writer::field_string(out, field_first, "url", provider.url);
    out.push_back('}');
}

void write_upstream_document(std::string& out, bool& first, const ServerUpstream& upstream) {
    json_writer::comma(out, first);
    out.push_back('{');
    bool field_first = true;
    json_writer::field_string(out, field_first, "id", upstream.id);
    json_writer::field_string(out, field_first, "protocol", go_value(upstream.protocol));
    const std::string host_port =
        upstream.protocol == Protocol::Doh ? std::string() : upstream.host_port();
    json_writer::field_string(out, field_first, "server", host_port);
    json_writer::field_string(out, field_first, "url",
                              upstream.protocol == Protocol::Doh ? std::string_view(upstream.address)
                                                                 : std::string_view());
    out.push_back('}');
}

void write_dynamic(std::string& out, const DynamicInput& input) {
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", input.enabled);
    json_writer::field_i32(out, first, "requestThreshold", clamp(input.request_threshold, 2, 100));
    json_writer::field_i32(out, first, "windowSeconds", clamp(input.window_seconds, 10, 300));
    json_writer::field_i32(out, first, "nxDomainDurationSeconds",
                           clamp(input.nxdomain_seconds, 60, 3600));
    out.push_back('}');
}

void write_tunnel_cache(std::string& out, const CacheInput& input) {
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", input.enabled);
    json_writer::field_i32(out, first, "ttlScalePercent",
                           clamp(input.ttl_scale_percent, kMinScalePercent, kMaxScalePercent));
    json_writer::field_i32(out, first, "maxTtlSeconds", kMaxTtlSeconds);
    json_writer::field_bool(out, first, "staleFallbackEnabled", true);
    json_writer::field_i32(out, first, "staleFallbackSeconds", kStaleFallbackSeconds);
    json_writer::field_bool(out, first, "negativeTtlEnabled", true);
    json_writer::field_i32(out, first, "negativeTtlSeconds", kNegativeTtlSeconds);
    out.push_back('}');
}

void write_server_cache(std::string& out, bool enabled, std::string_view preset_raw) {
    const auto [values, negative_ttl_seconds] = server_cache_document(preset_raw);
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", enabled);
    json_writer::field_string(out, first, "mode", values.mode);
    json_writer::field_i32(out, first, "maxTtlSeconds", values.max_ttl_seconds);
    json_writer::field_i32(out, first, "fixedTtlSeconds", values.fixed_ttl_seconds);
    json_writer::field_bool(out, first, "minTtlEnabled", values.min_ttl_enabled);
    json_writer::field_i32(out, first, "minTtlSeconds", values.min_ttl_seconds);
    json_writer::field_bool(out, first, "staleFallbackEnabled", values.stale_fallback_enabled);
    json_writer::field_i32(out, first, "staleFallbackSeconds", values.stale_fallback_seconds);
    json_writer::field_bool(out, first, "negativeTtlEnabled", true);
    json_writer::field_i32(out, first, "negativeTtlSeconds", negative_ttl_seconds);
    out.push_back('}');
}

void write_privacy(std::string& out, const PrivacyInput& input) {
    out.push_back('{');
    bool first = true;
    json_writer::comma(out, first);
    json_writer::key(out, "blockRecordTypes");
    json_writer::append_strings(out, input.block_record_types);
    json_writer::field_bool(out, first, "rebindingProtection", input.rebinding_protection);
    out.push_back('}');
}

void write_bootstrap(std::string& out, bool enabled,
                     const std::vector<BootstrapEntry>& entries) {
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", enabled);
    json_writer::comma(out, first);
    json_writer::key(out, "ips");
    out.push_back('[');
    bool entry_first = true;
    for (const auto& entry : entries) {
        json_writer::comma(out, entry_first);
        out.push_back('{');
        bool field_first = true;
        json_writer::field_string(out, field_first, "id", entry.id);
        json_writer::field_string(out, field_first, "name", entry.name);
        json_writer::field_string(out, field_first, "ip", entry.ip);
        out.push_back('}');
    }
    out.push_back(']');
    out.push_back('}');
}

void write_connection_rate_limit(std::string& out, const ConnectionRateLimitInput& input) {
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", input.enabled);
    json_writer::field_i32(out, first, "rate", clamp(input.rate, 5, 1000));
    json_writer::field_i32(out, first, "burst", clamp(input.burst, 10, 2000));
    out.push_back('}');
}

void write_rate_limit(std::string& out, const RateLimitInput& input) {
    out.push_back('{');
    bool first = true;
    json_writer::field_bool(out, first, "enabled", input.enabled);
    json_writer::field_i32(out, first, "rate", input.rate);
    json_writer::field_i32(out, first, "burst", input.burst);
    json_writer::field_i32(out, first, "ipv4Prefix", input.ipv4_prefix);
    json_writer::field_i32(out, first, "ipv6Prefix", input.ipv6_prefix);
    json_writer::comma(out, first);
    json_writer::key(out, "exempt");
    json_writer::append_strings(out, input.exempt);
    out.push_back('}');
}

}  // namespace

TunnelConfig build_tunnel(const TunnelSettings& settings,
                          const std::vector<Provider>& preset_providers,
                          const std::vector<BootstrapEntry>& preset_bootstrap) {
    const std::string mode = valid_mode(settings.mode_raw);
    std::vector<Provider> catalog = preset_providers;
    for (auto& provider : parse_user_providers(settings.user_providers_json)) {
        catalog.push_back(std::move(provider));
    }

    std::optional<Provider> selected;
    if (const Provider* provider = find_provider(catalog, settings.selected_provider_id);
        provider != nullptr) {
        selected = *provider;
    } else if (const Provider* fallback = find_provider(catalog, kDefaultSelectedProviderId);
               fallback != nullptr) {
        selected = *fallback;
    } else if (!preset_providers.empty()) {
        selected = preset_providers.front();
    }

    const auto authoritative = [&](std::vector<Provider> candidates) {
        if (candidates.size() >= 2) {
            return candidates;
        }
        std::vector<Provider> fallback;
        if (selected.has_value()) {
            fallback.push_back(*selected);
        }
        return fallback;
    };

    std::vector<Provider> picked;
    if (mode == kModeSmartPrediction) {
        picked = authoritative(pick(catalog, race_ids(settings.smart_prediction_provider_ids)));
    } else if (mode == kModeParallelRace) {
        picked = authoritative(pick(catalog, race_ids(settings.parallel_race_provider_ids)));
    } else if (mode == kModePrimaryBackup) {
        picked = authoritative(pick(catalog, race_ids(settings.primary_backup_provider_ids)));
    } else if (selected.has_value()) {
        picked.push_back(*selected);
    }

    const auto bootstrap =
        bootstrap_entries(settings.bootstrap_enabled, preset_bootstrap,
                          settings.bootstrap_preset_ids, settings.bootstrap_custom_json);

    std::string document;
    document.push_back('{');
    bool first = true;
    json_writer::field_string(document, first, "mode", mode);
    json_writer::field_string(document, first, "blockResponse",
                              block_response(settings.block_response_mode));
    json_writer::comma(document, first);
    json_writer::key(document, "dynamicResponse");
    write_dynamic(document, settings.dynamic);
    json_writer::comma(document, first);
    json_writer::key(document, "cache");
    write_tunnel_cache(document, settings.cache);
    json_writer::comma(document, first);
    json_writer::key(document, "providers");
    document.push_back('[');
    bool provider_first = true;
    for (const auto& provider : picked) {
        write_provider_document(document, provider_first, provider);
    }
    document.push_back(']');
    json_writer::comma(document, first);
    json_writer::key(document, "bootstrap");
    write_bootstrap(document, settings.bootstrap_enabled, bootstrap);
    json_writer::comma(document, first);
    json_writer::key(document, "privacy");
    write_privacy(document, settings.privacy);
    json_writer::comma(document, first);
    json_writer::key(document, "dns64");
    document.append("{\"enabled\":");
    document.append(settings.dns64.enabled ? "true" : "false");
    document.push_back('}');
    json_writer::comma(document, first);
    json_writer::key(document, "connectionRateLimit");
    write_connection_rate_limit(document, settings.connection_rate_limit);
    document.push_back('}');

    return TunnelConfig{mode, std::move(picked), bootstrap, std::move(document)};
}

std::optional<ServerConfig> build_server(const ServerSettings& settings,
                                         const std::vector<ServerUpstream>& preset_upstreams) {
    std::vector<ServerUpstream> catalog = preset_upstreams;
    for (auto& upstream : parse_custom_upstreams(settings.custom_upstreams_json)) {
        catalog.push_back(std::move(upstream));
    }
    const auto pick_upstream = [&](std::string_view id) -> std::optional<ServerUpstream> {
        for (auto it = catalog.rbegin(); it != catalog.rend(); ++it) {
            if (it->id == id) {
                return *it;
            }
        }
        return std::nullopt;
    };
    std::optional<ServerUpstream> selected = pick_upstream(settings.selected_upstream_id);
    if (!selected.has_value()) {
        selected = pick_upstream(kDefaultSelectedProviderId);
    }
    if (!selected.has_value() && !preset_upstreams.empty()) {
        selected = preset_upstreams.front();
    }
    if (!selected.has_value()) {
        return std::nullopt;
    }

    const std::string mode = valid_mode(settings.resolution_mode_raw);
    const auto pick_many = [&](const std::vector<std::string>& ids) {
        std::vector<ServerUpstream> rows;
        for (const auto& id : ids) {
            if (auto row = pick_upstream(id); row.has_value()) {
                rows.push_back(std::move(*row));
            }
        }
        return rows;
    };
    const auto authoritative = [&](std::vector<ServerUpstream> candidates) {
        if (candidates.size() >= 2) {
            return candidates;
        }
        return std::vector<ServerUpstream>{*selected};
    };

    std::vector<ServerUpstream> providers;
    if (mode == kModeSmartPrediction) {
        providers =
            authoritative(pick_many(race_ids(settings.smart_prediction_provider_ids)));
    } else if (mode == kModeParallelRace) {
        providers = authoritative(pick_many(race_ids(settings.parallel_race_provider_ids)));
    } else if (mode == kModePrimaryBackup) {
        providers = authoritative(pick_many(race_ids(settings.primary_backup_provider_ids)));
    } else {
        providers.push_back(*selected);
    }

    std::string document;
    document.push_back('{');
    bool first = true;
    json_writer::field_string(document, first, "mode", mode);
    json_writer::field_string(document, first, "blockResponse",
                              block_response(settings.block_response_mode));
    json_writer::comma(document, first);
    json_writer::key(document, "dynamicResponse");
    write_dynamic(document, settings.dynamic);
    json_writer::comma(document, first);
    json_writer::key(document, "cache");
    write_server_cache(document, settings.cache_enabled, settings.cache_preset_raw);
    json_writer::comma(document, first);
    json_writer::key(document, "providers");
    document.push_back('[');
    bool provider_first = true;
    for (const auto& upstream : providers) {
        write_upstream_document(document, provider_first, upstream);
    }
    document.push_back(']');
    json_writer::comma(document, first);
    json_writer::key(document, "bootstrap");
    write_bootstrap(document, false, {});
    json_writer::comma(document, first);
    json_writer::key(document, "privacy");
    write_privacy(document, settings.privacy);
    json_writer::comma(document, first);
    json_writer::key(document, "dns64");
    document.append("{\"enabled\":");
    document.append(settings.dns64.enabled ? "true" : "false");
    document.push_back('}');
    json_writer::comma(document, first);
    json_writer::key(document, "rateLimit");
    write_rate_limit(document, settings.rate_limit);
    document.push_back('}');

    return ServerConfig{settings.port, mode, std::move(providers), std::move(document)};
}

}  // namespace diting::dns_config
