#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/rule_core/document.hpp"
#include "kernels/rule_core/dtri.hpp"
#include "kernels/rule_core/search.hpp"
#include "kernels/rule_core/snapshot.hpp"
#include "kernels/rule_core/stream.hpp"

namespace json = diting::json;
using namespace diting::rule_core;

TEST_CASE("rule core document: categorizes common rule types") {
    const CategorizedRules rules = parse_document(
        "! Title: test\n"
        "||ads.example.com^$important\n"
        "@@||safe.example.com^\n"
        "||rewrite.example.com^$dnsrewrite=1.2.3.4\n"
        "||url.example.com/path$script\n"
        "example.com##.ad-banner\n"
        "example.com##+js(set-constant, foo, false)\n"
        "||remove.example.com^$removeparam=utm_source\n"
        "2001:db8::/32\n"
        "||dup.example.com^\n"
        "||dup.example.com^\n"
        "||bad.example.com^\n"
        "||bad.example.com^$badfilter\n"
        "not a valid rule %%%\n");
    CHECK(rules.block_rules.size() == 2);
    CHECK(rules.allow_rules.size() == 1);
    CHECK(rules.rewrite_rules.size() == 1);
    CHECK(rules.url_block_rules.size() == 1);
    CHECK(rules.cosmetic_rules.size() == 1);
    CHECK(rules.scriptlet_rules.size() == 1);
    CHECK(rules.removeparam_rules.size() == 1);
    CHECK(rules.ip_rules.size() == 1);
    CHECK(rules.duplicate_count >= 1);
    CHECK(rules.invalid_count >= 1);
    CHECK(rules.badfiltered_count == 1);
}

TEST_CASE("rule core stream: chunk boundaries preserve totals") {
    const std::string text = "||a.example.com^\n||b.example.com^\n@@||c.example.com^\n";
    StreamParse stream(text, 1);
    size_t lines = 0;
    size_t total = 0;
    while (auto chunk = stream.next_rules()) {
        ++lines;
        total += chunk->size();
    }
    CHECK(lines >= 1);
    CHECK(total == 3);
}

TEST_CASE("rule core search: folds case and matches substrings") {
    CHECK(fold_search_text("Hello WORLD") == "hello world");
    RuleSearchIndex index;
    index.push("||ads.example.com^", std::nullopt);
    index.push("||safe.example.com^", std::string_view("target"));
    CHECK(index.len() == 2);
    const auto matches = index.matching("ADS.EXAMPLE");
    REQUIRE(matches.size() == 1);
    CHECK(matches[0] == 0);
}

TEST_CASE("rule core dtri: compiles rules into a valid header") {
    std::vector<dtri::Rule> rules;
    dtri::Rule rule;
    rule.pattern = "||ads.example.com^";
    rule.source = "sub_1";
    rules.push_back(rule);
    const std::vector<uint8_t> image = dtri::compile(rules);
    REQUIRE(image.size() >= dtri::kHeaderSize);
    const std::string_view view(reinterpret_cast<const char*>(image.data()), image.size());
    CHECK(dtri::validate_header(view.substr(0, dtri::kHeaderSize), image.size()).kind ==
          dtri::ValidationKind::Ok);
}

TEST_CASE("rule core snapshot: emits JSON document") {
    SnapshotInput input;
    SnapshotRow row;
    row.pattern = "||ads.example.com^";
    row.source = "sub_1";
    row.important = true;
    input.block.custom.push_back(row);
    input.block.index_usable = true;
    const std::string snapshot = build_snapshot(input);
    auto parsed = json::parse(snapshot);
    REQUIRE(parsed.has_value());
    CHECK(parsed->is_object());
    CHECK((*parsed).contains("globalBlock"));
    CHECK((*parsed).contains("appRules"));
}
