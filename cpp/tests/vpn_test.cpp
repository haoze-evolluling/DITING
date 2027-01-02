#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "common/handle_registry.hpp"
#include "common/json.hpp"
#include "kernels/vpn/cidr.hpp"
#include "kernels/vpn/route.hpp"
#include "kernels/vpn/start.hpp"
#include "kernels/vpn/watchdog.hpp"

using diting::json::Value;
using namespace diting::vpn;

namespace {

std::vector<std::string> owned(const std::vector<std::string>& items) {
    return items;
}

Value plan(bool tunnel_ipv6, const std::vector<std::string>& include,
           const std::vector<std::string>& exclude, bool bypass_private, bool clat) {
    return route_plan(tunnel_ipv6, include, exclude, bypass_private, clat, false, {},
                      "com.self", "");
}

std::vector<std::pair<std::string, uint64_t>> routes_of(const Value& value) {
    std::vector<std::pair<std::string, uint64_t>> out;
    for (const auto& route : value["routes"]) {
        out.emplace_back(route["address"].get<std::string>(),
                         route["prefix"].get<uint64_t>());
    }
    return out;
}

std::vector<std::pair<std::string, uint64_t>> addresses_of(const Value& value) {
    std::vector<std::pair<std::string, uint64_t>> out;
    for (const auto& address : value["addresses"]) {
        out.emplace_back(address["address"].get<std::string>(),
                         address["prefix"].get<uint64_t>());
    }
    return out;
}

bool has_route(const std::vector<std::pair<std::string, uint64_t>>& routes,
               const std::string& address, uint64_t prefix) {
    for (const auto& [item, bits] : routes) {
        if (item == address && bits == prefix) {
            return true;
        }
    }
    return false;
}

Value dns_only_plan(bool tunnel_ipv6, bool clat) {
    return route_plan(tunnel_ipv6, {"0.0.0.0/0"}, {"10.0.0.0/8"}, true, clat, true, {},
                      "com.self", "");
}

std::vector<std::string> cidrs(const std::vector<std::string>& items) {
    std::vector<std::string> out;
    for (const Block& block : subtract_cidrs(items, {}, true)) {
        out.push_back(format_address(block) + "/" + std::to_string(block.prefix));
    }
    return out;
}

std::string render_blocks(const std::vector<Block>& blocks) {
    std::string out;
    for (const Block& block : blocks) {
        if (!out.empty()) {
            out.push_back(',');
        }
        out += format_address(block) + "/" + std::to_string(block.prefix);
    }
    return out;
}

}  // namespace

TEST_CASE("cidr invalid entries are ignored") {
    CHECK(!parse_cidr("10.0.0.0").has_value());
    CHECK(!parse_cidr("10.0.0.0/33").has_value());
    CHECK(!parse_cidr("10.0.0.0/08").has_value());
    CHECK(!parse_cidr("nonsense").has_value());
    CHECK(!parse_cidr("2001:db8::/129").has_value());
    CHECK(!parse_cidr("2001:db8::%eth0/64").has_value());
    CHECK(cidrs({"nonsense", "10.0.0.0/8"}) ==
          std::vector<std::string>({"10.0.0.0/8", "::/0"}));
}

TEST_CASE("cidr subtraction emits the fewest blocks") {
    const auto blocks = subtract_cidrs({"10.0.0.0/8"}, {"10.128.0.0/9"}, false);
    CHECK(render_blocks(blocks) == "10.0.0.0/9");
}

TEST_CASE("cidr whole when empty covers both families") {
    CHECK(cidrs({}) == std::vector<std::string>({"0.0.0.0/0", "::/0"}));
}

TEST_CASE("cidr excluding a whole family empties it") {
    CHECK(subtract_cidrs({"10.0.0.0/8"}, {"10.0.0.0/8"}, false).empty());
}

TEST_CASE("cidr force host is idempotent when covered") {
    auto blocks = subtract_cidrs({}, {}, true);
    const size_t before = blocks.size();
    force_host(blocks, 32, 0x0A000001u);
    CHECK(blocks.size() == before);

    auto narrowed = subtract_cidrs({"10.0.0.0/8"}, {"10.0.0.0/9"}, false);
    force_host(narrowed, 32, 0x0A000001u);
    bool found = false;
    for (const Block& block : narrowed) {
        if (block.bits == 32 && block.prefix == 32 && block.start == 0x0A000001u) {
            found = true;
        }
    }
    CHECK(found);
}

