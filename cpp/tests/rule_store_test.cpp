#include <doctest/doctest.h>

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <string>
#include <utility>
#include <vector>

#include "common/ffi_abi.hpp"
#include "common/ip_address.hpp"
#include "common/json.hpp"
#include "kernels/rule_store/identity.hpp"
#include "kernels/rule_store/import.hpp"
#include "kernels/rule_store/rows.hpp"

using namespace diting::rule_store;
namespace json = diting::json;

extern "C" {
uint32_t diting_rule_store_core_abi_version();
uint8_t* diting_rule_store_core_alloc(size_t size);
void diting_rule_store_core_free(uint8_t* pointer, size_t size);
uint8_t* diting_rule_store_core_rows(const uint8_t* text, size_t len, size_t* out_len);
uint8_t* diting_rule_store_core_plan(const uint8_t* text, size_t len, size_t* out_len);
}

namespace {

json::Value parse(const char* text) {
    auto parsed = json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

SubscriptionMap names() {
    return {{4, "订阅A"}};
}

std::string call_abi(uint8_t* (*entry)(const uint8_t*, size_t, size_t*), const std::string& request,
                     json::Value& answer) {
    size_t length = 0;
    uint8_t* pointer = entry(reinterpret_cast<const uint8_t*>(request.data()), request.size(),
                             &length);
    REQUIRE(pointer != nullptr);
    REQUIRE(length >= 8);
    const std::string raw(reinterpret_cast<const char*>(pointer), length);
    diting_rule_store_core_free(pointer, length);
    CHECK(raw.substr(0, 4) == "DRS1");
    CHECK(static_cast<uint8_t>(raw[4]) == 1);
    CHECK(static_cast<uint8_t>(raw[5]) == 0);
    CHECK(static_cast<uint8_t>(raw[6]) == 0);
    CHECK(static_cast<uint8_t>(raw[7]) == 0);
    auto parsed = json::parse(std::string_view(raw).substr(8));
    REQUIRE(parsed.has_value());
    answer = *parsed;
    return raw;
}

}  // namespace

TEST_CASE("rule store rows: a rule is active only when row and source agree") {
    const json::Value joined = parse(R"([
        {"id": 9, "pattern": "a.test", "enabled": 1, "important": 1,
         "groupName": "我的", "appScope": " com.a ",
         "sourceName": "sub_4", "sourceEnabled": 0},
        {"id": 9, "pattern": "a.test", "enabled": 1, "important": 1,
         "groupName": "我的", "appScope": " com.a ",
         "sourceName": "useradd", "sourceEnabled": 0}
    ])");
    const json::Value rules = rule_from_joined("block", joined, names());
    REQUIRE(rules.size() == 1);
    CHECK(rules[0]["enabled"] == false);
    CHECK(rules[0]["important"] == true);
    CHECK(rules[0]["group"] == "我的");
    CHECK(rules[0]["appScope"] == "com.a");
    CHECK(rules[0]["source"] == "subscription");
    CHECK(rules[0]["subscriptionName"] == "订阅A");
    CHECK(rules[0]["id"] == "9");
}

TEST_CASE("rule store rows: a rule without sources is judged by its own flag") {
    const json::Value joined = parse(R"([{"id": 3, "pattern": "*", "enabled": 0, "sourceName": null}])");
    const json::Value rules = rule_from_joined("block", joined, names());
    CHECK(rules[0]["enabled"] == false);
    CHECK(rules[0]["source"] == "user");
    CHECK(rules[0]["subscriptionName"].is_null());
}

TEST_CASE("rule store rows: preset provenance wins over a subscription") {
    const json::Value joined = parse(R"([
        {"id": 1, "pattern": "a.test", "enabled": 1, "sourceName": "sub_4", "sourceEnabled": 1},
        {"id": 1, "pattern": "a.test", "enabled": 1, "sourceName": "preset", "sourceEnabled": 1}
    ])");
    const json::Value rules = rule_from_joined("allow", joined, names());
    CHECK(rules[0]["source"] == "preset");
}

