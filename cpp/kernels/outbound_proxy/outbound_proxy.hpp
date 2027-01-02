#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"

namespace diting::outbound_proxy {

struct AppConfig {
    bool enabled = false;
    std::string protocol = "socks5";
    std::string host = "127.0.0.1";
    int64_t port = 7890;
    std::string username;
    std::string password;
    std::string proxy_app_package;
    std::string scope = "all";
    std::vector<std::string> target_packages;

    static std::optional<AppConfig> from_value(const json::Value& value);
    std::vector<std::string> effective_targets() const;
    std::optional<std::string_view> validation_error(
        std::optional<std::string_view> self_package,
        const std::optional<std::vector<std::string>>& installed_packages) const;
    std::string engine_json() const;
};

std::string_view protocol_or_default(std::string_view value);
std::string_view scope_or_default(std::string_view value);
std::string filter_targets(std::string_view text);
std::optional<std::string> packages_of(std::string_view proxy_json);
std::optional<std::string> apply_uids(std::string_view proxy_json, std::string_view uids_csv);
std::optional<std::string> normalize_host(std::string_view value);
std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::outbound_proxy
