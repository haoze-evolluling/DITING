#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>

#include "common/ffi_abi.hpp"
#include "common/handle_registry.hpp"
#include "common/json.hpp"
#include "common/unicode.hpp"

using diting::json::Value;

namespace {

Value parse_or_fail(const std::string& text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("unicode trim and split match rust semantics") {
    CHECK(diting::unicode::trim("  \t\n text \r\n ") == "text");
    CHECK(diting::unicode::trim("\u3000\u00a0").empty());
    const auto parts = diting::unicode::split_whitespace("  a\tb\n c  ");
    REQUIRE(parts.size() == 3);
    CHECK(parts[0] == "a");
    CHECK(parts[1] == "b");
    CHECK(parts[2] == "c");
    CHECK(diting::unicode::split_whitespace("   ").empty());
}

TEST_CASE("unicode case mapping follows rust") {
    CHECK(diting::unicode::to_lower("HeLLo") == "hello");
    CHECK(diting::unicode::to_upper("HeLLo") == "HELLO");
    CHECK(diting::unicode::to_lower("\u0130") == "i\u0307");
    CHECK(diting::unicode::to_upper("\u00df") == "SS");
    CHECK(diting::unicode::ascii_lower("AbC1") == "abc1");
    CHECK(diting::unicode::ascii_upper("AbC1") == "ABC1");
}

TEST_CASE("unicode utf8 validation and decoding") {
    CHECK(diting::unicode::is_valid_utf8("hello"));
    CHECK(diting::unicode::is_valid_utf8("\xf0\x9f\x98\x80"));
    CHECK(!diting::unicode::is_valid_utf8("\xff"));
    CHECK(!diting::unicode::is_valid_utf8("\xc3"));
    std::string out;
    diting::unicode::append_utf8(out, 0x1F600);
    CHECK(out == "\xf0\x9f\x98\x80");
}

TEST_CASE("json dump matches serde_json ordering and escaping") {
    Value value{
        {"b", 1},
        {"a", "line\n\"quote\"\u0001"},
        {"c", Value::array({true, nullptr, 1.5})},
    };
    CHECK(diting::json::dump(value) ==
          R"({"a":"line\n\"quote\"\u0001","b":1,"c":[true,null,1.5]})");
    CHECK(diting::json::dump_pretty(Value{{"a", 1}}) == "{\n  \"a\": 1\n}");
    CHECK(diting::json::dump_pretty(Value::array()) == "[]");
    CHECK(diting::json::dump_pretty(Value::object()) == "{}");
}

TEST_CASE("json error message follows serde_json common formats") {
    CHECK(diting::json::error_message("{bad") ==
          "key must be a string at line 1 column 2");
    CHECK(diting::json::error_message(R"({"a":1} trailing)") ==
          "trailing characters at line 1 column 9");
    CHECK(diting::json::error_message("{") ==
          "EOF while parsing an object at line 1 column 1");
}

TEST_CASE("json parse rejects a leading utf8 bom like serde_json") {
    CHECK(!diting::json::parse("\xef\xbb\xbf{}").has_value());
    CHECK(diting::json::parse(" {} ").has_value());
    CHECK(diting::json::parse("{}").has_value());
}

TEST_CASE("json equality distinguishes integers and floats") {
    CHECK(diting::json::equal(parse_or_fail("1"), parse_or_fail("1")));
    CHECK(!diting::json::equal(parse_or_fail("1"), parse_or_fail("1.0")));
    CHECK(diting::json::equal(parse_or_fail("[1,2]"), parse_or_fail("[1,2]")));
    CHECK(!diting::json::equal(parse_or_fail("{\"a\":1}"), parse_or_fail("{\"a\":2}")));
}

TEST_CASE("json typed probes mirror serde_json") {
    const Value value = parse_or_fail(R"({"i":3,"f":1.5,"s":"x","b":true,"n":null,"big":9223372036854775808})");
    CHECK(diting::json::as_i64(diting::json::member(value, "i")) == 3);
    CHECK(!diting::json::as_i64(diting::json::member(value, "f")).has_value());
    CHECK(!diting::json::as_i64(diting::json::member(value, "s")).has_value());
    CHECK(!diting::json::as_i64(diting::json::member(value, "big")).has_value());
    CHECK(diting::json::as_f64(diting::json::member(value, "f")) == 1.5);
    CHECK(diting::json::as_f64(diting::json::member(value, "i")) == 3.0);
    CHECK(diting::json::as_bool(diting::json::member(value, "b")) == true);
    CHECK(!diting::json::as_bool(diting::json::member(value, "n")).has_value());
}

TEST_CASE("ffi payload header and allocation") {
    const char magic[4] = {'D', 'S', 'C', '2'};
    const std::string payload =
        diting::ffi::make_payload(magic, 1, Value{{"ok", true}});
    REQUIRE(payload.size() == 8 + std::string(R"({"ok":true})").size());
    CHECK(payload.substr(0, 4) == "DSC2");
    CHECK(static_cast<unsigned char>(payload[4]) == 1);
    CHECK(static_cast<unsigned char>(payload[5]) == 0);
    CHECK(payload.substr(8) == R"({"ok":true})");

    const uint8_t request[] = {'{', '}'};
    CHECK(diting::ffi::parse_request(request, 2).has_value());
    CHECK(!diting::ffi::parse_request(nullptr, 0).has_value());
    CHECK(!diting::ffi::parse_request(request, 0).has_value());

    uint8_t* buffer = diting::ffi::alloc_bytes(16);
    REQUIRE(buffer != nullptr);
    CHECK(buffer[0] == 0);
    diting::ffi::free_bytes(buffer, 16);
    CHECK(diting::ffi::alloc_bytes(0) == nullptr);
}

TEST_CASE("handle registry rejects reserved and freed handles") {
    diting::HandleRegistry<int> registry;
    const uint64_t handle = registry.insert(7);
    CHECK(handle == 1);
    CHECK(registry.get(handle) != nullptr);
    CHECK(*registry.get(handle) == 7);
    CHECK(!diting::handle_from_signed<int>(0).has_value());
    CHECK(!diting::handle_from_signed<int>(-3).has_value());
    CHECK(diting::handle_from_signed<int>(5).has_value());
    registry.free(handle);
    CHECK(registry.get(handle) == nullptr);
    const uint64_t next = registry.insert(9);
    CHECK(next == 2);
    CHECK(registry.size() == 1);
}
