#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/rule_version/rule_version.hpp"

using diting::json::Value;
using namespace diting::rule_version;

extern "C" uint32_t diting_rule_version_core_abi_version();
extern "C" uint8_t* diting_rule_version_core_alloc(size_t);
extern "C" void diting_rule_version_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_rule_version_core_call(const uint8_t*, size_t, size_t*);

namespace {

std::vector<std::string> rules(std::initializer_list<const char*> items) {
    std::vector<std::string> out;
    for (const char* item : items) {
        out.emplace_back(item);
    }
    return out;
}

VersionEntry entry(const char* hash, int64_t count, int64_t at) {
    return VersionEntry{hash, count, at};
}

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("rule version diff reports added removed and unchanged") {
    const RuleDiff result = diff(rules({"a", "b", "c"}), rules({"b", "c", "d"}));
    CHECK(result.added == rules({"d"}));
    CHECK(result.removed == rules({"a"}));
    CHECK(result.added_count == 1);
    CHECK(result.removed_count == 1);
    CHECK(result.unchanged_count == 2);
    CHECK(result.delta == 0);
}

TEST_CASE("rule version diff dedupes and ignores blanks") {
    const RuleDiff result = diff(rules({"a", "a", " "}), rules({"a", "b", "b"}));
    CHECK(result.added_count == 1);
    CHECK(result.removed_count == 0);
    CHECK(result.unchanged_count == 1);
}

TEST_CASE("rule version diff samples but counts everything") {
    std::vector<std::string> old_rules;
    std::vector<std::string> new_rules;
    for (int i = 0; i < 300; ++i) {
        old_rules.push_back("old" + std::to_string(i));
    }
    for (int i = 0; i < 400; ++i) {
        new_rules.push_back("new" + std::to_string(i));
    }
    const RuleDiff result = diff(old_rules, new_rules);
    CHECK(result.added.size() == kSampleLimit);
    CHECK(result.removed.size() == kSampleLimit);
    CHECK(result.added_count == 400);
    CHECK(result.removed_count == 300);
    CHECK(result.delta == 100);
}

TEST_CASE("rule version record prepends new head") {
    const std::vector<VersionEntry> existing{entry("h2", 20, 200)};
    const auto next = record(existing, "h3", 30, 300, std::nullopt);
    REQUIRE(!next.empty());
    CHECK(next.front().hash == "h3");
    CHECK(next.size() == 2);
}

TEST_CASE("rule version record skips unchanged head") {
    const std::vector<VersionEntry> existing{entry("h2", 20, 200)};
    const auto next = record(existing, "h2", 999, 999, std::nullopt);
    CHECK(next == existing);
}

TEST_CASE("rule version record caps history") {
    std::vector<VersionEntry> history;
    for (int i = 0; i < 20; ++i) {
        history = record(history, "h" + std::to_string(i), i, i, 5);
    }
    REQUIRE(history.size() == 5);
    CHECK(history.front().hash == "h19");
    CHECK(history.back().hash == "h15");
}

TEST_CASE("rule version record drops a duplicate deeper in history") {
    const std::vector<VersionEntry> existing{entry("h1", 1, 1), entry("h2", 2, 2)};
    const auto next = record(existing, "h1", 1, 3, std::nullopt);
    int count = 0;
    for (const auto& item : next) {
        if (item.hash == "h1") {
            ++count;
        }
    }
    CHECK(count == 1);
    CHECK(next.front().hash == "h1");
}

TEST_CASE("rule version record treats zero max as default and caps max") {
    const std::vector<VersionEntry> existing{entry("h2", 20, 200)};
    CHECK(record(existing, "h3", 30, 300, 0).size() == 2);
    std::vector<VersionEntry> many;
    for (int i = 0; i < 80; ++i) {
        many = record(many, "x" + std::to_string(i), i, i, 100);
    }
    CHECK(many.size() == kMaxVersionsLimit);
}

TEST_CASE("rule version trims unicode whitespace and rejects malformed input") {
    const RuleDiff result = diff(rules({"  a  ", "\u3000b\u00a0"}), rules({"a", "c"}));
    CHECK(result.added == rules({"c"}));
    CHECK(result.removed == rules({"b"}));
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"ruleversion.record","hash":1})")).has_value());
}

TEST_CASE("rule version dispatches diff and record operations") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"ruleversion.diff","old":["ads.com","track.net"],"new":["track.net","new.example"]})"));
    CHECK(answer["added"] == parse_or_fail(R"(["new.example"])"));
    CHECK(answer["removed"] == parse_or_fail(R"(["ads.com"])"));
    CHECK(answer["addedCount"] == Value(1));
    const Value recorded = *handle_operation(parse_or_fail(
        R"({"op":"ruleversion.record","versions":[{"hash":"h1","ruleCount":5,"createdAt":100}],"hash":"h2","ruleCount":6,"createdAt":200,"max":5})"));
    REQUIRE(recorded["versions"].is_array());
    CHECK(recorded["versions"].size() == 2);
    CHECK(recorded["versions"][0]["hash"] == Value("h2"));
    CHECK(recorded["versions"][0]["ruleCount"] == Value(6));
    const Value ignored = *handle_operation(parse_or_fail(
        R"({"op":"ruleversion.diff","old":["a",1,null],"new":"x"})"));
    CHECK(ignored["added"] == parse_or_fail(R"([])"));
    CHECK(ignored["removed"] == parse_or_fail(R"(["a"])"));
    CHECK(ignored["delta"] == Value(-1));
}

TEST_CASE("rule version decodes malformed history entries") {
    const Value recorded = *handle_operation(parse_or_fail(
        R"({"op":"ruleversion.record","versions":[{"hash":"h1"},{"ruleCount":2},{"hash":3},1,{"hash":"h2","ruleCount":1.5,"createdAt":"x"}],"hash":"h3"})"));
    REQUIRE(recorded["versions"].size() == 3);
    CHECK(recorded["versions"][0]["hash"] == Value("h3"));
    CHECK(recorded["versions"][1]["hash"] == Value("h1"));
    CHECK(recorded["versions"][1]["ruleCount"] == Value(0));
    CHECK(recorded["versions"][2]["hash"] == Value("h2"));
    CHECK(recorded["versions"][2]["ruleCount"] == Value(0));
    CHECK(recorded["versions"][2]["createdAt"] == Value(0));
}

TEST_CASE("rule version ffi round trip") {
    CHECK(diting_rule_version_core_abi_version() == 1);
    const std::string request =
        R"({"op":"ruleversion.diff","old":["a"],"new":["a","b"]})";
    size_t out_len = 0;
    uint8_t* pointer = diting_rule_version_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DRV1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["added"] == parse_or_fail(R"(["b"])"));
    diting_rule_version_core_free(pointer, out_len);
    CHECK(diting_rule_version_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_rule_version_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
