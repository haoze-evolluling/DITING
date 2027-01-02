#include <doctest/doctest.h>

#include <cstdint>
#include <string>
#include <vector>

#include "common/json.hpp"
#include "kernels/backup/exporter.hpp"
#include "kernels/backup/importer.hpp"

using diting::json::Value;
using namespace diting::backup;

namespace {

Value parse(const std::string& text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

std::string document(const std::vector<std::string>& groups, const Value& fields) {
    Value groups_value = Value::array();
    for (const std::string& group : groups) {
        groups_value.push_back(group);
    }
    const Value output = exporter::run(
        Value{{"nowMs", int64_t{1'700'000'000'000}}, {"groups", groups_value}, {"fields", fields}});
    const auto* content = diting::json::member(output, "content");
    REQUIRE(content != nullptr);
    return content->get<std::string>();
}

Value run_import(const std::string& content, const Value& current, bool has_database) {
    return importer::run(Value{{"content", content},
                               {"nowMs", 2000},
                               {"hasDatabase", has_database},
                               {"current", current}});
}

const Value* write_of(const Value& plan, const std::string& field) {
    const auto* writes = diting::json::member(plan, "writes");
    if (writes == nullptr || !writes->is_array()) {
        return nullptr;
    }
    for (const auto& write : *writes) {
        const auto* name = diting::json::member(write, "field");
        if (name != nullptr && name->is_string() && name->get<std::string>() == field) {
            return diting::json::member(write, "value");
        }
    }
    return nullptr;
}

const Value* outcome_of(const Value& plan, const std::string& group) {
    const auto* outcomes = diting::json::member(plan, "outcomes");
    REQUIRE(outcomes != nullptr);
    REQUIRE(outcomes->is_array());
    for (const auto& outcome : *outcomes) {
        const auto* name = diting::json::member(outcome, "group");
        if (name != nullptr && name->is_string() && name->get<std::string>() == group) {
            return &outcome;
        }
    }
    FAIL("missing outcome for group " << group);
    return nullptr;
}

bool write_is(const Value& plan, const std::string& field, const Value& expected) {
    const Value* actual = write_of(plan, field);
    return actual != nullptr && diting::json::equal(*actual, expected);
}

bool write_absent(const Value& plan, const std::string& field) {
    return write_of(plan, field) == nullptr;
}

}  // namespace

TEST_CASE("backup import fatal envelope reports no outcomes") {
    const Value plan = run_import("hello", Value::object(), false);
    CHECK(plan["fatal"]["kind"] == Value("notJson"));
    CHECK(diting::json::member(plan, "outcomes") == nullptr);
    CHECK(plan["fatal"]["message"].is_string());

    const Value too_new =
        run_import(R"({"format":"diting-backup","version":99,"data":{}})", Value::object(), false);
    CHECK(too_new["fatal"]["kind"] == Value("tooNew"));
    CHECK(too_new["fatal"]["detail"] == Value(99));
}

TEST_CASE("backup import only groups restricts the plan") {
    const std::string content = document(
        {"excluded", "domainRules"},
        parse(R"({"excluded":{"packages":["com.a"]},
                  "domainRules":{"block":[{"pattern":"a.test","rawLine":"a.test"}],"allow":[]}})"));
    const Value plan = importer::run(Value{{"content", content},
                                           {"nowMs", 2000},
                                           {"hasDatabase", true},
                                           {"current", Value::object()},
                                           {"onlyGroups", Value::array({"domainRules"})}});
    const auto& outcomes = plan["outcomes"];
    REQUIRE(outcomes.size() == 1);
    CHECK(outcomes[0]["group"] == Value("domainRules"));
    CHECK(outcomes[0]["added"] == Value(1));
}

TEST_CASE("backup import missing database fails rule groups only") {
    const std::string content = document(
        {"domainRules", "excluded"},
        parse(R"({"domainRules":{"block":[{"pattern":"a.test"}],"allow":[]},
                  "excluded":{"packages":["com.a"]}})"));
    const Value plan = run_import(content, Value::object(), false);
    CHECK(outcome_of(plan, "domainRules")->at("error") == Value("noDbRules"));
    CHECK(outcome_of(plan, "excluded")->at("added") == Value(1));
    CHECK(diting::json::equal(plan["ops"], Value::array()));
}

TEST_CASE("backup import exported at travels with the document") {
    const std::string content = document({"excluded"}, parse(R"({"excluded":{"packages":["com.a"]}})"));
    const Value plan = run_import(content, Value::object(), false);
    CHECK(plan["exportedAt"] == Value(int64_t{1'700'000'000'000}));
}

TEST_CASE("backup import rules are deduped by pattern important and scope") {
    const std::string content = document(
        {"domainRules"},
        parse(R"({"domainRules":{"block":[
            {"pattern":"a.test","important":1,"appScope":"com.a","rawLine":"a.test"},
            {"pattern":"a.test","important":0,"rawLine":"a.test"}],"allow":[]}})"));
    const Value current = parse(
        R"({"domainRules":{"block":[{"pattern":"a.test","important":0,"appScope":null}]}})");
    const Value plan = run_import(content, current, true);
    const Value* outcome = outcome_of(plan, "domainRules");
    CHECK((*outcome)["added"] == Value(1));
    CHECK((*outcome)["skipped"] == Value(1));
    const auto& ops = plan["ops"];
    REQUIRE(ops.size() == 1);
    CHECK(ops[0]["table"] == Value("block_rule"));
    CHECK(ops[0]["row"]["appScope"] == Value("com.a"));
    CHECK(ops[0]["row"]["important"] == Value(1));
    CHECK(ops[0]["row"]["isWildcard"] == Value(0));
    CHECK(ops[0]["row"]["addedAt"] == Value(2000));

    const Value current_two = parse(
        R"({"domainRules":{"block":[
            {"pattern":"a.test","important":0,"appScope":null},
            {"pattern":"a.test","important":1,"appScope":"com.a"}]}})");
    const Value again = run_import(content, current_two, true);
    CHECK(outcome_of(again, "domainRules")->at("added") == Value(0));
    CHECK(diting::json::equal(again["ops"], Value::array()));
}