TEST_CASE("rule store rows: a deleted subscription leaves the rule subscription owned") {
    const json::Value joined = parse(
        R"([{"id": 7, "pattern": "a.test", "enabled": 1, "sourceName": "sub_99", "sourceEnabled": 1}])");
    const json::Value rules = rule_from_joined("block", joined, names());
    CHECK(rules[0]["source"] == "subscription");
    CHECK(rules[0]["subscriptionName"].is_null());
}

TEST_CASE("rule store rows: rewrite rules take their target and drop block-only flags") {
    const json::Value joined = parse(R"([
        {"id": 5, "pattern": "a.test", "enabled": 1, "important": 1,
         "appInverted": 1, "targetValue": "1.1.1.1",
         "sourceName": "useradd", "sourceEnabled": 1}
    ])");
    const json::Value rules = rule_from_joined("rewrite", joined, names());
    CHECK(rules[0]["target"] == "1.1.1.1");
    CHECK(rules[0]["important"] == false);
    CHECK(rules[0]["appInverted"] == false);
}

TEST_CASE("rule store rows: split rows group sources by rule id") {
    const json::Value rules_rows = parse(R"([
        {"id": 20, "pattern": "b.test", "enabled": 1},
        {"id": 10, "pattern": "a.test", "enabled": 1}
    ])");
    const json::Value source_rows = parse(R"([
        {"ruleId": 10, "source": "useradd", "enabled": 0},
        {"ruleId": 20, "source": "useradd", "enabled": 1}
    ])");
    const json::Value rules = rule_from_sources("block", rules_rows, source_rows, names());
    CHECK(rules[0]["pattern"] == "b.test");
    CHECK(rules[0]["enabled"] == true);
    CHECK(rules[1]["pattern"] == "a.test");
    CHECK(rules[1]["enabled"] == false);
}

TEST_CASE("rule store identity: a target is an address or a hostname") {
    CHECK(rewrite_target_type(std::nullopt) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("1.1.1.1")) == TargetType::Ipv4);
    CHECK(rewrite_target_type(std::string("010.0.0.1")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("256.1.1.1")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("1.2.3")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("1.2.3.4.5")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("::1")) == TargetType::Ipv6);
    CHECK(rewrite_target_type(std::string("::ffff:1.1.1.1")) == TargetType::Ipv6);
    CHECK(rewrite_target_type(std::string("fe80::1%eth0")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("[::1]")) == TargetType::Cname);
    CHECK(rewrite_target_type(std::string("d.example")) == TargetType::Cname);
}

TEST_CASE("rule store identity: the global identity covers every unique key column") {
    const json::Value rule = parse(
        R"({"pattern": "a.test", "important": false, "appScope": null,
            "appInverted": false, "dnsType": null, "isRegex": false})");
    const IdentityResult built = identity("block", Flavor::Global, rule, std::nullopt, 1000);
    CHECK(built.table == "block_rule");
    CHECK(built.source_table == "block_rule_source");
    CHECK(built.where ==
          "pattern = ? AND important = ? AND appScope IS NULL AND appInverted = ? AND denyallow "
          "IS NULL AND dnsType IS NULL AND isRegex = ?");
    CHECK(json::dump(json::Value(built.args)) == R"(["a.test",0,0,0])");
    CHECK(built.row["enabled"] == 1);
    CHECK(built.row["appScope"].is_null());
    CHECK(built.row["isWildcard"] == 0);
    CHECK(built.row["addedAt"] == 1000);
}

TEST_CASE("rule store identity: denyallow is part of the identity") {
    const auto first = identity("block", Flavor::Global,
                                parse(R"({"pattern": "a.test", "denyallow": "safe.a.test"})"),
                                std::nullopt, 1000);
    const auto second = identity("block", Flavor::Global,
                                 parse(R"({"pattern": "a.test", "denyallow": "other.a.test"})"),
                                 std::nullopt, 1000);
    CHECK(first.where == second.where);
    CHECK(json::dump(json::Value(first.args)) != json::dump(json::Value(second.args)));
    CHECK(first.args[3] == "safe.a.test");
    CHECK(second.args[3] == "other.a.test");
    CHECK(first.row["denyallow"] == "safe.a.test");
    const auto empty = identity("block", Flavor::Global,
                                parse(R"({"pattern": "a.test", "denyallow": ""})"),
                                std::nullopt, 1000);
    CHECK(empty.where.find("denyallow IS NULL") != std::string::npos);
    CHECK(empty.row["denyallow"].is_null());
}

