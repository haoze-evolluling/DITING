#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/recognition/recognition.hpp"

using diting::json::Value;
using namespace diting::recognition;

extern "C" uint32_t diting_recognition_core_abi_version();
extern "C" uint8_t* diting_recognition_core_alloc(size_t);
extern "C" void diting_recognition_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_recognition_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("recognition valid document trims and preserves order") {
    const Value answer = parse_members(
        R"({"version":2,"sponsors":[{"name":" a ","avatarFileName":" a_avatar.jpg "},{"name":"b"}]})");
    CHECK(answer["ok"] == Value(true));
    CHECK(answer["version"] == Value(2));
    CHECK(answer["sponsors"][0]["name"] == Value("a"));
    CHECK(answer["sponsors"][0]["avatarFileName"] == Value("a_avatar.jpg"));
    CHECK(answer["sponsors"][0]["count"] == Value(1));
    CHECK(answer["sponsors"][1]["avatarFileName"].is_null());
    CHECK(answer["sponsors"][1]["count"] == Value(1));
    CHECK(answer["sponsors"][1]["frame"].is_null());
}

TEST_CASE("recognition avatar frame passes through and is checked") {
    const Value answer =
        parse_members(R"({"version":7,"sponsors":[{"name":"healer","frame":" rainbow "}]})");
    CHECK(answer["ok"] == Value(true));
    CHECK(answer["sponsors"][0]["frame"] == Value("rainbow"));
    for (const char* raw : {
             R"({"version":1,"sponsors":[{"name":"a","frame":"Rouge"}]})",
             R"({"version":1,"sponsors":[{"name":"a","frame":1}]})",
         }) {
        CHECK(parse_members(raw)["ok"] == Value(false));
    }
}

TEST_CASE("recognition sponsor count passes through") {
    const Value answer =
        parse_members(R"({"version":3,"sponsors":[{"name":"healer","count":4}]})");
    CHECK(answer["ok"] == Value(true));
    CHECK(answer["sponsors"][0]["count"] == Value(4));
}

TEST_CASE("recognition invalid sponsor count rejects the document") {
    for (const char* raw : {
             R"({"version":1,"sponsors":[{"name":"a","count":0}]})",
             R"({"version":1,"sponsors":[{"name":"a","count":-1}]})",
             R"({"version":1,"sponsors":[{"name":"a","count":1.5}]})",
             R"({"version":1,"sponsors":[{"name":"a","count":"2"}]})",
             R"({"version":1,"sponsors":[{"name":"a","count":10000}]})",
             R"({"version":1,"sponsors":[{"name":"a","count":true}]})",
         }) {
        CHECK(parse_members(raw)["ok"] == Value(false));
    }
}

TEST_CASE("recognition root version and arrays are required") {
    for (const char* raw : {
             "not json",
             "[]",
             R"({"sponsors":[]})",
             R"({"version":"1","sponsors":[]})",
             R"({"version":1,"sponsors":{}})",
         }) {
        CHECK(parse_members(raw)["ok"] == Value(false));
    }
}

TEST_CASE("recognition bad entries reject the whole document") {
    for (const char* raw : {
             R"({"version":1,"sponsors":[{}]})",
             R"({"version":1,"sponsors":[{"name":"  "}]})",
             R"({"version":1,"sponsors":[{"name":"a"},{"name":" a "}]})",
             R"({"version":1,"sponsors":[{"name":"a","avatarFileName":1}]})",
             R"({"version":1,"sponsors":[{"name":"a","avatarFileName":"A.png"}]})",
             R"({"version":1,"sponsors":[{"name":"a","avatarFileName":"x_avatar.jpg"},{"name":"b","avatarFileName":" x_avatar.jpg "}]})",
             R"({"version":1,"sponsors":[{"name":"a"},1]})",
         }) {
        CHECK(parse_members(raw)["ok"] == Value(false));
    }
}