TEST_CASE("cidr ipv6 whole space is one block") {
    const auto blocks = subtract_cidrs({"::/0"}, {}, false);
    REQUIRE(blocks.size() == 1);
    CHECK(blocks[0].bits == 128);
    CHECK(blocks[0].prefix == 0);
}

TEST_CASE("ipv6 parsing and formatting matches rust std") {
    const auto mapped = parse_ipv6("::ffff:192.0.2.1");
    REQUIRE(mapped.has_value());
    CHECK(format_ipv6(*mapped) == "::ffff:192.0.2.1");
    CHECK(format_ipv6(0) == "::");
    const auto mapped_zero = parse_ipv6("::ffff:0.0.0.0");
    REQUIRE(mapped_zero.has_value());
    CHECK(format_ipv6(*mapped_zero) == "::ffff:0.0.0.0");
    const auto embedded = parse_ipv6("2001:db8::192.0.2.1");
    REQUIRE(embedded.has_value());
    CHECK(format_ipv6(*embedded) == "2001:db8::c000:201");
    const auto compatible = parse_ipv6("::192.0.2.1");
    REQUIRE(compatible.has_value());
    CHECK(format_ipv6(*compatible) == "::c000:201");
    const auto full = parse_ipv6("1:2:3:4:5:6:7:8");
    REQUIRE(full.has_value());
    CHECK(format_ipv6(*full) == "1:2:3:4:5:6:7:8");
    const auto trailing = parse_ipv6("1:2:3:4:5:6:7::");
    REQUIRE(trailing.has_value());
    CHECK(format_ipv6(*trailing) == "1:2:3:4:5:6:7:0");
    const auto leading = parse_ipv6("::1:2:3:4:5:6:7");
    REQUIRE(leading.has_value());
    CHECK(format_ipv6(*leading) == "0:1:2:3:4:5:6:7");
    const auto single = parse_ipv6("1::2:3:4:5:6:7");
    REQUIRE(single.has_value());
    CHECK(format_ipv6(*single) == "1:0:2:3:4:5:6:7");
    CHECK(!parse_ipv6("1:2:3:4:5:6:7:8::").has_value());
    CHECK(!parse_ipv6("::1:2:3:4:5:6:7:8").has_value());
    CHECK(!parse_ipv6(":::").has_value());
    CHECK(!parse_ipv6("1:::2").has_value());
    CHECK(!parse_ipv6(":1::2").has_value());
    CHECK(!parse_ipv6("1::2:").has_value());
    CHECK(!parse_ipv6("fe80::1%eth0").has_value());
    CHECK(!parse_ipv6("1:2:3:4:5:6:7:192.0.2.1").has_value());
    CHECK(format_ipv4(0x0A000002u) == "10.0.0.2");
}

TEST_CASE("route default full tunnel is ipv4 only") {
    const Value value = plan(false, {}, {}, false, false);
    CHECK(value["enableIpv6"] == Value(false));
    CHECK(value["mtu"] == Value(1400));
    CHECK(value["blocking"] == Value(true));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.2", 30}}));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"10.0.0.1"})));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"0.0.0.0", 0}}));
}

TEST_CASE("route tunnel ipv6 adds the v6 default route") {
    const Value value = plan(true, {}, {}, false, false);
    CHECK(value["enableIpv6"] == Value(true));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>(
              {{"10.0.0.2", 30}, {"fd00:abcd::2", 64}}));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"10.0.0.1", "fd00:abcd::1"})));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"0.0.0.0", 0}, {"::", 0}}));
}

TEST_CASE("route bypass private excludes private ranges and keeps dns") {
    const Value value = plan(false, {}, {}, true, false);
    const auto routes = routes_of(value);
    CHECK(has_route(routes, "1.0.0.0", 8));
    CHECK(has_route(routes, "10.0.0.1", 32));
    for (const auto& [address, prefix] : routes) {
        CHECK(!(address.rfind("10.", 0) == 0 && prefix < 32));
        CHECK(address.rfind("192.168.", 0) != 0);
        CHECK(address.rfind("240.", 0) != 0);
    }
    CHECK(!has_route(routes, "0.0.0.0", 0));
}