TEST_CASE("rule store identity: a scoped rule uses its own identity") {
    const json::Value rule = parse(R"({"pattern": "a.test", "important": true})");
    const IdentityResult built =
        identity("allow", Flavor::Scoped, rule, std::string_view("com.a"), 1000);
    CHECK(built.table == "allow_rule");
    CHECK(built.where == "pattern = ? AND important = ? AND appScope = ? AND appInverted = 0");
    CHECK(json::dump(json::Value(built.args)) == R"(["a.test",1,"com.a"])");
    CHECK(built.row["appScope"] == "com.a");
    CHECK(built.row["rawLine"] == "a.test");
    CHECK(built.row["important"] == 1);
}

TEST_CASE("rule store identity: the full block marker matches any slice of the scope list") {
    const json::Value rule = parse(R"({"pattern": "*"})");
    const IdentityResult built =
        identity("block", Flavor::FullBlock, rule, std::string_view("com.a"), 1000);
    CHECK(built.where ==
          "pattern = ? AND appInverted = 0 AND (appScope = ? OR appScope LIKE ? OR appScope "
          "LIKE ? OR appScope LIKE ?)");
    CHECK(json::dump(json::Value(built.args)) ==
          R"(["*","com.a","com.a|%","%|com.a|%","%|com.a"])");
    CHECK(built.row["rawLine"] == "*$app=com.a");
    CHECK(built.row["isWildcard"] == 1);
    CHECK(built.row["appScope"] == "com.a");
}

TEST_CASE("rule store identity: a rewrite identity is the target triple") {
    const json::Value rule = parse(R"({"pattern": "a.test", "target": "1.1.1.1"})");
    const IdentityResult built = identity("rewrite", Flavor::Global, rule, std::nullopt, 1000);
    CHECK(built.table == "rewrite_rule");
    CHECK(built.where == "pattern = ? AND targetType = ? AND targetValue = ?");
    CHECK(built.target_type == TargetType::Ipv4);
    CHECK(json::dump(json::Value(built.args)) == R"(["a.test","IPv4","1.1.1.1"])");
    CHECK(built.row["targetType"] == "IPv4");
    CHECK(built.row["rawLine"] == "a.test");
    CHECK(built.row["enabled"] == 1);
    const auto cleared = identity("rewrite", Flavor::Global,
                                  parse(R"({"pattern": "a.test", "target": null})"),
                                  std::nullopt, 1000);
    CHECK(cleared.target_type == TargetType::Cname);
    CHECK(cleared.row["targetValue"].is_null());
}

TEST_CASE("rule store identity: the app predicates share one scope clause") {
    const Predicate scope = predicate("scope", "com.a");
    CHECK(scope.where ==
          "(appScope = ? OR appScope LIKE ? OR appScope LIKE ? OR appScope LIKE ?)");
    CHECK(json::dump(json::Value(scope.args)) == R"(["com.a","com.a|%","%|com.a|%","%|com.a"])");
    const Predicate load = predicate("loadForApp", "com.a");
    CHECK(load.where ==
          "(appScope = ? OR appScope LIKE ? OR appScope LIKE ? OR appScope LIKE ?) AND "
          "appInverted = 0 AND pattern <> ?");
    CHECK(load.args[0] == "com.a");
    CHECK(load.args[4] == "*");
    const Predicate full = predicate("fullBlock", "com.a");
    CHECK(full.where.starts_with("pattern = ? AND appInverted = 0 AND (appScope = ?"));
    const Predicate enabled = predicate("fullBlockEnabled", "com.a");
    CHECK(enabled.where.find("enabled = 1") != std::string::npos);
}

