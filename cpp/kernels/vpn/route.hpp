#pragma once

#include <string>
#include <vector>

#include "common/json.hpp"

namespace diting::vpn {

inline constexpr char kVpnAddressV4[] = "10.0.0.2";
inline constexpr char kDnsServerV4[] = "10.0.0.1";
inline constexpr char kVpnAddressV6[] = "fd00:abcd::2";
inline constexpr char kDnsServerV6[] = "fd00:abcd::1";
inline constexpr int kVpnMtu = 1400;

json::Value route_plan(bool tunnel_ipv6,
                       const std::vector<std::string>& route_address,
                       const std::vector<std::string>& route_exclude_address,
                       bool bypass_private,
                       bool clat,
                       bool dns_only,
                       const std::vector<std::string>& excluded,
                       const std::string& self_package,
                       const std::string& proxy_package);

}  // namespace diting::vpn