TEST_CASE("backup import rewrite same pattern with new value is an update") {
    const std::string content = document(
        {"rewriteDomain"},
        parse(R"({"rewriteDomain":{"rows":[
            {"pattern":"r.test","targetType":"IPv4","targetValue":"1.1.1.1",
             "rawLine":"r.test 1.1.1.1"}]}})"));
    const Value current = parse(
        R"({"rewriteDomain":{"rows":[
            {"id":4,"pattern":"r.test","targetType":"IPv4","targetValue":"9.9.9.9"}]}})");
    const Value plan = run_import(content, current, true);
    CHECK(outcome_of(plan, "rewriteDomain")->at("updated") == Value(1));
    const auto& ops = plan["ops"];
    REQUIRE(ops.size() == 1);
    CHECK(ops[0]["op"] == Value("rewriteUpdate"));
    CHECK(ops[0]["id"] == Value(4));
    CHECK(ops[0]["targetValue"] == Value("1.1.1.1"));
    CHECK(ops[0]["rawLine"] == Value("r.test 1.1.1.1"));
}

TEST_CASE("backup import rewrite group only takes its own target types") {
    const std::string content = document(
        {"rewriteDomain"},
        parse(R"({"rewriteDomain":{"rows":[
            {"pattern":"c.test","targetType":"CNAME","targetValue":"d.test"}]}})"));
    const Value plan = run_import(content, Value::object(), true);
    CHECK(outcome_of(plan, "rewriteDomain")->at("skipped") == Value(0));
    CHECK(diting::json::equal(plan["ops"], Value::array()));
}

