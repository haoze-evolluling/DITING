#include "kernels/vpn/start.hpp"

namespace diting::vpn {

json::Value start_defaults() {
    return json::Value{
        {"outboundProxy",
         R"({"enabled":false,"protocol":"SOCKS5","host":"127.0.0.1","port":7890,"username":"","password":""})"},
        {"proxyAppPackage", ""},
        {"bypassLan", true},
        {"ipv6Mode", "ipv4"},
        {"routeAddress", json::Value::array()},
        {"routeExcludeAddress", json::Value::array()},
        {"excludedPackages", json::Value::array()},
        {"blockedPackages", json::Value::array()},
        {"inspectionPackages", json::Value::array()},
        {"inspectionEnabled", false},
    };
}

}  // namespace diting::vpn