TEST_CASE("route include and exclude produce minimal routes") {
    const Value value = plan(false, {"10.0.0.0/8"}, {"10.128.0.0/9"}, false, false);
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.0", 9}}));
}

TEST_CASE("route tunnel ipv6 off drops v6 includes") {
    const Value value = plan(false, {"2001:db8::/32"}, {}, false, false);
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"0.0.0.0", 0}}));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.2", 30}}));
}

TEST_CASE("route clat keeps only ipv6") {
    const Value value = plan(false, {}, {}, false, true);
    CHECK(value["enableIpv6"] == Value(true));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"fd00:abcd::2", 64}}));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"fd00:abcd::1"})));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"::", 0}}));
}

TEST_CASE("route clat with bypass private forces the dns host") {
    const Value value = plan(false, {}, {}, true, true);
    const auto routes = routes_of(value);
    CHECK(has_route(routes, "fd00:abcd::1", 128));
    for (const auto& [address, prefix] : routes) {
        (void)prefix;
        CHECK(address.find(':') != std::string::npos);
    }
    CHECK(!has_route(routes, "::", 0));
}

TEST_CASE("route invalid entries are ignored") {
    const Value value = plan(false, {"nonsense", "10.0.0.0/8"}, {}, false, false);
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.0", 8}}));
}

TEST_CASE("route excluded packages drop blanks and duplicates") {
    const Value value = route_plan(false, {}, {}, false, false, false,
                                   {"com.a", " ", "com.self", "com.a"}, "com.self",
                                   "com.proxy");
    CHECK(diting::json::equal(value["excludedPackages"],
                              Value::array({"com.a", "com.self", "com.proxy"})));
}

TEST_CASE("route clat wins over a disabled tunnel switch") {
    const Value value = plan(false, {}, {"::/0"}, false, true);
    CHECK(value["enableIpv6"] == Value(true));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"fd00:abcd::1", 128}}));
}

TEST_CASE("route dns only routes the dns host and nothing else") {
    const Value value = dns_only_plan(false, false);
    CHECK(value["enableIpv6"] == Value(false));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.2", 30}}));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"10.0.0.1"})));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"10.0.0.1", 32}}));
}

TEST_CASE("route dns only ipv6 adds the v6 dns host") {
    const Value value = dns_only_plan(true, false);
    CHECK(value["enableIpv6"] == Value(true));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"10.0.0.1", "fd00:abcd::1"})));
    const auto routes = routes_of(value);
    REQUIRE(routes.size() == 2);
    CHECK(has_route(routes, "10.0.0.1", 32));
    CHECK(has_route(routes, "fd00:abcd::1", 128));
}

TEST_CASE("route dns only clat uses only the v6 dns host") {
    const Value value = dns_only_plan(false, true);
    CHECK(value["enableIpv6"] == Value(true));
    CHECK(addresses_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"fd00:abcd::2", 64}}));
    CHECK(diting::json::equal(value["dnsServers"], Value::array({"fd00:abcd::1"})));
    CHECK(routes_of(value) ==
          std::vector<std::pair<std::string, uint64_t>>({{"fd00:abcd::1", 128}}));
}