namespace {

json::Value parsed_import() {
    return parse(R"({
        "blockRules": [
            {"pattern": "a.test", "rawLine": "@@a.test", "important": true,
             "appScope": "com.a", "appInverted": false, "isWildcard": false,
             "denyallow": null, "isRegex": false, "dnsType": null}
        ],
        "allowRules": [{"pattern": "b.test", "rawLine": "b.test"}],
        "rewriteRules": [{"pattern": "c.test", "targetType": "IPv4",
                          "targetValue": "1.1.1.1", "rawLine": "c.test 1.1.1.1"}],
        "urlBlockRules": [
            {"pattern": "https://a.test/x", "rawLine": "|https://a.test/x", "isAllow": false},
            {"pattern": "https://a.test/y", "rawLine": "|https://a.test/y",
             "isAllow": false, "appScope": "com.a"}
        ],
        "urlAllowRules": [{"pattern": "https://b.test", "rawLine": "@@||b.test",
                           "isAllow": true}],
        "cosmeticRules": [{"domain": "a.test", "selector": ".ad"}],
        "ipRules": [{"cidr": "1.2.3.0/24", "rawLine": "1.2.3.0/24", "isAllow": false}],
        "duplicateCount": 2,
        "invalidCount": 1,
        "unsupportedCount": 3,
        "badfilteredCount": 4
    })");
}

}  // namespace

TEST_CASE("rule store import: an import queues one batch per family and chunk") {
    const json::Value parsed = parsed_import();
    const ImportPlan plan = import_plan(parsed, "sub_4", "domain", true, 1000, 7000);
    const json::Value batches = json::Value(batches_json(plan.batches));
    CHECK(json::dump(batches[0]["family"]) == R"("block")");
    CHECK(json::dump(batches[1]["family"]) == R"("allow")");
    CHECK(json::dump(batches[2]["family"]) == R"("rewrite")");
    CHECK(json::dump(batches[3]["family"]) == R"("urlBlock")");
    CHECK(json::dump(batches[4]["family"]) == R"("urlAllow")");
    CHECK(json::dump(batches[5]["family"]) == R"("cosmetic")");
    CHECK(json::dump(batches[6]["family"]) == R"("ip")");
    CHECK(batches.size() == 7);
    const auto& block = batches[0]["steps"];
    CHECK(block.size() == 6);
    CHECK(block[0]["sql"].get<std::string>().starts_with(
        "CREATE TEMP TABLE IF NOT EXISTS diting_import_domain"));
    CHECK(block[2]["sql"].get<std::string>().starts_with("INSERT INTO diting_import_domain"));
    CHECK(block[3]["sql"].get<std::string>().find("FROM diting_import_domain t") !=
          std::string::npos);
    CHECK(block[3]["sql"].get<std::string>().find("r.denyallow IS t.denyallow") !=
          std::string::npos);
    CHECK(block[3]["changes"] == false);
    CHECK(block[4]["changes"] == true);
    CHECK(block[4]["args"][0] == "sub_4");
    CHECK(block[4]["args"][1] == 1);
    CHECK(block[5]["sql"] == "DELETE FROM diting_import_domain");
    const auto& url_block = batches[3]["steps"];
    CHECK(url_block[2]["sql"].get<std::string>().find("INSERT INTO diting_import_url") !=
          std::string::npos);
    CHECK(url_block[4]["args"][0] == "sub_4");
    CHECK(url_block[4]["args"][1] == 1);
    CHECK(plan.counts.type_skipped == 0);
    CHECK(plan.counts.cosmetic == 1);
    const json::Value counters = summary(plan);
    CHECK(counters["duplicate"] == 2);
    CHECK(counters["badfiltered"] == 4);
}

TEST_CASE("rule store import: chunks split a family without changing its order") {
    const json::Value many = parse(R"({
        "blockRules": [
            {"pattern": "a.test", "rawLine": "a.test"},
            {"pattern": "b.test", "rawLine": "b.test"},
            {"pattern": "c.test", "rawLine": "c.test"}
        ]
    })");
    const ImportPlan plan = import_plan(many, "useradd", "domain", false, 2, 1);
    const json::Value batches = json::Value(batches_json(plan.batches));
    CHECK(batches.size() == 2);
    CHECK(batches[0]["steps"].size() == 6);
    CHECK(batches[1]["steps"].size() == 6);
    const std::string first = batches[0]["steps"][2]["sql"];
    const std::string second = batches[1]["steps"][2]["sql"];
    CHECK(std::count(first.begin(), first.end(), '?') == 20);
    CHECK(std::count(second.begin(), second.end(), '?') == 10);
    CHECK(batches[0]["steps"][4]["args"][1] == 0);
}

