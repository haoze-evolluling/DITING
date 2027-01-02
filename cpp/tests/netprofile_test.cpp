#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/netprofile/netprofile.hpp"

using diting::json::Value;
using namespace diting::netprofile;

extern "C" uint32_t diting_netprofile_core_abi_version();
extern "C" uint8_t* diting_netprofile_core_alloc(size_t);
extern "C" void diting_netprofile_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_netprofile_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

NetworkContext ctx(const std::string& kind) {
    NetworkContext context;
    context.kind = kind;
    return context;
}

Profile wifi_profile(const std::string& id, int64_t priority) {
    Profile profile;
    profile.id = id;
    profile.name = id;
    profile.priority = priority;
    profile.enabled = true;
    profile.network_match.types = {"wifi"};
    profile.upstream_set = id + "-up";
    profile.rule_group_states = {"ads"};
    profile.feature_toggles = parse_or_fail(R"({"blocking":true})");
    return profile;
}

Profile cell_profile(const std::string& id, int64_t priority) {
    Profile profile;
    profile.id = id;
    profile.name = id;
    profile.priority = priority;
    profile.enabled = true;
    profile.network_match.types = {"cellular"};
    profile.upstream_set = id + "-up";
    profile.feature_toggles = Value::object();
    return profile;
}

}  // namespace

TEST_CASE("netprofile type selects the profile") {
    const std::vector<Profile> profiles{wifi_profile("home", 10),
                                        cell_profile("mobile", 10)};
    const Resolution wifi = resolve(ctx("wifi"), profiles, "");
    CHECK(wifi.matched);
    CHECK(wifi.profile_id == "home");
    const Resolution cell = resolve(ctx("cellular"), profiles, "");
    CHECK(cell.profile_id == "mobile");
}

TEST_CASE("netprofile higher priority wins") {
    Profile low = wifi_profile("low", 10);
    low.network_match.ssid = std::string("Office");
    Profile high = wifi_profile("high", 100);
    high.network_match.ssid = std::string("Office");
    const std::vector<Profile> profiles{low, high};
    NetworkContext context = ctx("wifi");
    context.ssid = "Office";
    CHECK(resolve(context, profiles, "").profile_id == "high");
}

TEST_CASE("netprofile tie keeps the first in input order") {
    const std::vector<Profile> profiles{wifi_profile("aa", 50), wifi_profile("bb", 50)};
    CHECK(resolve(ctx("wifi"), profiles, "").profile_id == "aa");
}

TEST_CASE("netprofile metered and roaming are respected") {
    Profile profile = wifi_profile("guarded", 10);
    profile.network_match.metered = false;
    profile.network_match.roaming = false;
    const std::vector<Profile> profiles{profile};
    NetworkContext metered = ctx("wifi");
    metered.metered = true;
    CHECK(!resolve(metered, profiles, "").matched);
    const NetworkContext free = ctx("wifi");
    CHECK(resolve(free, profiles, "").matched);
}

TEST_CASE("netprofile ssid wildcard prefix") {
    Profile profile = wifi_profile("office", 10);
    profile.network_match.ssid = std::string("Office*");
    const std::vector<Profile> profiles{profile};
    NetworkContext context = ctx("wifi");
    context.ssid = "Office-Guest";
    CHECK(resolve(context, profiles, "").profile_id == "office");
    context.ssid = "Home";
    CHECK(!resolve(context, profiles, "").matched);
}

