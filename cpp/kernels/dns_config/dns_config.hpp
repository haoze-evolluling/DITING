#pragma once

#include <cstdint>
#include <expected>
#include <optional>
#include <string>
#include <string_view>
#include <tuple>
#include <utility>
#include <vector>

namespace diting::dns_config {

inline constexpr uint32_t kAbiVersion = 4;

inline constexpr std::string_view kModeSingle = "single";
inline constexpr std::string_view kModePrimaryBackup = "primary_backup";
inline constexpr std::string_view kModeParallelRace = "parallel_race";
inline constexpr std::string_view kModeSmartPrediction = "smart_prediction";

enum class Protocol {
    Plain,
    Doh,
    Dot,
};

std::optional<Protocol> protocol_from_storage(std::string_view value);
std::string_view storage_value(Protocol protocol);
std::string_view go_value(Protocol protocol);
int32_t default_port(Protocol protocol);
std::string_view block_response(std::string_view storage);
std::string join_host_port(std::string_view host, int32_t port);
std::string server_host_port(std::string_view address, int32_t port);
std::string strip_brackets(std::string_view value);

enum class CachePreset {
    Conservative,
    Balanced,
    HighHitRate,
};

struct CacheValues {
    std::string_view mode;
    int32_t max_ttl_seconds = 0;
    int32_t fixed_ttl_seconds = 0;
    bool min_ttl_enabled = false;
    int32_t min_ttl_seconds = 0;
    bool stale_fallback_enabled = false;
    int32_t stale_fallback_seconds = 0;
};

std::optional<CachePreset> cache_preset_from_storage(std::string_view value);
CacheValues cache_preset_values(CachePreset preset);
std::pair<CacheValues, int32_t> server_cache_document(std::string_view preset_raw);

struct BootstrapRow {
    std::string id;
    std::string name;
    std::string ip;
    bool enabled = true;
};

std::vector<BootstrapRow> parse_custom_bootstrap(const std::optional<std::string>& raw);
std::string encode_custom_bootstrap(const std::vector<BootstrapRow>& rows);

struct Provider {
    std::string id;
    std::string name;
    Protocol protocol = Protocol::Plain;
    std::string url;
    std::string host;
    int32_t port = 0;

    std::string host_port() const;
    std::string address() const;
};

std::tuple<std::string, std::string, int32_t> split_address(Protocol protocol,
                                                             std::string_view address);
std::vector<Provider> parse_user_providers(const std::optional<std::string>& raw);
std::string encode_user_providers(const std::vector<Provider>& providers);
std::vector<Provider> upsert_user_provider(const std::vector<Provider>& providers,
                                           std::string_view id, std::string_view name,
                                           Protocol protocol, std::string_view address);

enum class UpstreamInvalid : uint8_t {
    NameRequired = 0,
    AddressRequired = 1,
    DohNeedsHttps = 2,
    DohInvalidUrl = 3,
    PortRange = 4,
    Ipv6Invalid = 5,
};

inline constexpr uint8_t kUpstreamOk = 6;

struct ServerUpstream {
    std::string id;
    std::string name;
    Protocol protocol = Protocol::Plain;
    std::string address;
    int32_t port = 0;

    std::string host_port() const;
};

std::vector<ServerUpstream> parse_custom_upstreams(const std::optional<std::string>& raw);
std::string encode_custom_upstreams(const std::vector<ServerUpstream>& upstreams);
std::string normalize_address(Protocol protocol, std::string_view address);
std::expected<void, UpstreamInvalid> validate_upstream(std::string_view name, Protocol protocol,
                                                       std::string_view address, int32_t port);

struct BootstrapEntry {
    std::string id;
    std::string name;
    std::string ip;
};

struct DynamicInput {
    bool enabled = false;
    int32_t request_threshold = 0;
    int32_t window_seconds = 0;
    int32_t nxdomain_seconds = 0;
};

struct PrivacyInput {
    std::vector<std::string> block_record_types;
    bool rebinding_protection = false;
};

struct Dns64Input {
    bool enabled = false;
};

struct RateLimitInput {
    bool enabled = false;
    int32_t rate = 0;
    int32_t burst = 0;
    int32_t ipv4_prefix = 0;
    int32_t ipv6_prefix = 0;
    std::vector<std::string> exempt;
};

struct ConnectionRateLimitInput {
    bool enabled = false;
    int32_t rate = 50;
    int32_t burst = 100;
};

struct CacheInput {
    bool enabled = false;
    int32_t ttl_scale_percent = 0;
};

struct TunnelSettings {
    std::string mode_raw;
    std::string selected_provider_id;
    std::vector<std::string> smart_prediction_provider_ids;
    std::vector<std::string> parallel_race_provider_ids;
    std::vector<std::string> primary_backup_provider_ids;
    std::optional<std::string> user_providers_json;
    bool bootstrap_enabled = false;
    std::vector<std::string> bootstrap_preset_ids;
    std::optional<std::string> bootstrap_custom_json;
    std::string block_response_mode;
    CacheInput cache;
    DynamicInput dynamic;
    PrivacyInput privacy;
    Dns64Input dns64;
    ConnectionRateLimitInput connection_rate_limit;
};

struct TunnelConfig {
    std::string mode;
    std::vector<Provider> providers;
    std::vector<BootstrapEntry> bootstrap;
    std::string document;
};

struct ServerSettings {
    std::string resolution_mode_raw;
    std::string selected_upstream_id;
    std::vector<std::string> smart_prediction_provider_ids;
    std::vector<std::string> parallel_race_provider_ids;
    std::vector<std::string> primary_backup_provider_ids;
    int32_t port = 0;
    bool ad_block_enabled = false;
    std::string cache_preset_raw;
    bool cache_enabled = false;
    std::string block_response_mode;
    DynamicInput dynamic;
    std::optional<std::string> custom_upstreams_json;
    PrivacyInput privacy;
    Dns64Input dns64;
    RateLimitInput rate_limit;
};

struct ServerConfig {
    int32_t port = 0;
    std::string mode;
    std::vector<ServerUpstream> providers;
    std::string document;
};

TunnelConfig build_tunnel(const TunnelSettings& settings,
                          const std::vector<Provider>& preset_providers,
                          const std::vector<BootstrapEntry>& preset_bootstrap);
std::optional<ServerConfig> build_server(const ServerSettings& settings,
                                         const std::vector<ServerUpstream>& preset_upstreams);

}  // namespace diting::dns_config