TEST_CASE("backup import subscriptions dedupe by url and kind") {
    const std::string content = document(
        {"subscriptions"},
        parse(R"({"subscriptions":{
            "groups":[{"id":7,"name":"\u8ba2\u9605A","autoUpdateEnabled":false}],
            "mirrorTemplates":[{"name":"m","template":"https://{name}"}],
            "items":[
                {"url":"https://s.test/a.txt","name":"A","kind":"domain","groupId":7},
                {"url":"https://s.test/a.txt","name":"A \u526f\u672c","kind":"domain","groupId":7}]}})"));
    const Value current =
        parse(R"({"subscriptions":{"groupNames":["\u8ba2\u9605A"],"urls":[]}})");
    const Value plan = run_import(content, current, true);
    const Value* outcome = outcome_of(plan, "subscriptions");
    CHECK((*outcome)["added"] == Value(1));
    CHECK((*outcome)["skipped"] == Value(2));
    CHECK(plan["subscriptionCount"] == Value(1));
    const auto& ops = plan["ops"];
    const Value* item = nullptr;
    const Value* mirror = nullptr;
    for (const auto& op : ops) {
        if (op["op"] == Value("subsItem")) {
            item = &op;
        }
        if (op["op"] == Value("subsMirror")) {
            mirror = &op;
        }
    }
    REQUIRE(item != nullptr);
    REQUIRE(mirror != nullptr);
    CHECK((*item)["groupName"] == Value("\xe8\xae\xa2\xe9\x98\x85" "A"));
    CHECK((*item)["ruleCount"] == Value(0));
    CHECK((*item)["lastUpdated"] == Value(0));
    CHECK((*item)["addedAt"] == Value(2000));
    CHECK((*mirror)["template"] == Value("https://{name}"));
}

TEST_CASE("backup import new group is created before its subscriptions") {
    const std::string content = document(
        {"subscriptions"},
        parse(R"({"subscriptions":{
            "groups":[{"name":"\u65b0\u7ec4","autoUpdateEnabled":true}],
            "items":[{"url":"https://s.test/a.txt","groupName":"\u65b0\u7ec4"}]}})"));
    const Value plan =
        run_import(content, parse(R"({"subscriptions":{"groupNames":[]}})"), true);
    const auto& ops = plan["ops"];
    REQUIRE(ops.size() >= 2);
    CHECK(ops[0]["op"] == Value("subsGroup"));
    CHECK(ops[0]["autoUpdateEnabled"] == Value(true));
    CHECK(ops[1]["op"] == Value("subsItem"));
    CHECK(outcome_of(plan, "subscriptions")->at("added") == Value(2));
}

TEST_CASE("backup import app lists are unioned and counted") {
    const std::string content = document(
        {"blocked", "excluded", "allowlist"},
        parse(R"({"blocked":{"enabled":true,"packages":["com.blocked.one"]},
                  "excluded":{"packages":["com.a"]},
                  "allowlist":{"enabled":true,"rules":{"com.app":["a.test","b.test"]}}})"));
    const Value current = parse(
        R"({"blocked":{"enabled":false,"packages":["com.local.only"]},
            "excluded":{"packages":["com.a","com.b"]}})");
    const Value plan = run_import(content, current, true);
    CHECK(write_is(plan, "blocked.packages",
                   Value::array({"com.blocked.one", "com.local.only"})));
    CHECK(write_is(plan, "blocked.enabled", Value(true)));
    CHECK(outcome_of(plan, "blocked")->at("added") == Value(1));
    CHECK(write_is(plan, "excluded.packages", Value::array({"com.a", "com.b"})));
    CHECK(outcome_of(plan, "excluded")->at("added") == Value(0));
    CHECK(outcome_of(plan, "excluded")->at("skipped") == Value(1));
    CHECK(write_is(plan, "allowlist.rules",
                   Value{{"com.app", Value::array({"a.test", "b.test"})}}));
    CHECK(outcome_of(plan, "allowlist")->at("added") == Value(2));
}

TEST_CASE("backup import http inspection imports list but never the switch") {
    const std::string content = document(
        {"httpInspection"},
        parse(R"({"httpInspection":{"enabled":true,"http3Enabled":true,
                  "packages":["com.inspect.one"]}})"));
    const Value plan = run_import(
        content,
        parse(R"({"httpInspection":{"enabled":false,"http3Enabled":false,"packages":[]}})"),
        false);
    CHECK(write_is(plan, "httpInspection.packages", Value::array({"com.inspect.one"})));
    CHECK(write_absent(plan, "httpInspection.enabled"));
    CHECK(write_is(plan, "httpInspection.http3", Value(true)));
}