TEST_CASE("netprofile wildcard variants and ascii case") {
    NetworkContext context = ctx("WIFI");
    context.ssid = "Office-Guest";
    Profile profile = wifi_profile("p", 10);
    profile.network_match.ssid = std::string(" office ");
    CHECK(!resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::string("*Guest");
    CHECK(resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::string("*office*");
    CHECK(!resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::string("*ffi*");
    CHECK(resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::string("**");
    CHECK(resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::string("   ");
    CHECK(resolve(context, {profile}, "").matched);
    profile.network_match.ssid = std::nullopt;
    CHECK(resolve(context, {profile}, "").matched);
}

TEST_CASE("netprofile unmatched falls back by id") {
    const std::vector<Profile> profiles{wifi_profile("home", 10)};
    const Resolution resolved = resolve(ctx("cellular"), profiles, "home");
    CHECK(!resolved.matched);
    CHECK(resolved.profile_id == "home");
    CHECK(resolved.reason.find("回退") != std::string::npos);
    CHECK(resolved.reason == "无匹配，使用回退档案 home");
}

TEST_CASE("netprofile unmatched without fallback is empty") {
    const std::vector<Profile> profiles{wifi_profile("home", 10)};
    const Resolution resolved = resolve(ctx("cellular"), profiles, "");
    CHECK(!resolved.matched);
    CHECK(resolved.profile_id.empty());
    CHECK(resolved.reason == "no profile matched");
}

TEST_CASE("netprofile disabled profile is never selected even as fallback") {
    Profile profile = wifi_profile("home", 10);
    profile.enabled = false;
    const std::vector<Profile> profiles{profile};
    CHECK(resolve(ctx("wifi"), profiles, "home").profile_id.empty());
}

TEST_CASE("netprofile json shape is stable") {
    const std::vector<Profile> profiles{wifi_profile("home", 10)};
    const Value value = resolve(ctx("wifi"), profiles, "").to_json();
    CHECK(value["matched"] == Value(true));
    CHECK(value["profileId"] == Value("home"));
    CHECK(value["upstreamSet"] == Value("home-up"));
    CHECK(value["featureToggles"]["blocking"] == Value(true));
    CHECK(value["reason"] == Value("匹配档案 home (priority=10)"));
    CHECK(value["ruleGroupStates"] == parse_or_fail(R"(["ads"])"));
}

TEST_CASE("netprofile rejects unknown operations") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"networkCtx":{"type":"wifi"}})")).has_value());
}

TEST_CASE("netprofile resolves a wifi profile through the operation dispatch") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"netprofile.resolve","networkCtx":{"type":"wifi","metered":false,"ssid":"Home"},"profiles":[{"id":"home","name":"家","priority":100,"networkMatch":{"types":["wifi"],"ssid":"Home"},"upstreamSet":"home-up","ruleGroupStates":["ads"],"featureToggles":{"blocking":true}}]})"));
    CHECK(answer["matched"] == Value(true));
    CHECK(answer["profileId"] == Value("home"));
    CHECK(answer["name"] == Value("家"));
    CHECK(answer["upstreamSet"] == Value("home-up"));
    CHECK(answer["reason"] == Value("匹配档案 家 (priority=100)"));
}

TEST_CASE("netprofile decodes defaults and ignores malformed profiles") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"netprofile.resolve","networkCtx":{"type":"wifi","metered":"yes"},"fallbackId":"fb","profiles":[{"id":"","priority":1},{"name":"no id"},{"id":"fb","name":"","enabled":"yes","priority":"high","networkMatch":{"types":["cellular"]},"featureToggles":[]},{"id":"second","enabled":false,"networkMatch":{"types":["wifi"]}}]})"));
    CHECK(answer["matched"] == Value(false));
    CHECK(answer["profileId"] == Value("fb"));
    CHECK(answer["name"] == Value("fb"));
    CHECK(answer["upstreamSet"] == Value(""));
    CHECK(answer["featureToggles"] == Value::object());
    CHECK(answer["reason"] == Value("无匹配，使用回退档案 fb"));
}

TEST_CASE("netprofile ignores empty optional ssid and matches bssid") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"netprofile.resolve","networkCtx":{"type":"wifi","ssid":"Office","bssid":"AA:BB"},"profiles":[{"id":"p","networkMatch":{"types":["WIFI"],"ssid":"","bssid":"aa:bb"},"priority":5,"enabled":true}]})"));
    CHECK(answer["matched"] == Value(true));
    CHECK(answer["profileId"] == Value("p"));
    const Value matched = *handle_operation(parse_or_fail(
        R"({"op":"netprofile.resolve","networkCtx":{"type":"wifi","ssid":"Office","bssid":"AA:BB"},"profiles":[{"id":"p","networkMatch":{"types":["WIFI"],"ssid":"","bssid":"AA:*"},"priority":5,"enabled":true}]})"));
    CHECK(matched["matched"] == Value(true));
    CHECK(matched["profileId"] == Value("p"));
    const Value mismatch = *handle_operation(parse_or_fail(
        R"({"op":"netprofile.resolve","networkCtx":{"type":"wifi","ssid":"Office","bssid":"AA:BB"},"profiles":[{"id":"p","networkMatch":{"types":["WIFI"],"ssid":"","bssid":"aa:cc"},"priority":5,"enabled":true}]})"));
    CHECK(mismatch["matched"] == Value(false));
}

TEST_CASE("netprofile ffi round trip") {
    CHECK(diting_netprofile_core_abi_version() == 1);
    const std::string request =
        R"({"op":"netprofile.resolve","networkCtx":{"type":"cellular"},"profiles":[{"id":"mobile","networkMatch":{"types":["cellular"]},"upstreamSet":"m"}]})";
    size_t out_len = 0;
    uint8_t* pointer = diting_netprofile_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DNP1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["profileId"] == Value("mobile"));
    diting_netprofile_core_free(pointer, out_len);
    CHECK(diting_netprofile_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_netprofile_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
