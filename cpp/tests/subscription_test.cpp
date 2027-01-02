#include <doctest/doctest.h>

#include <cstdint>
#include <fstream>
#include <optional>
#include <sstream>
#include <string>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/subscription/fetch.hpp"
#include "kernels/subscription/health.hpp"
#include "kernels/subscription/model.hpp"
#include "kernels/subscription/subscription.hpp"
#include "kernels/subscription/url.hpp"

using diting::json::Value;
using namespace diting::subscription;

namespace {

Value read_fixture(const char* name) {
    const std::string path = std::string(DITING_FIXTURE_DIR) + "/" + name;
    std::ifstream file(path, std::ios::binary);
    REQUIRE(file.is_open());
    std::ostringstream buffer;
    buffer << file.rdbuf();
    auto parsed = diting::json::parse(buffer.str());
    REQUIRE(parsed.has_value());
    return *parsed;
}

std::string chosen(const Value& value, const char* key) {
    const auto* item = diting::json::member(value, key);
    const auto text = diting::json::as_str(item);
    return text.has_value() ? std::string(*text) : std::string();
}

std::optional<std::string> optional_text(const Value& value, const char* key) {
    const auto* item = diting::json::member(value, key);
    if (item == nullptr || item->is_null()) {
        return std::nullopt;
    }
    const auto text = diting::json::as_str(item);
    if (!text.has_value()) {
        return std::nullopt;
    }
    return std::string(*text);
}

UrlParts fixture_parts(const Value& case_value) {
    UrlParts parts;
    parts.parsed = diting::json::as_bool(diting::json::member(case_value, "parsed")).value_or(false);
    parts.has_scheme =
        diting::json::as_bool(diting::json::member(case_value, "hasScheme")).value_or(false);
    parts.scheme = chosen(case_value, "scheme");
    parts.host = chosen(case_value, "host");
    parts.path = chosen(case_value, "path");
    parts.query = chosen(case_value, "query");
    return parts;
}

UrlParts parts_of(const char* scheme, const char* host, const char* path, const char* query) {
    UrlParts parts;
    parts.parsed = true;
    parts.has_scheme = true;
    parts.scheme = scheme;
    parts.host = host;
    parts.path = path;
    parts.query = query;
    return parts;
}

std::string error_kind(const std::expected<void, UrlError>& result) {
    return result.has_value() ? std::string() : std::string(to_string(result.error()));
}

template <typename T, typename E>
std::string expected_error(const std::expected<T, E>& result) {
    return result.has_value() ? std::string() : std::string(to_string(result.error()));
}

Value call_op(const Value& request) {
    auto answer = handle_operation(request);
    REQUIRE(answer.has_value());
    return *answer;
}

}  // namespace

TEST_CASE("url fixtures match the shared corpus") {
    const Value fixture = read_fixture("url.json");
    for (const auto& case_value : fixture["urls"]) {
        const UrlParts parts = fixture_parts(case_value);
        const std::string address = chosen(case_value, "url");
        const auto validate_result = validate(address, parts);
        CHECK(error_kind(validate_result) == optional_text(case_value, "validateKind").value_or(""));
        CHECK(extract_name(address, parts.path, parts.host) == chosen(case_value, "name"));
        const auto built = build_mirror("https://m.example.com/{url}", address, parts);
        CHECK((built.has_value() ? std::optional<std::string>(*built) : std::nullopt) ==
              optional_text(case_value, "build"));
        CHECK(expected_error(built) == optional_text(case_value, "buildKind").value_or(""));
        const auto example = build_mirror(
            "https://m.example.com/{scheme}/{host}{pathAndQuery}", address, parts);
        CHECK((example.has_value() ? std::optional<std::string>(*example) : std::nullopt) ==
              optional_text(case_value, "example"));
        CHECK(expected_error(example) == optional_text(case_value, "exampleKind").value_or(""));
    }
    for (const auto& case_value : fixture["templates"]) {
        const auto template_value = optional_text(case_value, "template");
        const auto normalized = normalize_template(
            template_value.has_value() ? std::optional<std::string_view>(*template_value)
                                       : std::nullopt);
        std::optional<std::string> normalized_value;
        if (normalized.has_value()) {
            normalized_value = normalized.value();
        }
        CHECK(normalized_value == optional_text(case_value, "normalized"));
        CHECK(expected_error(normalized) == optional_text(case_value, "normalizeKind").value_or(""));
        const Value& example = case_value["exampleComponents"];
        UrlParts parts;
        parts.parsed = true;
        parts.has_scheme = true;
        parts.scheme = chosen(example, "scheme");
        parts.host = chosen(example, "host");
        parts.path = chosen(example, "path");
        parts.query = chosen(example, "query");
        const auto built = build_mirror(template_value.value_or(""),
                                        "https://example.com/rules.txt?q=1", parts);
        CHECK((built.has_value() ? std::optional<std::string>(*built) : std::nullopt) ==
              optional_text(case_value, "build"));
        CHECK(expected_error(built) == optional_text(case_value, "buildKind").value_or(""));
    }
    for (const auto& case_value : fixture["contents"]) {
        CHECK(count_effective_lines(chosen(case_value, "content")) ==
              diting::json::as_i64(diting::json::member(case_value, "lines")).value_or(-1));
    }
}