TEST_CASE("rule store import: a staging commit swaps every source table atomically") {
    const json::Value plan = plan_json(commit_source_plan("staging_sub_4", "sub_4", true));
    const auto& steps = plan["steps"];
    CHECK(steps.size() == 24);
    CHECK(steps[0]["sql"] == "DELETE FROM block_rule_source WHERE source = ?");
    CHECK(json::dump(steps[0]["args"]) == R"(["sub_4"])");
    CHECK(steps[1]["sql"].get<std::string>().find(
              "SELECT ruleId, ?, ? FROM block_rule_source WHERE source = ?") !=
          std::string::npos);
    CHECK(json::dump(steps[1]["args"]) == R"(["sub_4",1,"staging_sub_4"])");
    CHECK(json::dump(steps[2]["args"]) == R"(["staging_sub_4"])");
    CHECK(plan["orphans"].size() == 8);
}

TEST_CASE("rule store import: a hosts dataset drops the families its table cannot hold") {
    const json::Value parsed = parsed_import();
    const ImportPlan plan = import_plan(parsed, "sub_4", "hosts", true, 1000, 1);
    const json::Value batches = json::Value(batches_json(plan.batches));
    CHECK(batches.size() == 2);
    CHECK(batches[0]["family"] == "block");
    CHECK(batches[1]["family"] == "rewrite");
    CHECK(plan.counts.type_skipped == 6);
    CHECK(plan.counts.cosmetic == 0);
}

TEST_CASE("rule store import: a hosts dataset counts scriptlet and remove param as skipped") {
    const json::Value parsed = parse(R"json({
        "blockRules": [{"pattern": "a.test", "rawLine": "a.test"}],
        "scriptletRules": [{"domain": "a.test", "name": "set-constant",
                            "argsJson": "[]", "rawLine": "a.test##+js(set-constant)"}],
        "removeParamRules": [{"pattern": "https://a.test/x", "param": "utm_source",
                              "rawLine": "||a.test^$removeparam=utm_source"}]
    })json");
    const ImportPlan plan = import_plan(parsed, "sub_4", "hosts", true, 1000, 1);
    CHECK(plan.batches.size() == 1);
    CHECK(plan.batches[0].family == "block");
    CHECK(plan.counts.type_skipped == 2);
    CHECK(plan.counts.cosmetic == 0);
}

TEST_CASE("rule store import: a rule without spaces still produces an empty plan") {
    const json::Value empty = parse("{}");
    const ImportPlan plan = import_plan(empty, "sub_4", "domain", true, 1000, 1);
    CHECK(plan.batches.empty());
    CHECK(plan.counts.cosmetic == 0);
    CHECK(plan.counts.type_skipped == 0);
}

TEST_CASE("rule store import: table names come from one place") {
    const json::Value tables = tables_plan();
    CHECK(tables["block"]["table"] == "block_rule");
    CHECK(tables["allow"]["sourceTable"] == "allow_rule_source");
    CHECK(tables["rewrite"]["table"] == "rewrite_rule");
    CHECK(tables["url"]["table"] == "go_url_rule");
    CHECK(tables["url"]["sourceTable"] == "go_url_rule_source");
    CHECK(tables["ip"]["table"] == "ip_rule");
    CHECK(tables["ip"]["sourceTable"] == "ip_rule_source");
    CHECK(json::dump(tables["userSources"]) == R"(["useradd","local_import","local_hosts"])");
}

TEST_CASE("rule store import: a source sweep deletes source rows then sweeps orphans in pages") {
    const json::Value plan = plan_json(remove_source_plan("sub_4"));
    const auto& steps = plan["steps"];
    CHECK(steps.size() == 8);
    CHECK(steps[0]["sql"] == "DELETE FROM block_rule_source WHERE source = ?");
    CHECK(json::dump(steps[0]["args"]) == R"(["sub_4"])");
    const auto& orphans = plan["orphans"];
    CHECK(orphans.size() == 8);
    CHECK(orphans[0]["table"] == "block_rule");
    CHECK(json::dump(orphans[0]["selectArgs"]) == "[2000]");
    CHECK(orphans[0]["selectSql"].get<std::string>().find(
              "NOT EXISTS (SELECT 1 FROM block_rule_source s WHERE s.ruleId = block_rule.id)") !=
          std::string::npos);
    CHECK(orphans[3]["deletePrefix"] == "DELETE FROM go_url_rule WHERE id IN (");
}

