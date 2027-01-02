#include <doctest/doctest.h>

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/cleanup/cleanup.hpp"

using diting::json::Value;
using namespace diting::cleanup;

extern "C" uint32_t diting_cleanup_core_abi_version();
extern "C" uint8_t* diting_cleanup_core_alloc(size_t);
extern "C" void diting_cleanup_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_cleanup_core_call(const uint8_t*, size_t, size_t*);

namespace {

std::vector<std::string> strings(const Value& value, const char* key) {
    std::vector<std::string> out;
    for (const auto& item : value[key]) {
        out.push_back(item.get<std::string>());
    }
    return out;
}

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("cleanup plan gives every action both flags") {
    const Value value = plan();
    const Value& actions = value["actions"];
    REQUIRE(actions.is_object());
    CHECK(actions.size() == 21);
    for (const auto& [name, flags] : actions.items()) {
        CHECK(flags["exitsApp"].is_boolean());
        CHECK(flags["affectsEngine"].is_boolean());
    }
}

TEST_CASE("cleanup plan keeps log and cache table order") {
    const Value value = plan();
    CHECK(strings(value["logs"], "tables") ==
          std::vector<std::string>{"dns_log", "http_request_log", "dns_race_log",
                                   "bootstrap_log"});
    CHECK(strings(value["traffic"], "tables") ==
          std::vector<std::string>{"app_traffic_daily", "app_traffic_hourly"});
    CHECK(value["dnsCache"]["table"] == Value("dns_cache"));
}

TEST_CASE("cleanup plan domain clears drop cname and keep address rules") {
    const Value value = plan();
    const Value& pairs = value["domainRules"]["clearPairs"];
    REQUIRE(pairs.is_array());
    CHECK(pairs.size() == 3);
    CHECK(pairs[0]["table"] == Value("block_rule"));
    CHECK(pairs[1]["sourceTable"] == Value("allow_rule_source"));
    CHECK(pairs[2]["table"] == Value("ip_rule"));
    CHECK(value["domainRules"]["rewriteWhere"] == Value("targetType IN ('IPv4','IPv6')"));
    CHECK(value["addressRules"]["rewriteWhere"] == Value("targetType = 'CNAME'"));
    CHECK(value["subscriptions"]["rulePairs"].size() == 8);
}

TEST_CASE("cleanup plan all data order ends with guides and covers every action") {
    const Value value = plan();
    const std::vector<std::string> order = strings(value["allData"], "order");
    REQUIRE(!order.empty());
    CHECK(order.back() == "settingsGuides");
    CHECK(order.size() == 20);
    CHECK(strings(value["allData"], "tables").empty());
    CHECK(value["allData"]["prefs"].empty());
    const Value& actions = value["actions"];
    for (const auto& name : order) {
        CHECK(actions.contains(name));
    }
    CHECK(std::find(order.begin(), order.end(), "allData") == order.end());
}

TEST_CASE("cleanup plan new actions point at real storage") {
    const Value value = plan();
    CHECK(value["automationEvents"]["table"] == Value("automation_event"));
    CHECK(value["ruleVersions"]["table"] == Value("rule_version"));
    CHECK(value["subscriptions"]["versionTable"] == Value("rule_version"));
    CHECK(value["subscriptions"]["orphanVersions"]["table"] == Value("rule_version"));
    CHECK(value["subscriptions"]["orphanVersions"]["where"] ==
          Value("group_id NOT IN (SELECT 'sub_' || id FROM subscription)"));
    CHECK(value["mirrorTemplates"]["table"] == Value("mirror_template"));
    CHECK(value["mirrorTemplates"]["subscriptionMirrorColumn"] == Value("mirrorTemplate"));
    CHECK(value["recognitionMembers"]["keys"] ==
          parse_or_fail(R"(["config_json","saved_at_ms","etag"])"));
    CHECK(value["mirrorTemplates"]["globalPrefs"][0]["keys"] ==
          parse_or_fail(R"(["global_mirror_enabled","global_mirror_template"])"));
}

TEST_CASE("cleanup plan weight containers cover every dataset") {
    const Value value = plan();
    CHECK(strings(value["weights"], "containers") ==
          std::vector<std::string>{"dns_vpn_prefs", "diting_express_prefs",
                                   "diting_server_prefs"});
}

TEST_CASE("cleanup plan action flags match the switch") {
    const Value value = plan();
    CHECK(value["actions"]["settingsGuides"]["exitsApp"].get<bool>());
    CHECK(value["actions"]["allData"]["exitsApp"].get<bool>());
    CHECK(value["actions"]["subscriptions"]["affectsEngine"].get<bool>());
    CHECK(!value["actions"]["logs"]["affectsEngine"].get<bool>());
}

TEST_CASE("cleanup only accepts the plan operation") {
    CHECK(handle_operation(parse_or_fail(R"({"op":"plan"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({})")).has_value());
    CHECK(!handle_operation(Value::array()).has_value());
}

TEST_CASE("cleanup ffi round trip") {
    CHECK(diting_cleanup_core_abi_version() == 1);
    const std::string request = R"({"op":"plan"})";
    size_t out_len = 0;
    uint8_t* pointer = diting_cleanup_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DCL1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value == plan());
    diting_cleanup_core_free(pointer, out_len);
    CHECK(diting_cleanup_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_cleanup_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
