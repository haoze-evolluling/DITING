#include <doctest/doctest.h>

#include <cstdint>
#include <cstdlib>
#include <chrono>
#include <filesystem>
#include <fstream>
#include <limits>
#include <optional>
#include <sstream>
#include <string>
#include <vector>

#include "common/json.hpp"
#include "kernels/backup/export_values.hpp"
#include "kernels/backup/exporter.hpp"
#include "kernels/backup/groups.hpp"
#include "kernels/backup/importer.hpp"
#include "kernels/backup/value.hpp"

extern "C" {
uint32_t diting_backup_core_abi_version();
uint8_t* diting_backup_core_alloc(size_t size);
void diting_backup_core_free(uint8_t* pointer, size_t size);
uint8_t* diting_backup_core_export(const uint8_t* text, size_t len, size_t* out_len);
uint8_t* diting_backup_core_import(const uint8_t* text, size_t len, size_t* out_len);
}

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

bool check_write(const Value& plan, const std::string& field, const Value& expected) {
    const Value* actual = write_of(plan, field);
    return actual != nullptr && diting::json::equal(*actual, expected);
}

bool write_is_absent(const Value& plan, const std::string& field) {
    return write_of(plan, field) == nullptr;
}

}  // namespace

TEST_CASE("backup value typed probes treat wrong types as absent") {
    const Value value = parse(R"({"text":"  x  ","flag":true,"count":3,"list":["a"," "]})");
    CHECK(value::trimmed(value, "text") == std::optional<std::string>("x"));
    CHECK(value::boolean(value, "flag") == std::optional<bool>(true));
    CHECK(value::integer(value, "count") == std::optional<int64_t>(3));
    CHECK(!value::integer(value, "text").has_value());
    CHECK(!value::text(value, "missing").has_value());
    CHECK(diting::json::equal(value::sorted_strings(*diting::json::member(value, "list")),
                              Value::array({"a"})));
}

TEST_CASE("backup value string sets fold lists and object keys") {
    CHECK(value::string_set_keys(parse(R"(["b"," a ","b"])")).size() == 2);
    CHECK(value::string_set_keys(parse(R"({"b":1,"a":2})")).size() == 2);
    CHECK(value::string_set_keys(Value("nope")).empty());
    CHECK(value::same_string_set(parse(R"(["a","b"])"), parse(R"({"b":1,"a":2})")));
}

TEST_CASE("backup value config signature ignores ids and key order") {
    const Value left = parse(R"({"id":"user_1","name":"A","port":853})");
    const Value right = parse(R"({"port":853,"name":"A","id":"other"})");
    CHECK(value::config_signature(left) == value::config_signature(right));
    CHECK(value::config_signature(left) !=
          value::config_signature(parse(R"({"id":"user_1","name":"B","port":853})")));
}

TEST_CASE("backup value slugs and opacity") {
    CHECK(value::slug_of(" \xe6\x88\x91\xe7\x9a\x84 DoH ") == "___doh");
    CHECK(value::slug_of("My DoH 1") == "my_doh_1");
    CHECK(value::slug_of("   ") == "provider");
    CHECK(diting::json::equal(value::round_opacity(0.800000011920929), Value(0.8)));
    CHECK(value::decimal(parse(R"({"v":"1.4"})"), "v") == std::optional<double>(1.0));
    CHECK(!value::decimal(parse(R"({"v":true})"), "v").has_value());
    CHECK(value::decimal(parse(R"({"v":-1})"), "v") == std::optional<double>(0.0));
    CHECK(value::parse_f64("1e3") == std::optional<double>(1000.0));
    CHECK(value::parse_f64("inf") == std::optional<double>(std::numeric_limits<double>::infinity()));
    CHECK(!value::parse_f64(" 1 ").has_value());
    CHECK(!value::parse_f64("0x10").has_value());
    CHECK(!value::parse_f64("1_000").has_value());
}

TEST_CASE("backup groups keys round trip in declaration order") {
    CHECK(sizeof(kOrder) / sizeof(kOrder[0]) == 15);
    for (const Group group : kOrder) {
        CHECK(group_from_key(group_key(group)) == std::optional<Group>(group));
    }
    CHECK(!group_from_key("nope").has_value());
    const auto ordered = ordered_keys({"system", "providers", "system", "bogus"});
    REQUIRE(ordered.size() == 2);
    CHECK(ordered[0] == Group::Providers);
    CHECK(ordered[1] == Group::System);
    CHECK(target_type_allowed(Group::RewriteDomain, "IPv4"));
    CHECK(target_type_allowed(Group::RewriteDomain, "IPv6"));
    CHECK(!target_type_allowed(Group::RewriteDomain, "CNAME"));
    CHECK(target_type_allowed(Group::RewriteCname, "CNAME"));
    CHECK(needs_database(Group::Subscriptions));
    CHECK(!needs_database(Group::Appearance));
}

