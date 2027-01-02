#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/app_update/app_update.hpp"

using diting::json::Value;
using namespace diting::app_update;

extern "C" uint32_t diting_app_update_core_abi_version();
extern "C" uint8_t* diting_app_update_core_alloc(size_t);
extern "C" void diting_app_update_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_app_update_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("app update compares integer components with missing segments as zero") {
    CHECK(is_newer_version("1.4.10", "1.4.9"));
    CHECK(!is_newer_version("1.4.9", "1.4.10"));
    CHECK(is_newer_version("1.5", "1.4.4"));
    CHECK(is_newer_version("1.4.4.1", "1.4.4"));
    CHECK(!is_newer_version("1.4", "1.4.0"));
    CHECK(!is_newer_version("latest", "1.4.4"));
    CHECK(!is_newer_version("1.4.x", "1.4.4"));
    CHECK(!is_newer_version("", "1.4.4"));
    CHECK(is_newer_version("v1.4.5", "1.4.4"));
    CHECK(is_newer_version("1.4.5-beta", "1.4.4"));
    CHECK(is_newer_version("+1.1", "1.0"));
    CHECK(!is_newer_version("1.4.4.0", "1.4.4"));
}

TEST_CASE("app update parses an available release and strips one v") {
    const Value answer = parse_latest_release(
        R"({"tag_name":"v1.4.5","body":"- fix","assets":[{"name":"DITING-arm64-v8a.apk","browser_download_url":"https://x/a.apk"}]})",
        "1.4.4");
    CHECK(answer["kind"] == Value("available"));
    CHECK(answer["version"] == Value("1.4.5"));
    CHECK(answer["fileName"] == Value("DITING-arm64-v8a.apk"));
    CHECK(answer["downloadUrl"] == Value("https://x/a.apk"));
    CHECK(answer["releaseNotes"] == Value("- fix"));
    CHECK(answer["currentVersion"] == Value("1.4.4"));
}

TEST_CASE("app update treats blank asset names as not apk") {
    const Value answer = parse_latest_release(
        R"({"tag_name":"v2.0.0","assets":[{"name":"  ","browser_download_url":" https://x/u.apk "}]})",
        "1.0.0");
    CHECK(answer["kind"] == Value("error"));
    CHECK(answer["code"] == Value("noApk"));
}

TEST_CASE("app update prefers arm64 assets and falls back to any apk") {
    const Value answer = parse_latest_release(
        R"({"tag_name":"v2.0.0","assets":[{"name":"universal.apk","browser_download_url":"https://x/u.apk"},{"name":"arm64-v8a.apk","browser_download_url":"https://x/a.apk"}]})",
        "1.0.0");
    CHECK(answer["downloadUrl"] == Value("https://x/a.apk"));
    const Value fallback = parse_latest_release(
        R"({"tag_name":"v2.0.0","assets":[{"name":"notes.txt","browser_download_url":"https://x/n.txt"},{"name":"universal.APK","browser_download_url":"https://x/u.apk"}]})",
        "1.0.0");
    CHECK(fallback["downloadUrl"] == Value("https://x/u.apk"));
}

TEST_CASE("app update reports explicit release errors") {
    CHECK(parse_latest_release("not json", "1.0.0")["code"] == Value("responseNotJson"));
    CHECK(parse_latest_release("[]", "1.0.0")["code"] == Value("unexpectedFormat"));
    CHECK(parse_latest_release(R"({"assets":[]})", "1.0.0")["code"] == Value("missingTag"));
    CHECK(parse_latest_release(
              R"({"tag_name":"v2.0.0","assets":[{"name":"x.zip","browser_download_url":"https://x/s.zip"}]})",
              "1.0.0")["code"] == Value("noApk"));
    CHECK(parse_latest_release(
              R"({"tag_name":"v2.0.0","assets":[{"name":"x.apk","browser_download_url":"  "}]})",
              "1.0.0")["code"] == Value("badDownloadUrl"));
}

TEST_CASE("app update reports same or older releases as up to date") {
    const Value same = parse_latest_release(R"({"tag_name":"v1.4.4"})", "1.4.4");
    CHECK(same["kind"] == Value("upToDate"));
    CHECK(same["currentVersion"] == Value("1.4.4"));
    const Value older = parse_latest_release(R"({"tag_name":"v1.4.3"})", "1.4.4");
    CHECK(older["kind"] == Value("upToDate"));
}

TEST_CASE("app update handles unicode whitespace and non-string tag names") {
    const Value trimmed = parse_latest_release(
        R"({"tag_name":"\u3000v2.0.0\u00a0","assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]})",
        "1.0.0");
    CHECK(trimmed["kind"] == Value("available"));
    CHECK(trimmed["version"] == Value("2.0.0"));
    const Value non_string = parse_latest_release(
        R"({"tag_name":123,"assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]})",
        "1.0.0");
    CHECK(non_string["kind"] == Value("available"));
    CHECK(non_string["version"] == Value("123"));
    const Value missing_notes =
        parse_latest_release(R"({"tag_name":"v2.0.0","assets":[{"name":"a.apk","browser_download_url":"u"}]})",
                             "1.0.0");
    CHECK(missing_notes["releaseNotes"] == Value(""));
    CHECK(missing_notes["fileName"] == Value("a.apk"));
}

TEST_CASE("app update distinguishes rate limit from a plain 403") {
    CHECK(status_message(403, "API rate limit exceeded")["kind"] == Value("rateLimited"));
    const Value forbidden = status_message(403, "forbidden");
    CHECK(forbidden["kind"] == Value("forbidden"));
    CHECK(forbidden["status"] == Value(403));
}

TEST_CASE("app update keeps other status codes") {
    CHECK(status_message(404, "")["kind"] == Value("notFound"));
    CHECK(status_message(500, "")["kind"] == Value("serverError"));
    CHECK(status_message(502, "")["kind"] == Value("serverError"));
    CHECK(status_message(600, "")["kind"] == Value("serverError"));
    CHECK(status_message(418, "")["kind"] == Value("unexpectedStatus"));
    CHECK(status_message(418, "")["status"] == Value(418));
    CHECK(status_message(499, "")["kind"] == Value("unexpectedStatus"));
}

TEST_CASE("app update dispatches operations") {
    const Value parsed = *handle_operation(parse_or_fail(
        R"({"op":"parseLatestRelease","payload":"{\"tag_name\":\"v2.0.0\",\"assets\":[{\"name\":\"a.apk\",\"browser_download_url\":\"https://x/a.apk\"}]}","currentVersion":"1.0.0"})"));
    CHECK(parsed["kind"] == Value("available"));
    const Value newer = *handle_operation(parse_or_fail(
        R"({"op":"isNewerVersion","remote":"1.2","current":"1.1"})"));
    CHECK(newer["value"] == Value(true));
    const Value status = *handle_operation(parse_or_fail(
        R"({"op":"statusMessage","status":404,"body":""})"));
    CHECK(status["kind"] == Value("notFound"));
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"statusMessage","status":404})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"isNewerVersion","remote":1,"current":"1"})")).has_value());
}

TEST_CASE("app update ffi round trip") {
    CHECK(diting_app_update_core_abi_version() == 1);
    const std::string request =
        R"({"op":"isNewerVersion","remote":"1.2","current":"1.1"})";
    size_t out_len = 0;
    uint8_t* pointer = diting_app_update_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DUP1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["value"] == Value(true));
    diting_app_update_core_free(pointer, out_len);
    uint8_t* empty = diting_app_update_core_alloc(0);
    CHECK(empty == nullptr);
    size_t bad_len = 99;
    CHECK(diting_app_update_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
