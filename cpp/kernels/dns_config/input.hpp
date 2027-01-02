#pragma once

#include <optional>
#include <vector>

#include "kernels/dns_config/dns_config.hpp"
#include "kernels/dns_config/wire.hpp"

namespace diting::dns_config::input {

std::optional<std::vector<Provider>> read_providers(wire::Reader& reader);
std::optional<std::vector<BootstrapEntry>> read_bootstrap(wire::Reader& reader);
std::optional<std::vector<ServerUpstream>> read_upstreams(wire::Reader& reader);
std::optional<std::vector<BootstrapRow>> read_bootstrap_rows(wire::Reader& reader);
std::optional<TunnelSettings> tunnel_settings(wire::Reader& reader);
std::optional<ServerSettings> server_settings(wire::Reader& reader);

}  // namespace diting::dns_config::input