TEST_CASE("backup envelope rules") {
    CHECK(check_envelope_with_message("  ").error.kind == EnvelopeKind::Empty);
    CHECK(check_envelope_with_message("hello").error.kind == EnvelopeKind::NotJson);
    CHECK(check_envelope_with_message("[]").error.kind == EnvelopeKind::RootNotObject);
    CHECK(check_envelope_with_message(R"({"foo":1})").error.kind == EnvelopeKind::NotBackup);
    CHECK(check_envelope_with_message(R"({"formatVersion":10})").error.kind ==
          EnvelopeKind::NotBackup);
    auto too_new = check_envelope_with_message(
        R"({"format":"diting-backup","version":99,"data":{}})");
    CHECK(too_new.error.kind == EnvelopeKind::TooNew);
    CHECK(too_new.error.detail == std::optional<int64_t>(99));
    CHECK(check_envelope_with_message(R"({"format":"diting-backup","data":{}})").error.kind ==
          EnvelopeKind::NoVersion);
    CHECK(check_envelope_with_message(R"({"format":"diting-backup","version":1})").error.kind ==
          EnvelopeKind::NoData);
    CHECK(check_envelope_with_message(
              R"({"format":"diting-backup","version":1,"data":{}})")
              .ok());
}

TEST_CASE("backup counts match the shape of a group") {
    CHECK(exporter::run(Value{{"nowMs", 7}, {"groups", Value::array()}, {"fields", Value::object()}})["counts"].is_object());
    const Value output = exporter::run(Value{
        {"nowMs", 7},
        {"groups", Value::array({"excluded", "blocked", "system"})},
        {"fields", Value{{"excluded", Value{{"packages", Value::array({"com.a"})}}},
                         {"blocked", Value{{"enabled", true}, {"packages", Value::array()}}},
                         {"system", Value::object()}}},
    });
    CHECK(output["counts"]["excluded"] == Value(1));
    CHECK(output["counts"]["blocked"] == Value(2));
    CHECK(output["counts"]["system"] == Value(30));
}

TEST_CASE("backup an empty selection still produces a valid document") {
    const Value output = exporter::run(Value{
        {"nowMs", 7}, {"groups", Value::array()}, {"fields", Value::object()}});
    const Value doc = parse(output["content"].get<std::string>());
    CHECK(doc["version"] == Value(kBackupVersion));
    CHECK(doc["exportedAt"] == Value(7));
    CHECK(diting::json::equal(doc["data"], Value::object()));
    CHECK(diting::json::equal(doc["selection"], Value::array()));
    CHECK(doc["format"] == Value("diting-backup"));
}

TEST_CASE("backup file export matches inline content") {
    const auto stamp = std::chrono::steady_clock::now().time_since_epoch().count();
    const auto path = std::filesystem::temp_directory_path() /
                      ("diting-backup-export-" + std::to_string(stamp) + ".json");
    const std::string path_text = path.string();
    const Value inline_output = exporter::run(Value{
        {"nowMs", 7}, {"groups", Value::array()}, {"fields", Value::object()}});
    const Value written = exporter::run(Value{{"nowMs", 7},
                                              {"groups", Value::array()},
                                              {"fields", Value::object()},
                                              {"outputPath", path_text}});
    CHECK(diting::json::member(written, "content") == nullptr);
    CHECK(diting::json::equal(written["included"], inline_output["included"]));
    CHECK(diting::json::equal(written["counts"], inline_output["counts"]));
    CHECK(diting::json::equal(written["skipped"], inline_output["skipped"]));
    std::ifstream file(path, std::ios::binary);
    REQUIRE(file.is_open());
    std::ostringstream buffer;
    buffer << file.rdbuf();
    file.close();
    std::error_code ec;
    std::filesystem::remove(path, ec);
    CHECK(buffer.str() == inline_output["content"].get<std::string>());
}

TEST_CASE("backup file export reports missing or unwritable paths") {
    const Value missing = exporter::run(Value{{"nowMs", 7},
                                              {"groups", Value::array()},
                                              {"fields", Value::object()},
                                              {"outputPath", nullptr}});
    CHECK(missing["error"] == Value("missingOutputPath"));
    const auto directory = std::filesystem::temp_directory_path() /
                           "diting-backup-missing-dir-for-test-cpp";
    const std::string path = (directory / "out.json").string();
    const Value failed = exporter::run(Value{{"nowMs", 7},
                                             {"groups", Value::array()},
                                             {"fields", Value::object()},
                                             {"outputPath", path}});
    CHECK(failed["error"] == Value("writeFailed"));
    CHECK(failed["detail"].is_string());
}