TEST_CASE("url encoder matches java") {
    CHECK(encode_java_url_encoder("a b") == "a%20b");
    CHECK(encode_java_url_encoder("https://example.com/rules.txt?q=1") ==
          "https%3A%2F%2Fexample.com%2Frules.txt%3Fq%3D1");
    CHECK(encode_java_url_encoder("-_.*~") == "-_.*%7E");
    CHECK(encode_java_url_encoder("\xe4\xb8\xad") == "%E4%B8%AD");
}

TEST_CASE("url replacement order is frozen") {
    const auto built =
        build_mirror("https://m/{url}", "https://x/{path}", parts_of("https", "x", "/a", ""));
    REQUIRE(built.has_value());
    CHECK(*built == "https://m/https://x//a");
}

TEST_CASE("url template requires a placeholder and http scheme") {
    const auto blank = normalize_template(std::string_view("   "));
    REQUIRE(blank.has_value());
    CHECK(!blank->has_value());
    const auto no_placeholder = normalize_template(std::string_view("https://m/static"));
    REQUIRE(!no_placeholder.has_value());
    CHECK(no_placeholder.error() == MirrorError::Placeholder);
    const auto bad_scheme = normalize_template(std::string_view("ftp://m/{url}"));
    REQUIRE(!bad_scheme.has_value());
    CHECK(bad_scheme.error() == MirrorError::Scheme);
    const auto trimmed = normalize_template(std::string_view("  https://m/{url}  "));
    REQUIRE(trimmed.has_value());
    CHECK(trimmed.value() == std::optional<std::string>("https://m/{url}"));
}

TEST_CASE("url validation order") {
    const auto empty = validate(" ", parts_of("https", "x", "/", ""));
    REQUIRE(!empty.has_value());
    CHECK(empty.error() == UrlError::Empty);
    const auto bad_format = validate("x", UrlParts{});
    REQUIRE(!bad_format.has_value());
    CHECK(bad_format.error() == UrlError::BadFormat);
    const auto not_http = validate("ftp://x", parts_of("ftp", "x", "/", ""));
    REQUIRE(!not_http.has_value());
    CHECK(not_http.error() == UrlError::NotHttp);
    const auto no_host = validate("https://", parts_of("https", "", "/", ""));
    REQUIRE(!no_host.has_value());
    CHECK(no_host.error() == UrlError::NoHost);
    CHECK(validate("https://x", parts_of("https", "x", "/", "")).has_value());
}

TEST_CASE("model fixtures match the shared corpus") {
    const Value fixture = read_fixture("model.json");
    for (const auto& case_value : fixture["records"]) {
        const Value parsed = record_from_row(case_value["row"]);
        Value expected = case_value["expected"];
        expected.erase("isRemote");
        CHECK(diting::json::equal(parsed, expected));
        const bool expected_remote =
            diting::json::as_bool(diting::json::member(case_value["expected"], "isRemote"))
                .value_or(false);
        CHECK((chosen(parsed, "sourceType") != "local") == expected_remote);
    }
    for (const auto& case_value : fixture["groups"]) {
        CHECK(diting::json::equal(group_from_row(case_value["row"]), case_value["expected"]));
    }
    for (const auto& case_value : fixture["items"]) {
        CHECK(diting::json::equal(item_from_row(case_value["row"]), case_value["expected"]));
    }
    for (auto it = fixture["kinds"].begin(); it != fixture["kinds"].end(); ++it) {
        const std::string& key = it.key();
        std::optional<std::string_view> value;
        if (key != "null") {
            value = key;
        }
        CHECK(std::string(kind(value)) == chosen(it.value(), "normalize"));
        const std::string lowered =
            value.has_value() ? diting::unicode::to_lower(diting::unicode::trim(*value)) : "";
        const bool canonical = lowered == "domain" || lowered == "hosts";
        CHECK(canonical ==
              diting::json::as_bool(diting::json::member(it.value(), "canonical")).value_or(false));
    }
    for (auto it = fixture["sourceTypes"].begin(); it != fixture["sourceTypes"].end(); ++it) {
        const std::string& key = it.key();
        std::optional<std::string_view> value;
        if (key != "null") {
            value = key;
        }
        CHECK(std::string(source_type(value)) == chosen(fixture["sourceTypes"], key.c_str()));
    }
    for (auto it = fixture["importStates"].begin(); it != fixture["importStates"].end(); ++it) {
        const std::string& key = it.key();
        std::optional<std::string_view> value;
        if (key != "null") {
            value = key;
        }
        CHECK(std::string(import_state(value)) == chosen(fixture["importStates"], key.c_str()));
    }
    for (auto it = fixture["autoUpdateStatuses"].begin();
         it != fixture["autoUpdateStatuses"].end(); ++it) {
        const std::string& key = it.key();
        std::optional<std::string_view> value;
        if (key != "null") {
            value = key;
        }
        CHECK(std::string(auto_update_status(value)) ==
              chosen(fixture["autoUpdateStatuses"], key.c_str()));
    }
}