TEST_CASE("recognition avatar name pattern matches the dart regex") {
    CHECK(is_avatar_file_name("a_avatar.jpg"));
    CHECK(is_avatar_file_name("a_1_avatar.jpg"));
    CHECK(!is_avatar_file_name("_avatar.jpg"));
    CHECK(!is_avatar_file_name("A_avatar.jpg"));
    CHECK(!is_avatar_file_name("a_avatar.JPG"));
    CHECK(!is_avatar_file_name("a.png"));
    CHECK(!is_avatar_file_name("a_avatar.jpg.tmp"));
}

TEST_CASE("recognition plan limits and keys match the legacy cache") {
    const Value value = plan();
    CHECK(value["container"] == Value("recognition_members"));
    CHECK(value["configKey"] == Value("config_json"));
    CHECK(value["savedAtKey"] == Value("saved_at_ms"));
    CHECK(value["etagKey"] == Value("etag"));
    CHECK(value["maxConfigBytes"] == Value(256 * 1024));
    CHECK(value["maxAvatarBytes"] == Value(1024 * 1024));
    CHECK(value["refreshAttempts"] == Value(3));
    CHECK(value["avatarAttempts"] == Value(3));
}

TEST_CASE("recognition reports explicit validation errors") {
    const Value missing_array = parse_members(R"({"version":1,"sponsors":null})");
    CHECK(missing_array["error"] == Value("名单配置缺少 sponsors 数组"));
    const Value duplicate = parse_members(R"({"version":1,"sponsors":[{"name":"a"},{"name":"a"}]})");
    CHECK(duplicate["error"] == Value("sponsors 中存在重复成员：a"));
    const Value bad_avatar = parse_members(
        R"({"version":1,"sponsors":[{"name":"a","avatarFileName":"A.png"}]})");
    CHECK(bad_avatar["error"] == Value("sponsors 中 a 的头像文件名无效：A.png"));
    const Value bad_frame =
        parse_members(R"({"version":1,"sponsors":[{"name":"a","frame":"gold"}]})");
    CHECK(bad_frame["error"] == Value("sponsors 中 a 的头像框无效：gold"));
    const Value bad_count =
        parse_members(R"({"version":1,"sponsors":[{"name":"a","count":0}]})");
    CHECK(bad_count["error"] == Value("sponsors 中 a 的赞助次数无效"));
    const Value not_json = parse_members("not json");
    CHECK(not_json["error"].get<std::string>().starts_with("名单配置不是合法 JSON："));
    const Value trailing = parse_members(R"({"version":1,"sponsors":[]} trailing)");
    CHECK(trailing["error"] ==
          Value("名单配置不是合法 JSON：trailing characters at line 1 column 29"));
}

TEST_CASE("recognition trims unicode whitespace in names") {
    const Value answer =
        parse_members("{\"version\":1,\"sponsors\":[{\"name\":\"\\u3000a\\u00a0\"}]}");
    CHECK(answer["ok"] == Value(true));
    CHECK(answer["sponsors"][0]["name"] == Value("a"));
}

TEST_CASE("recognition dispatches operations") {
    CHECK(handle_operation(parse_or_fail(R"({"op":"plan"})")).has_value());
    const Value parsed =
        *handle_operation(parse_or_fail(R"({"op":"parse","raw":"{\"version\":1,\"sponsors\":[]}"})"));
    CHECK(parsed["ok"] == Value(true));
    CHECK((*handle_operation(parse_or_fail(R"({"op":"avatarAccepted","size":1})")))["value"] ==
          Value(true));
    CHECK((*handle_operation(parse_or_fail(R"({"op":"avatarAccepted","size":0})")))["value"] ==
          Value(false));
    CHECK((*handle_operation(parse_or_fail(
               R"({"op":"avatarAccepted","size":1048577})")))["value"] == Value(false));
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"parse","raw":1})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"avatarAccepted","size":1.5})")).has_value());
}

TEST_CASE("recognition ffi round trip") {
    CHECK(diting_recognition_core_abi_version() == 1);
    const std::string request =
        R"({"op":"parse","raw":"{\"version\":1,\"sponsors\":[{\"name\":\"a\"}]}"})";
    size_t out_len = 0;
    uint8_t* pointer = diting_recognition_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DRM1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["ok"] == Value(true));
    diting_recognition_core_free(pointer, out_len);
    CHECK(diting_recognition_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_recognition_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