TEST_CASE("backup export values providers keep items and resolvable selection") {
    const Value source = parse(R"({
        "itemsJson": "[{\"id\":\"user_a\",\"name\":\"\u6211\u7684 DoH\",\"protocol\":\"DOH\"}]",
        "catalog": [
            {"id":"preset_ali","name":"\u963f\u91cc","protocol":"PLAIN"},
            {"id":"user_a","name":"\u6211\u7684 DoH","protocol":"DOH"}
        ],
        "selectedProviderId": "user_a",
        "resolutionMode": "smart",
        "presetDnsService": "ali",
        "raceTestDomain": "example.test",
        "raceProviderIds": ["preset_ali", "ghost"],
        "homeVisibleProtocols": ["DOH", "PLAIN", "DOH"]
    })");
    const auto built = export_values::build(Group::Providers, source);
    REQUIRE(built.has_value());
    CHECK((*built)["items"].size() == 1);
    const Value& selection = (*built)["selection"];
    CHECK(selection["selectedProvider"]["name"] == Value("\xe6\x88\x91\xe7\x9a\x84 DoH"));
    CHECK(selection["selectedProvider"]["isPreset"] == Value(false));
    CHECK(diting::json::equal(
        selection["raceProviderRefs"][1],
        Value{{"id", "ghost"}, {"name", "ghost"}, {"protocol", "DOH"}, {"isPreset", false}}));
    CHECK(selection["raceProviderRefs"][0]["protocol"] == Value("PLAIN"));
    CHECK(diting::json::equal(selection["homeProviderVisibility"]["visibleProtocols"],
                              Value::array({"DOH", "PLAIN"})));
}

TEST_CASE("backup export values report corrupt local json per group") {
    auto providers_bad = export_values::build(Group::Providers, Value{{"itemsJson", "["}});
    REQUIRE(!providers_bad.has_value());
    CHECK(std::string(providers_bad.error()) == "providersInvalidJson");
    auto bootstrap_bad = export_values::build(Group::Bootstrap, Value{{"customJson", "{"}});
    REQUIRE(!bootstrap_bad.has_value());
    CHECK(std::string(bootstrap_bad.error()) == "bootstrapInvalidJson");
    const auto providers_scalar =
        export_values::build(Group::Providers, Value{{"itemsJson", "42"}});
    REQUIRE(providers_scalar.has_value());
    CHECK(diting::json::equal((*providers_scalar)["items"], Value::array()));
    const auto bootstrap_blank =
        export_values::build(Group::Bootstrap, Value{{"customJson", "  "}});
    REQUIRE(bootstrap_blank.has_value());
    CHECK((*bootstrap_blank)["custom"].is_null());
}

TEST_CASE("backup export values bootstrap keeps parsed custom document") {
    const auto value = export_values::build(
        Group::Bootstrap,
        parse(R"({"enabled":true,"presetIds":["ali"],
                  "customJson":"[{\"url\":\"https://d.test/dns-query\"}]"})"));
    REQUIRE(value.has_value());
    CHECK((*value)["enabled"] == Value(true));
    CHECK(diting::json::equal((*value)["presetIds"], Value::array({"ali"})));
    CHECK((*value)["custom"][0]["url"] == Value("https://d.test/dns-query"));
}

TEST_CASE("backup export values rules turn stored ints into bools") {
    const auto value = export_values::build(
        Group::DomainRules,
        parse(R"({"block":[{"pattern":"a.test","enabled":0,"important":1,
                            "appScope":"com.a","appInverted":1,"rawLine":"a.test",
                            "groupName":"\u6211\u7684"}],
                  "allow":[{"pattern":"b.test"}]})"));
    REQUIRE(value.has_value());
    REQUIRE(value->size() == 2);
    CHECK((*value)[0]["kind"] == Value("block"));
    CHECK((*value)[0]["enabled"] == Value(false));
    CHECK((*value)[0]["important"] == Value(true));
    CHECK((*value)[0]["appInverted"] == Value(true));
    CHECK((*value)[0]["appScope"] == Value("com.a"));
    CHECK((*value)[0]["group"] == Value("\xe6\x88\x91\xe7\x9a\x84"));
    CHECK((*value)[1]["kind"] == Value("allow"));
    CHECK((*value)[1]["enabled"] == Value(true));
    CHECK((*value)[1]["important"] == Value(false));
}