TEST_CASE("model storage normalisation and defaults") {
    CHECK(std::string(source_type("local")) == "local");
    CHECK(std::string(source_type("LOCAL")) == "remote");
    CHECK(std::string(kind(" HOSTS ")) == "hosts");
    CHECK(std::string(kind("weird")) == "domain");
    CHECK(std::string(import_state("failed")) == "failed");
    CHECK(std::string(auto_update_status("x")) == "pending_retry");

    const Value row = record_from_row(Value::object());
    CHECK(row["enabled"] == Value(true));
    CHECK(row["mirrorFallback"] == Value(true));
    CHECK(row["sourceType"] == Value("remote"));
    CHECK(row["kind"] == Value("domain"));
    CHECK(row["importState"] == Value("ready"));
    CHECK(row["groupId"].is_null());

    CHECK(local_name_of("content://x/y/Rules.TXT") == std::optional<std::string>("Rules"));
    CHECK(!local_name_of("content://x/y/.txt").has_value());
    CHECK(!local_name_of("").has_value());
}

TEST_CASE("fetch targets mirror precedence") {
    const UrlParts parts = parts_of("https", "example.com", "/rules.txt", "");
    Value request{
        {"record", Value{{"url", "https://example.com/rules.txt"},
                         {"sourceType", "remote"},
                         {"mirrorTemplate", "https://m/{url}"},
                         {"mirrorFallback", true}}},
        {"globalTemplate", "https://g/{url}"},
        {"urlParts", Value{{"parsed", true},
                           {"hasScheme", true},
                           {"scheme", "https"},
                           {"host", "example.com"},
                           {"path", "/rules.txt"},
                           {"query", ""}}},
    };
    auto answer = fetch_targets(request);
    REQUIRE(answer["targets"].size() == 2);
    CHECK(answer["targets"][0]["url"] == Value("https://m/https://example.com/rules.txt"));
    CHECK(answer["targets"][0]["allowFallback"] == Value(true));
    CHECK(answer["targets"][1]["url"] == Value("https://example.com/rules.txt"));
    CHECK(answer["targets"][1]["allowFallback"] == Value(false));

    request["record"]["mirrorFallback"] = false;
    answer = fetch_targets(request);
    REQUIRE(answer["targets"].size() == 1);
    CHECK(answer["targets"][0]["allowFallback"] == Value(false));

    request["record"]["mirrorTemplate"] = nullptr;
    request["record"]["mirrorFallback"] = false;
    answer = fetch_targets(request);
    REQUIRE(answer["targets"].size() == 2);
    CHECK(answer["targets"][0]["url"] == Value("https://g/https://example.com/rules.txt"));
    CHECK(answer["targets"][0]["allowFallback"] == Value(true));
    CHECK(answer["targets"][1]["url"] == Value("https://example.com/rules.txt"));

    request["record"]["mirrorTemplate"] = "ftp://m/{url}";
    request["record"]["mirrorFallback"] = true;
    request["globalTemplate"] = nullptr;
    answer = fetch_targets(request);
    REQUIRE(answer["targets"].size() == 1);
    CHECK(answer["targets"][0]["url"] == Value("https://example.com/rules.txt"));
    (void)parts;
}