TEST_CASE("rule store import: toggling a source updates every source table") {
    const json::Value plan = plan_json(set_source_enabled_plan("sub_4", false));
    const auto& steps = plan["steps"];
    CHECK(steps.size() == 8);
    CHECK(steps[2]["sql"] == "UPDATE rewrite_rule_source SET enabled = ? WHERE source = ?");
    CHECK(json::dump(steps[2]["args"]) == R"([0,"sub_4"])");
}

TEST_CASE("rule store import: a page query walks ids downwards with its sources joined in") {
    const json::Value query = page_query("block", 500, 800);
    const std::string sql = query["sql"];
    CHECK(sql.find("WHERE id < ?") != std::string::npos);
    CHECK(sql.find("LIMIT ?") != std::string::npos);
    CHECK(sql.find("LEFT JOIN block_rule_source s ON s.ruleId = r.id") != std::string::npos);
    CHECK(json::dump(query["args"]) == "[500,800]");
    const json::Value first = page_query("rewrite", std::nullopt, std::nullopt);
    const std::string first_sql = first["sql"];
    CHECK(first_sql.find("WHERE") == std::string::npos);
    CHECK(first_sql.find("LIMIT") == std::string::npos);
    CHECK(first_sql.find("LEFT JOIN rewrite_rule_source") != std::string::npos);
    CHECK(json::dump(first["args"]) == "[]");
}

TEST_CASE("rule store ffi: abi version and allocation") {
    CHECK(diting_rule_store_core_abi_version() == 1);
    CHECK(diting_rule_store_core_alloc(0) == nullptr);
    uint8_t* pointer = diting_rule_store_core_alloc(16);
    REQUIRE(pointer != nullptr);
    for (size_t index = 0; index < 16; ++index) {
        CHECK(pointer[index] == 0);
    }
    diting_rule_store_core_free(pointer, 16);
    diting_rule_store_core_free(nullptr, 16);
}

TEST_CASE("rule store ffi: an unknown operation is rejected") {
    const std::string request = R"({"op":"nope"})";
    size_t length = 3;
    uint8_t* pointer = diting_rule_store_core_plan(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &length);
    CHECK(pointer == nullptr);
    CHECK(length == 0);
}

TEST_CASE("rule store ffi: rows round trip through the boundary") {
    const std::string request = R"({
        "kind": "block",
        "subscriptions": [{"id": 4, "name": "订阅A"}],
        "joined": [
            {"id": 9, "pattern": "a.test", "enabled": 1, "important": 0,
             "sourceName": "sub_4", "sourceEnabled": 1},
            {"id": 9, "pattern": "a.test", "enabled": 1, "important": 0,
             "sourceName": "useradd", "sourceEnabled": 1}
        ]
    })";
    json::Value answer;
    call_abi(diting_rule_store_core_rows, request, answer);
    CHECK(answer["rules"][0]["subscriptionName"] == "订阅A");
    CHECK(answer["rules"][0]["source"] == "subscription");
}

TEST_CASE("rule store ffi: target type is reported for a single target") {
    for (const auto& [target, expected] : std::vector<std::pair<std::string, std::string>>{
             {"1.1.1.1", "IPv4"}, {"::1", "IPv6"}, {"a.test", "CNAME"}, {"", "CNAME"}}) {
        const std::string request =
            std::string(R"({"op":"targetType","target":")") + target + R"("})";
        json::Value answer;
        call_abi(diting_rule_store_core_plan, request, answer);
        CHECK(answer["type"] == expected);
    }
}

TEST_CASE("rule store ffi: invalid input returns a null buffer") {
    const std::string request = "{";
    size_t length = 5;
    uint8_t* pointer = diting_rule_store_core_rows(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &length);
    CHECK(pointer == nullptr);
    CHECK(length == 0);
}