TEST_CASE("watchdog confirming without foreign vpn ends as user disconnect") {
    Watchdog watchdog;
    CHECK(watchdog.start(1'000) == kGraceMs);
    Step step = watchdog.evaluate(3'000, false);
    CHECK(step.event == Event::None);
    CHECK(step.next_delay_ms == kConfirmPollMs);
    step = watchdog.evaluate(1'000 + kConfirmWindowMs, false);
    CHECK(step.event == Event::UserDisconnect);
    CHECK(step.next_delay_ms == 0);
    CHECK(watchdog.evaluate(30'000, false).event == Event::None);
}

TEST_CASE("watchdog occupied is followed by a debounced release") {
    Watchdog watchdog;
    watchdog.start(0);
    Step step = watchdog.evaluate(2'000, true);
    CHECK(step.event == Event::Occupied);
    step = watchdog.evaluate(3'000, false);
    CHECK(step.event == Event::None);
    CHECK(step.next_delay_ms == kReleaseDebounceMs);
    step = watchdog.evaluate(3'000 + kReleaseDebounceMs - 1, false);
    CHECK(step.event == Event::None);
    CHECK(step.next_delay_ms == 1);
    step = watchdog.evaluate(3'000 + kReleaseDebounceMs, false);
    CHECK(step.event == Event::Released);
    CHECK(step.next_delay_ms == kWatchPollMs);
    step = watchdog.evaluate(10'000, true);
    CHECK(step.event == Event::Occupied);
    CHECK(watchdog.evaluate(11'000, false).next_delay_ms == kReleaseDebounceMs);
}

TEST_CASE("watchdog a vpn appearing during confirmation enters occupied") {
    Watchdog watchdog;
    watchdog.start(0);
    const Step step = watchdog.evaluate(2'000, true);
    CHECK(step.event == Event::Occupied);
    CHECK(step.next_delay_ms == kWatchPollMs);
}

TEST_CASE("watchdog stop makes further polls inert") {
    Watchdog watchdog;
    watchdog.start(0);
    watchdog.stop();
    const Step step = watchdog.evaluate(2'000, true);
    CHECK(step.event == Event::None);
    CHECK(step.next_delay_ms == 0);
}

TEST_CASE("watchdog follow and reconnect decisions keep legacy order") {
    CHECK(should_follow(true, "normal", "normal", true));
    CHECK(!should_follow(false, "normal", "normal", true));
    CHECK(!should_follow(true, "express", "normal", true));
    CHECK(!should_follow(true, "normal", "normal", false));
    CHECK(reclaim_allowed(true, "express", "express"));
    CHECK(!reclaim_allowed(false, "express", "express"));
    CHECK(reconnect_decision(true, "normal", "normal", false, true) ==
          ReconnectAction::Reconnect);
    CHECK(reconnect_decision(true, "normal", "normal", true, true) ==
          ReconnectAction::NeedsConsent);
    CHECK(reconnect_decision(true, "normal", "normal", false, false) ==
          ReconnectAction::GiveUp);
    CHECK(reconnect_decision(true, "express", "normal", false, true) ==
          ReconnectAction::UserDisconnect);
    CHECK(reconnect_decision(false, "normal", "normal", false, true) ==
          ReconnectAction::UserDisconnect);
}

TEST_CASE("watchdog handles resolve until freed and forged handles do not") {
    diting::HandleRegistry<diting::LockedValue<Watchdog>> registry;
    const uint64_t handle = registry.emplace();
    CHECK(handle != 0);
    auto object = registry.get(handle);
    REQUIRE(object != nullptr);
    CHECK(object->with_lock([](Watchdog& watchdog) { return watchdog.start(1'000); }) ==
          kGraceMs);
    registry.free(handle);
    CHECK(registry.get(handle) == nullptr);
    registry.free(handle);
    for (int64_t forged : {int64_t{0}, int64_t{-1}, INT64_MIN, INT64_MAX}) {
        const auto parsed = diting::handle_from_signed<Watchdog>(forged);
        if (parsed.has_value()) {
            CHECK(registry.get(*parsed) == nullptr);
        }
    }
}

TEST_CASE("vpn start defaults match the restore chain") {
    const Value defaults = start_defaults();
    CHECK(defaults["outboundProxy"] ==
          Value(R"({"enabled":false,"protocol":"SOCKS5","host":"127.0.0.1","port":7890,"username":"","password":""})"));
    CHECK(defaults["bypassLan"] == Value(true));
    CHECK(defaults["ipv6Mode"] == Value("ipv4"));
    CHECK(diting::json::equal(defaults["routeAddress"], Value::array()));
    CHECK(diting::json::equal(defaults["routeExcludeAddress"], Value::array()));
    CHECK(defaults["inspectionEnabled"] == Value(false));
    CHECK(diting::json::equal(defaults["excludedPackages"], Value::array()));
}