TEST_CASE("fetch verdicts and validators") {
    auto verdict_of = [](int64_t status, bool validators) {
        const Value answer = fetch_verdict(
            Value{{"status", status}, {"useValidators", validators}});
        return std::string(answer["kind"].get<std::string>());
    };
    CHECK(verdict_of(412, true) == "retry");
    CHECK(verdict_of(412, false) == "failed");
    CHECK(verdict_of(304, true) == "notModified");
    CHECK(verdict_of(304, false) == "notModified");
    CHECK(verdict_of(200, true) == "content");
    CHECK(verdict_of(204, false) == "content");
    CHECK(verdict_of(500, true) == "failed");
    CHECK(diting::json::equal(fetch_verdict(Value{{"status", "x"}}),
                              Value{{"kind", "failed"}, {"status", 0}}));

    CHECK(diting::json::equal(
        fetch_headers(Value{{"etag", ""}, {"lastModified", nullptr}, {"useValidators", true}}),
        Value::object()));
    CHECK(diting::json::equal(
        fetch_headers(Value{{"etag", "abc"},
                            {"lastModified", "yesterday"},
                            {"useValidators", true}}),
        Value{{"ifNoneMatch", "abc"}, {"ifModifiedSince", "yesterday"}}));
    CHECK(diting::json::equal(
        fetch_headers(Value{{"etag", "abc"}, {"useValidators", false}}), Value::object()));
}

TEST_CASE("health classification precedence") {
    CHECK(std::string(health_classify("ready", 10, 1'000, std::nullopt)) == "ok");
    CHECK(std::string(health_classify("ready", 0, 0, std::nullopt)) == "failed");
    CHECK(std::string(health_classify("failed", 10, 1'000, std::nullopt)) == "cached");
    CHECK(std::string(health_classify("failed", 0, 0, std::nullopt)) == "failed");
    CHECK(std::string(health_classify("ready", 10, 1'000, "unchanged")) == "unchanged");
    CHECK(std::string(health_classify("ready", 10, 1'000, "ok")) == "ok");
    CHECK(std::string(health_classify("ready", 10, 1'000, "failed")) == "cached");
    CHECK(std::string(health_classify("ready", 0, 0, "failed")) == "failed");

    const Value summary = health_summary_request(Value{
        {"rows", Value::array({
                     Value{{"importState", "ready"}, {"ruleCount", 5}, {"lastUpdated", 100}},
                     Value{{"importState", "failed"}, {"ruleCount", 5}, {"lastUpdated", 100}},
                     Value{{"importState", "failed"}, {"ruleCount", 0}, {"lastUpdated", 0}},
                 })},
    });
    CHECK(summary["ok"] == Value(1));
    CHECK(summary["cached"] == Value(1));
    CHECK(summary["failed"] == Value(1));
    CHECK(summary["total"] == Value(3));
}

TEST_CASE("subscription schedule wrapper drops window flag") {
    const int64_t hour = 3'600'000;
    const int64_t day = 86'400'000;
    const int64_t now = 100 * day;
    const Value answer = call_op(Value{
        {"op", "schedule.evaluate"},
        {"schedule", "interval"},
        {"intervalHours", 24},
        {"sinceMs", 0},
        {"nowMs", now},
        {"nowDay", 100},
        {"sinceDay", 0},
        {"sinceBeforeDay", 0},
        {"slots", Value::array()},
        {"records", Value::array()},
    });
    CHECK(diting::json::equal(answer, Value{{"due", Value::array()}, {"nextDueAt", nullptr}}));

    const Value due_answer = call_op(Value{
        {"op", "schedule.evaluate"},
        {"schedule", "interval"},
        {"intervalHours", 24},
        {"sinceMs", 0},
        {"nowMs", now},
        {"nowDay", 100},
        {"sinceDay", 0},
        {"sinceBeforeDay", 0},
        {"slots", Value::array()},
        {"records", Value::array({Value{{"id", 1}, {"lastAttemptAt", 0}}})},
    });
    CHECK(diting::json::equal(due_answer["due"], Value::array({1})));
    CHECK(due_answer["nextDueAt"] == Value(now));
    (void)hour;
}

TEST_CASE("subscription ffi operations") {
    CHECK(!handle_operation(Value{{"op", "nope"}}).has_value());
    const Value validate_answer = call_op(Value{
        {"op", "url.validate"},
        {"url", "https://example.com/a"},
        {"urlParts", Value{{"parsed", true},
                           {"hasScheme", true},
                           {"scheme", "https"},
                           {"host", "example.com"},
                           {"path", "/a"},
                           {"query", ""}}},
    });
    CHECK(validate_answer["error"].is_null());
    const Value built = call_op(Value{
        {"op", "url.build"},
        {"template", "https://m/{host}{path}"},
        {"url", "https://example.com/a"},
        {"urlParts", Value{{"parsed", true},
                           {"hasScheme", true},
                           {"scheme", "https"},
                           {"host", "example.com"},
                           {"path", "/a"},
                           {"query", ""}}},
    });
    CHECK(built["url"] == Value("https://m/example.com/a"));
}