TEST_CASE("backup export values rewrite groups split one table") {
    const Value source = parse(R"({"rows":[
        {"pattern":"a.test","targetType":"IPv4","targetValue":"1.1.1.1","enabled":1},
        {"pattern":"b.test","targetType":"IPv6","targetValue":"::1"},
        {"pattern":"c.test","targetType":"CNAME","targetValue":"d.test"}
    ]})");
    const auto domain = export_values::build(Group::RewriteDomain, source);
    REQUIRE(domain.has_value());
    CHECK(domain->size() == 2);
    const auto cname = export_values::build(Group::RewriteCname, source);
    REQUIRE(cname.has_value());
    CHECK(cname->size() == 1);
    CHECK((*cname)[0]["targetValue"] == Value("d.test"));
}

TEST_CASE("backup export values address rules keep the url kind") {
    const auto value = export_values::build(
        Group::AddressRules,
        parse(R"({"rows":[{"pattern":"https://a.test","kind":"url","rawLine":"x"}]})"));
    REQUIRE(value.has_value());
    CHECK((*value)[0]["kind"] == Value("url"));
    CHECK((*value)[0]["enabled"] == Value(true));
}

TEST_CASE("backup export values subscriptions name groups and normalize enums") {
    const auto value = export_values::build(
        Group::Subscriptions,
        parse(R"({
            "groups":[{"id":7,"name":"\u8ba2\u9605A","autoUpdateEnabled":false}],
            "mirrorTemplates":[{"name":"m","template":"https://{name}"}],
            "items":[
                {"url":"https://s.test/a.txt","name":"A","kind":"HOSTS",
                 "sourceType":"local","enabled":0,"groupId":7,
                 "mirrorTemplate":"m","mirrorFallback":0},
                {"url":"https://s.test/b.txt","name":"B","kind":"nope",
                 "sourceType":"cloud","groupId":9}
            ]
        })"));
    REQUIRE(value.has_value());
    const Value& items = (*value)["items"];
    REQUIRE(items.size() == 2);
    CHECK(items[0]["kind"] == Value("hosts"));
    CHECK(items[0]["sourceType"] == Value("local"));
    CHECK(items[0]["enabled"] == Value(false));
    CHECK(items[0]["mirrorFallback"] == Value(false));
    CHECK(items[0]["groupName"] == Value("\xe8\xae\xa2\xe9\x98\x85" "A"));
    CHECK(items[0]["scope"] == Value("dns"));
    CHECK(items[1]["kind"] == Value("domain"));
    CHECK(items[1]["sourceType"] == Value("remote"));
    CHECK(items[1]["groupName"].is_null());
    CHECK(items[1]["mirrorFallback"] == Value(true));
    CHECK((*value)["mirrorTemplates"][0]["template"] == Value("https://{name}"));
}

TEST_CASE("backup export values outbound never carries credentials") {
    const auto value = export_values::build(
        Group::Outbound,
        parse(R"({"enabled":true,"protocol":"socks5","host":"h.test","port":1080,
                  "username":"u","password":"p"})"));
    REQUIRE(value.has_value());
    CHECK((*value)["credentialsExcluded"] == Value(true));
    CHECK(diting::json::member(*value, "username") == nullptr);
    CHECK(diting::json::member(*value, "password") == nullptr);
    CHECK((*value)["port"] == Value(1080));
}

TEST_CASE("backup export values app lists are sorted and deduplicated") {
    const auto excluded = export_values::build(
        Group::Excluded, parse(R"({"packages":["com.b","com.a","com.b"," "]})"));
    REQUIRE(excluded.has_value());
    CHECK(diting::json::equal(*excluded, Value::array({"com.a", "com.b"})));
    const auto blocked = export_values::build(
        Group::Blocked, parse(R"({"enabled":true,"packages":["com.b","com.a"]})"));
    REQUIRE(blocked.has_value());
    CHECK((*blocked)["enabled"] == Value(true));
    CHECK(diting::json::equal((*blocked)["packages"], Value::array({"com.a", "com.b"})));
}

TEST_CASE("backup export values allowlist keeps per app domains") {
    const auto value = export_values::build(
        Group::Allowlist,
        parse(R"({"enabled":false,"rules":{"com.a":["b.test","a.test"],"com.b":[]}})"));
    REQUIRE(value.has_value());
    CHECK(diting::json::equal((*value)["rules"]["com.a"], Value::array({"a.test", "b.test"})));
    CHECK(diting::json::equal((*value)["rules"]["com.b"], Value::array()));
}

TEST_CASE("backup export values http inspection never invents the switch") {
    const auto value = export_values::build(
        Group::HttpInspection,
        parse(R"({"enabled":false,"http3Enabled":true,"packages":["com.a"]})"));
    REQUIRE(value.has_value());
    CHECK((*value)["enabled"] == Value(false));
    CHECK((*value)["http3Enabled"] == Value(true));
    CHECK(diting::json::equal((*value)["packages"], Value::array({"com.a"})));
}

TEST_CASE("backup export values appearance rounds float opacity") {
    const auto value = export_values::build(
        Group::Appearance,
        parse(R"({"themeMode":"dark","componentOpacity":0.800000011920929,
                  "homePoemOpacity":0.555,"hapticEnabled":true,
                  "bottomBarIds":["home","settings"],"homeSentenceRunning":"\u8dd1\u7740"})"));
    REQUIRE(value.has_value());
    CHECK((*value)["componentOpacity"] == Value(0.8));
    CHECK((*value)["homePoemOpacity"] == Value(0.56));
    CHECK((*value)["homeDnsDetailOpacity"] == Value(0.8));
    CHECK(diting::json::equal((*value)["bottomBarIds"], Value::array({"home", "settings"})));
    CHECK((*value)["homeSentenceRunning"] == Value("\xe8\xb7\x91\xe7\x9d\x80"));
}

TEST_CASE("backup export values system keeps traffic defaults and dynamic block") {
    const auto value = export_values::build(
        Group::System,
        parse(R"({"bypassLan":true,"ipv6Mode":"ipv6",
                  "routeAddress":["::/0","10.0.0.0/8","10.0.0.0/8"],
                  "routeExcludeAddress":["fe80::/10"],
                  "autoCleanupPolicies":"{\"version\":1}",
                  "dynamicBlockResponse":{"enabled":true,"requestThreshold":30,
                    "windowSeconds":60,"nxDomainDurationSeconds":120}})"));
    REQUIRE(value.has_value());
    CHECK((*value)["bypassLan"] == Value(true));
    CHECK((*value)["ipv6Mode"] == Value("ipv6"));
    CHECK(diting::json::equal((*value)["routeAddress"], Value::array({"10.0.0.0/8", "::/0"})));
    CHECK(diting::json::equal((*value)["routeExcludeAddress"], Value::array({"fe80::/10"})));
    CHECK((*value)["autoCleanupPolicies"] == Value(R"({"version":1})"));
    CHECK((*value)["appTrafficStatsEnabled"] == Value(true));
    CHECK((*value)["trafficStatsRetentionDays"] == Value(30));
    CHECK((*value)["trafficStatsHideSystemApps"] == Value(false));
    CHECK((*value)["dynamicBlockResponse"]["enabled"] == Value(true));
    CHECK((*value)["dynamicBlockResponse"]["windowSeconds"] == Value(60));
    const auto disabled =
        export_values::build(Group::System, parse(R"({"appTrafficStatsEnabled":false})"));
    REQUIRE(disabled.has_value());
    CHECK((*disabled)["appTrafficStatsEnabled"] == Value(false));
}

TEST_CASE("backup ffi header and boundary round trip") {
    CHECK(diting_backup_core_abi_version() == 2);
    size_t length = 7;
    const char* rejected = "not json";
    uint8_t* pointer = diting_backup_core_export(
        reinterpret_cast<const uint8_t*>(rejected), std::char_traits<char>::length(rejected),
        &length);
    CHECK(pointer == nullptr);
    CHECK(length == 0);

    const std::string request =
        R"({"nowMs":1,"groups":["excluded"],"fields":{"excluded":{"packages":["com.a"]}}})";
    length = 0;
    pointer = diting_backup_core_export(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &length);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), length);
    diting_backup_core_free(pointer, length);
    CHECK(bytes.substr(0, 4) == "DBK1");
    CHECK(static_cast<unsigned char>(bytes[4]) == 2);
    CHECK(static_cast<unsigned char>(bytes[5]) == 0);
    const Value answer = parse(bytes.substr(8));
    CHECK(diting::json::equal(answer["included"], Value::array({"excluded"})));
    CHECK(answer["counts"]["excluded"] == Value(1));

    uint8_t* allocated = diting_backup_core_alloc(8);
    REQUIRE(allocated != nullptr);
    diting_backup_core_free(allocated, 8);
    CHECK(diting_backup_core_alloc(0) == nullptr);
}

TEST_CASE("backup ffi import rejects malformed payload") {
    size_t length = 3;
    const char* rejected = "nope";
    CHECK(diting_backup_core_import(reinterpret_cast<const uint8_t*>(rejected), 4, &length) ==
          nullptr);
    CHECK(length == 0);
}
