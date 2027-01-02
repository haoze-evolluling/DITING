#include "kernels/vpn/route.hpp"

#include <algorithm>
#include <string>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/vpn/cidr.hpp"

namespace diting::vpn {
namespace {

constexpr const char* kPrivateRouteAddress[] = {
    "0.0.0.0/8",
    "10.0.0.0/8",
    "127.0.0.0/8",
    "169.254.0.0/16",
    "172.16.0.0/12",
    "192.168.0.0/16",
    "224.0.0.0/4",
    "240.0.0.0/4",
    "255.255.255.255/32",
    "fc00::/7",
    "fe80::/10",
    "ff00::/8",
};

void append_excluded(std::vector<std::string>& packages, const std::string& value) {
    if (unicode::trim(value).empty()) {
        return;
    }
    if (std::find(packages.begin(), packages.end(), value) != packages.end()) {
        return;
    }
    packages.push_back(value);
}

}  // namespace

json::Value route_plan(bool tunnel_ipv6,
                       const std::vector<std::string>& route_address,
                       const std::vector<std::string>& route_exclude_address,
                       bool bypass_private,
                       bool clat,
                       bool dns_only,
                       const std::vector<std::string>& excluded,
                       const std::string& self_package,
                       const std::string& proxy_package) {
    const bool enable_ipv6 = clat || tunnel_ipv6;
    std::vector<Block> blocks;
    if (!dns_only) {
        std::vector<std::string> excludes = route_exclude_address;
        if (bypass_private) {
            for (const char* address : kPrivateRouteAddress) {
                excludes.emplace_back(address);
            }
        }
        blocks = subtract_cidrs(route_address, excludes, true);
        blocks.erase(std::remove_if(blocks.begin(), blocks.end(),
                                    [&](const Block& block) {
                                        if (block.bits == 32) {
                                            return clat;
                                        }
                                        if (block.bits == 128) {
                                            return !enable_ipv6;
                                        }
                                        return true;
                                    }),
                     blocks.end());
    }
    if (!clat) {
        if (const auto address = parse_ipv4(kDnsServerV4); address.has_value()) {
            force_host(blocks, 32, static_cast<u128>(*address));
        }
    }
    if (enable_ipv6) {
        if (const auto address = parse_ipv6(kDnsServerV6); address.has_value()) {
            force_host(blocks, 128, *address);
        }
    }
    std::sort(blocks.begin(), blocks.end(), [](const Block& left, const Block& right) {
        if (left.bits != right.bits) {
            return left.bits < right.bits;
        }
        return left.start < right.start;
    });

    json::Value addresses = json::Value::array();
    if (!clat) {
        addresses.push_back({{"address", kVpnAddressV4}, {"prefix", 30}});
    }
    if (enable_ipv6) {
        addresses.push_back({{"address", kVpnAddressV6}, {"prefix", 64}});
    }
    json::Value dns_servers = json::Value::array();
    if (!clat) {
        dns_servers.push_back(kDnsServerV4);
    }
    if (enable_ipv6) {
        dns_servers.push_back(kDnsServerV6);
    }
    json::Value routes = json::Value::array();
    for (const Block& block : blocks) {
        routes.push_back({{"address", format_address(block)}, {"prefix", block.prefix}});
    }
    std::vector<std::string> excluded_packages;
    for (const std::string& package : excluded) {
        append_excluded(excluded_packages, package);
    }
    append_excluded(excluded_packages, self_package);
    append_excluded(excluded_packages, proxy_package);
    json::Value excluded_json = json::Value::array();
    for (const std::string& package : excluded_packages) {
        excluded_json.push_back(package);
    }

    return json::Value{
        {"enableIpv6", enable_ipv6},
        {"mtu", kVpnMtu},
        {"blocking", true},
        {"addresses", std::move(addresses)},
        {"dnsServers", std::move(dns_servers)},
        {"routes", std::move(routes)},
        {"excludedPackages", std::move(excluded_json)},
    };
}

}  // namespace diting::vpn