TEST_CASE("backup import providers merge by name and keep local id") {
    const std::string content = document(
        {"providers"},
        parse(R"({"providers":{
            "itemsJson":"[{\"id\":\"user_a\",\"name\":\"\u6211\u7684 DoH\",\"protocol\":\"DOH\",\"url\":\"https://a.test/q\"},{\"name\":\"\u65b0\u589e\",\"protocol\":\"DOT\",\"host\":\"b.test\"}]",
            "catalog":[],"selectedProviderId":"","raceProviderIds":[]}})"));
    const Value current = parse(
        R"({"providers":{"itemsJson":"[{\"id\":\"user_local\",\"name\":\"\u6211\u7684 DoH\",\"protocol\":\"DOH\",\"url\":\"https://old.test/q\"}]"}})");
    const Value plan = run_import(content, current, false);
    const Value* outcome = outcome_of(plan, "providers");
    CHECK((*outcome)["added"] == Value(1));
    CHECK((*outcome)["updated"] == Value(1));
    const Value* items_write = write_of(plan, "providers.items");
    REQUIRE(items_write != nullptr);
    REQUIRE(items_write->is_string());
    const Value items = parse(items_write->get<std::string>());
    CHECK(items[0]["id"] == Value("user_local"));
    CHECK(items[0]["url"] == Value("https://a.test/q"));
    CHECK(items[1]["id"] == Value("user___"));
    CHECK(write_is(plan, "providers.race", Value::array()));
}

TEST_CASE("backup import reimporting same providers reports nothing new") {
    const std::string content = document(
        {"providers"},
        parse(R"({"providers":{
            "itemsJson":"[{\"id\":\"user_a\",\"name\":\"\u6211\u7684 DoH\",\"protocol\":\"DOH\"}]",
            "catalog":[],"selectedProviderId":""}})"));
    const Value first =
        run_import(content, parse(R"({"providers":{"itemsJson":"[]"}})"), false);
    const Value* stored = write_of(first, "providers.items");
    REQUIRE(stored != nullptr);
    const Value second =
        run_import(content, Value{{"providers", Value{{"itemsJson", *stored}}}}, false);
    const Value* outcome = outcome_of(second, "providers");
    CHECK((*outcome)["added"] == Value(0));
    CHECK((*outcome)["updated"] == Value(0));
    CHECK((*outcome)["skipped"] == Value(1));
    CHECK(write_absent(second, "providers.items"));
}

TEST_CASE("backup import selection resolves by name when id is gone") {
    const std::string content = document(
        {"providers"},
        parse(R"({"providers":{
            "itemsJson":"[]",
            "catalog":[{"id":"preset_ali","name":"\u963f\u91cc","protocol":"PLAIN"}],
            "selectedProviderId":"gone",
            "resolutionMode":"race",
            "raceTestDomain":"example.test",
            "raceProviderIds":["preset_ali"],
            "homeVisibleProtocols":[]}})"));
    const Value current = parse(
        R"({"providers":{"itemsJson":"[]",
            "presets":[{"id":"preset_ali","name":"\u963f\u91cc","protocol":"PLAIN"}],
            "homeVisibleProtocols":["PLAIN"]}})");
    const Value plan = run_import(content, current, false);
    CHECK(write_is(plan, "providers.race", Value::array({"preset_ali"})));
    CHECK(write_is(plan, "providers.resolutionMode", Value("race")));
    CHECK(write_is(plan, "providers.raceTestDomain", Value("example.test")));
    const Value* visibility = write_of(plan, "providers.homeVisibility");
    REQUIRE(visibility != nullptr);
    CHECK(diting::json::equal((*visibility)["visibleProtocols"], Value::array({"PLAIN"})));
}

TEST_CASE("backup import bootstrap round trips and skips uncomparable") {
    const std::string content = document(
        {"bootstrap"},
        parse(R"({"bootstrap":{"enabled":true,"presetIds":["ali","dnspod"],
                  "customJson":"[{\"url\":\"https://d.test/dns-query\"}]"}})"));
    const Value plan = run_import(
        content,
        parse(R"({"bootstrap":{"enabled":false,"presetIds":[],"customJson":null}})"), false);
    CHECK(write_is(plan, "bootstrap.enabled", Value(true)));
    CHECK(write_is(plan, "bootstrap.presetIds", Value::array({"ali", "dnspod"})));
    CHECK(write_is(plan, "bootstrap.customJson",
                   Value("[{\"url\":\"https://d.test/dns-query\"}]")));
    CHECK(outcome_of(plan, "bootstrap")->at("added") == Value(3));

    const Value current = parse(
        R"({"bootstrap":{"enabled":true,"presetIds":["ali","dnspod"],
            "customJson":"[{\"url\":\"https://d.test/dns-query\"}]"}})");
    const Value again = run_import(content, current, false);
    CHECK(diting::json::equal(again["writes"], Value::array()));
    CHECK(outcome_of(again, "bootstrap")->at("skipped") == Value(3));
}

TEST_CASE("backup import cache is written as one policy") {
    const std::string content = document(
        {"cache"}, parse(R"({"cache":{"enabled":true,"preset":"custom","ttlScalePercent":130}})"));
    const Value plan = run_import(
        content,
        parse(R"({"cache":{"enabled":false,"preset":"standard","ttlScalePercent":100}})"),
        false);
    const Value* config = write_of(plan, "cache.config");
    REQUIRE(config != nullptr);
    CHECK((*config)["enabled"] == Value(true));
    CHECK((*config)["preset"] == Value("custom"));
    CHECK((*config)["ttlScalePercent"] == Value(130));
    CHECK(outcome_of(plan, "cache")->at("added") == Value(1));

    const Value again = run_import(
        content, parse(R"({"cache":{"enabled":true,"preset":"custom","ttlScalePercent":130}})"),
        false);
    CHECK(diting::json::equal(again["writes"], Value::array()));
    CHECK(outcome_of(again, "cache")->at("skipped") == Value(1));
}

TEST_CASE("backup import outbound never touches credentials or switch") {
    const std::string content = document(
        {"outbound"},
        parse(R"({"outbound":{"enabled":true,"protocol":"socks5","host":"h.test",
                  "port":1080,"proxyAppPackage":"com.target"}})"));
    const Value plan = run_import(
        content, parse(R"({"outbound":{"protocol":"http","host":null,"port":null}})"), false);
    CHECK(write_is(plan, "outbound.protocol", Value("socks5")));
    CHECK(write_is(plan, "outbound.host", Value("h.test")));
    CHECK(write_is(plan, "outbound.port", Value(1080)));
    CHECK(write_is(plan, "outbound.app", Value("com.target")));
    CHECK(write_absent(plan, "outbound.enabled"));
    CHECK(outcome_of(plan, "outbound")->at("added") == Value(4));
    CHECK(outcome_of(plan, "outbound")->at("skipped") == Value(0));
}

TEST_CASE("backup import appearance keeps local theme and rounds opacity") {
    const std::string content = document(
        {"appearance"},
        parse(R"({"appearance":{"themeMode":"dark","palette":"blue",
                  "componentOpacity":0.800000011920929,"hapticEnabled":true,
                  "bottomBarIds":["home","settings"]}})"));
    const Value current = parse(
        R"({"appearance":{"themeMode":"light","palette":"",
            "componentOpacity":0.800000011920929,"hapticEnabled":false,
            "bottomBarIds":["home","settings"]}})");
    const Value plan = run_import(content, current, false);
    CHECK(write_absent(plan, "appearance.themeMode"));
    CHECK(write_is(plan, "appearance.palette", Value("blue")));
    size_t home_writes = 0;
    for (const auto& write : plan["writes"]) {
        if (write["field"] == Value("appearance.homeOpacity")) {
            ++home_writes;
        }
    }
    CHECK(home_writes == 0);
    CHECK(write_absent(plan, "appearance.componentOpacity"));
    CHECK(write_is(plan, "appearance.hapticEnabled", Value(true)));
    const Value* outcome = outcome_of(plan, "appearance");
    CHECK((*outcome)["added"] == Value(2));
    CHECK((*outcome)["skipped"] == Value(8));
}

TEST_CASE("backup import appearance rejects an unusable bottom bar") {
    const std::string content =
        document({"appearance"}, parse(R"({"appearance":{"bottomBarIds":["home"]}})"));
    const Value plan = run_import(
        content, parse(R"({"appearance":{"bottomBarIds":["home","settings"]}})"), false);
    CHECK(write_absent(plan, "appearance.bottomBarIds"));
    CHECK(outcome_of(plan, "appearance")->at("skipped") == Value(8));
}

TEST_CASE("backup import system clamps dynamic block policy and keeps raw defaults") {
    const std::string content = document(
        {"system"},
        parse(R"({"system":{"bypassLan":true,"appTrafficStatsEnabled":false,
                  "trafficStatsRetentionDays":90,"autoCleanupPolicies":"{\"version\":1}",
                  "allowEditDefaultWhitelist":false,
                  "dynamicBlockResponse":{"enabled":true,"requestThreshold":1000,
                    "windowSeconds":1,"nxDomainDurationSeconds":99999}}})"));
    const Value plan = run_import(content, parse(R"({"system":{"bypassLan":false}})"), false);
    CHECK(write_is(plan, "system.bypassLan", Value(true)));
    CHECK(write_is(plan, "system.autoCleanupPolicies", Value(R"({"version":1})")));
    const Value* policy = write_of(plan, "system.dynamicBlockPolicy");
    REQUIRE(policy != nullptr);
    CHECK((*policy)["requestThreshold"] == Value(100));
    CHECK((*policy)["windowSeconds"] == Value(10));
    CHECK((*policy)["nxDomainDurationSeconds"] == Value(3600));
    CHECK(write_is(plan, "system.trafficStats",
                   Value{{"key", "app_traffic_stats_enabled"}, {"value", false}}));
}

TEST_CASE("backup import system imports ipv6 mode and route lists") {
    const std::string content =
        R"({"format":"diting-backup","version":2,"data":{"system":{
            "ipv6Mode":"auto",
            "routeAddress":["2001:db8::/32","10.0.0.0/8","10.0.0.0/8"],
            "routeExcludeAddress":["192.168.0.0/16"]}}})";
    const Value plan = run_import(
        content,
        parse(R"({"system":{"ipv6Mode":"ipv4","routeAddress":[],"routeExcludeAddress":[]}})"),
        false);
    CHECK(write_is(plan, "system.ipv6Mode", Value("auto")));
    CHECK(write_is(plan, "system.routeAddress", Value::array({"10.0.0.0/8", "2001:db8::/32"})));
    CHECK(write_is(plan, "system.routeExcludeAddress", Value::array({"192.168.0.0/16"})));
}

TEST_CASE("backup import legacy ipv6 values and booleans are ignored") {
    const std::string content =
        R"({"format":"diting-backup","version":2,"data":{"system":{
            "ipv6Mode":"prefer","tunnelIpv6":false,"dnsAaaa":true}}})";
    const Value plan = run_import(content, parse(R"({"system":{}})"), false);
    CHECK(write_absent(plan, "system.ipv6Mode"));
    CHECK(write_absent(plan, "system.tunnelIpv6"));
    CHECK(write_absent(plan, "system.dnsAaaa"));
}

TEST_CASE("backup import explicit ipv6 modes round trip") {
    for (const char* mode : {"ipv4", "auto", "ipv6"}) {
        const std::string content =
            std::string("{\"format\":\"diting-backup\",\"version\":2,\"data\":{\"system\":{\"ipv6Mode\":\"") +
            mode + "\"}}}";
        const Value plan = run_import(content, parse(R"({"system":{}})"), false);
        CHECK(write_is(plan, "system.ipv6Mode", Value(mode)));
    }
}

TEST_CASE("backup import system with nothing to say reports one skip") {
    const std::string content =
        R"({"format":"diting-backup","version":2,"data":{"system":{}}})";
    const Value plan = run_import(content, parse(R"({"system":{}})"), false);
    CHECK(diting::json::equal(plan["writes"], Value::array()));
    CHECK(outcome_of(plan, "system")->at("added") == Value(0));
    CHECK(outcome_of(plan, "system")->at("skipped") == Value(1));
}

TEST_CASE("backup import corrupt group snapshots are reported at export time") {
    const Value output = exporter::run(Value{
        {"nowMs", 1},
        {"groups", Value::array({"providers", "excluded"})},
        {"fields", Value{{"providers", Value{{"itemsJson", "{"}}},
                         {"excluded", Value{{"packages", Value::array({"com.a"})}}}}},
    });
    CHECK(diting::json::equal(output["skipped"],
                              Value::array({Value{{"group", "providers"},
                                                  {"reason", "providersInvalidJson"}}})));
    CHECK(diting::json::equal(output["included"], Value::array({"excluded"})));
    const Value plan = run_import(output["content"].get<std::string>(), Value::object(), false);
    CHECK(plan["outcomes"].size() == 1);
}
