#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/outbound_proxy/outbound_proxy.hpp"

using diting::json::Value;
using namespace diting::outbound_proxy;

extern "C" uint32_t diting_outbound_proxy_core_abi_version();
extern "C" uint8_t* diting_outbound_proxy_core_alloc(size_t);
extern "C" void diting_outbound_proxy_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_outbound_proxy_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

AppConfig sample_config() {
    AppConfig config;
    config.enabled = true;
    config.protocol = "socks5";
    config.host = "127.0.0.1";
    config.port = 7890;
    config.proxy_app_package = "com.proxy";
    config.scope = "all";
    return config;
}

}  // namespace

TEST_CASE("outbound proxy validation follows the legacy order") {
    AppConfig value = sample_config();
    value.host = "bad";
    value.port = 0;
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "host");
    value.host = "127.0.0.1";
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "port");
    value.port = 7890;
    value.proxy_app_package = " ";
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "proxyAppRequired");
}

TEST_CASE("outbound proxy self and installed package checks are distinct") {
    AppConfig value = sample_config();
    CHECK(value.validation_error("com.proxy", std::nullopt) == "proxyAppSelf");
    CHECK(value.validation_error(std::nullopt, std::vector<std::string>{"com.other"}) ==
          "proxyAppMissing");
    CHECK(!value.validation_error(std::nullopt, std::nullopt).has_value());
    value.proxy_app_package = "com.gone";
    CHECK(value.validation_error(std::nullopt, std::vector<std::string>{"com.proxy"}) ==
          "proxyAppMissing");
}

TEST_CASE("outbound proxy credentials are limited in utf8 bytes") {
    AppConfig value = sample_config();
    value.username = std::string(255, 'u');
    CHECK(!value.validation_error(std::nullopt, std::nullopt).has_value());
    value.username = std::string(256, 'u');
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "credentials");
    value.username.clear();
    for (int index = 0; index < 86; ++index) {
        value.username.append("\xE4\xB8\xAD");
    }
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "credentials");
    value.username.clear();
    value.password = std::string(255, 'p');
    CHECK(!value.validation_error(std::nullopt, std::nullopt).has_value());
}

TEST_CASE("outbound proxy per app scope needs one target after filtering") {
    AppConfig value = sample_config();
    value.scope = "apps";
    value.target_packages = {"com.proxy", ""};
    CHECK(value.validation_error(std::nullopt, std::nullopt) == "targets");
    value.target_packages.push_back("com.a");
    CHECK(!value.validation_error(std::nullopt, std::nullopt).has_value());
    CHECK(value.effective_targets() == std::vector<std::string>{"com.a"});
}

TEST_CASE("outbound proxy engine json matches the legacy shape") {
    AppConfig value = sample_config();
    value.enabled = false;
    value.proxy_app_package.clear();
    CHECK(value.engine_json() ==
          "{\"enabled\":false,\"protocol\":\"socks5\",\"host\":\"127.0.0.1\","
          "\"port\":7890,\"username\":\"\",\"password\":\"\"}");
}

TEST_CASE("outbound proxy per app engine json sorts and drops the proxy app") {
    AppConfig value = sample_config();
    value.scope = "apps";
    value.target_packages = {"com.b", "com.proxy", "com.a", "com.a"};
    const std::string json = value.engine_json();
    CHECK(json.ends_with(",\"scope\":\"apps\",\"packages\":[\"com.a\",\"com.b\"]}"));
    value.target_packages = {"com.\"x\"", "com.\\y"};
    const std::string escaped = value.engine_json();
    CHECK(escaped.ends_with("\"packages\":[\"com.\\\"x\\\"\",\"com.\\\\y\"]}"));
}

TEST_CASE("outbound proxy protocol scope and targets normalize like the bridge") {
    CHECK(protocol_or_default(" SOCKS5 ") == "socks5");
    CHECK(protocol_or_default("HTTP") == "http");
    CHECK(protocol_or_default("quic") == "socks5");
    CHECK(scope_or_default(" APPS ") == "apps");
    CHECK(scope_or_default("weird") == "all");
    CHECK(filter_targets("a\n\n a\nb\n") == "a\n a\nb");
    CHECK(protocol_or_default("\xE3\x80\x80http\xE3\x80\x80") == "http");
    CHECK(scope_or_default("\xC2\xA0" "APPS" "\xC2\xA0") == "apps");
    CHECK(protocol_or_default("SOC\xE2\x84\xAA" "5") == "socks5");
    CHECK(protocol_or_default("\xEF\xBC\xA8\xEF\xBC\xB4\xEF\xBC\xB4\xEF\xBC\xB0") == "socks5");
}

TEST_CASE("outbound proxy target filtering keeps original lines and unicode whitespace") {
    CHECK(filter_targets("") == "");
    CHECK(filter_targets("\n \n\t\n") == "");
    CHECK(filter_targets("com.a\r\ncom.b\r\n") == "com.a\r\ncom.b\r");
    CHECK(filter_targets("com.a\ncom.a\ncom.a ") == "com.a\ncom.a ");
    CHECK(filter_targets("\xE3\x80\x80\ncom.a\n\xC2\xA0\ncom.b") == "com.a\ncom.b");
    CHECK(filter_targets("a\nb") == "a\nb");
}

TEST_CASE("outbound proxy packages and uids rewrite only per app documents") {
    const std::string json =
        R"({"enabled":true,"scope":"apps","packages":["com.a","com.b"]})";
    CHECK(packages_of(json) == std::optional<std::string>("com.a\ncom.b"));
    const auto rewritten = apply_uids(json, "10001,10002,10001,0");
    REQUIRE(rewritten.has_value());
    CHECK(rewritten->contains("\"uids\":[10001,10002]"));
    CHECK(!rewritten->contains("\"packages\""));
    CHECK(*rewritten == R"({"enabled":true,"scope":"apps","uids":[10001,10002]})");

    CHECK(!packages_of(R"({"enabled":true})").has_value());
    CHECK(!apply_uids(R"({"enabled":true})", "1").has_value());
    CHECK(!apply_uids("not json", "1").has_value());
    const auto empty = apply_uids(R"({"enabled":true,"packages":[]})", "");
    REQUIRE(empty.has_value());
    CHECK(empty->contains("\"uids\":[]"));
    CHECK(*empty == R"({"enabled":true,"uids":[]})");
}

TEST_CASE("outbound proxy packages stringify non string elements") {
    CHECK(packages_of(R"({"packages":[null,"a",123,true,1.5,[1,"x"],{"b":2,"a":1}]})") ==
          std::optional<std::string>("\na\n123\ntrue\n1.5\n[1,\"x\"]\n{\"a\":1,\"b\":2}"));
    CHECK(!packages_of("[]").has_value());
    CHECK(!packages_of(R"({"packages":"com.a"})").has_value());
    CHECK(!packages_of("{").has_value());
    CHECK(packages_of(R"({"packages":[]})") == std::optional<std::string>(""));
}

TEST_CASE("outbound proxy uids parsing trims signs and rejects overflow") {
    const std::string json = R"({"enabled":true,"packages":["com.a"]})";
    const auto uids = apply_uids(
        json,
        " +5 , 001, -1, -0, 9223372036854775807, 9223372036854775808, 1.0, 1_000, , 5");
    REQUIRE(uids.has_value());
    CHECK(*uids == R"({"enabled":true,"uids":[5,1,9223372036854775807]})");
    const auto negative = apply_uids(json, "-9223372036854775808,-9223372036854775809");
    REQUIRE(negative.has_value());
    CHECK(*negative == R"({"enabled":true,"uids":[]})");
    const auto unicode = apply_uids(json, "\xE3\x80\x80" "12" "\xE3\x80\x80");
    REQUIRE(unicode.has_value());
    CHECK(*unicode == R"({"enabled":true,"uids":[12]})");
    CHECK(!apply_uids("[]", "1").has_value());
    CHECK(!apply_uids(R"({"packages":{}})", "1").has_value());
}

TEST_CASE("outbound proxy dart map defaults are the legacy form defaults") {
    const auto parsed = AppConfig::from_value(parse_or_fail("{}"));
    REQUIRE(parsed.has_value());
    CHECK(parsed->protocol == "socks5");
    CHECK(parsed->host == "127.0.0.1");
    CHECK(parsed->port == 7890);
    CHECK(parsed->scope == "all");
    CHECK(parsed->target_packages.empty());
    CHECK(!parsed->enabled);
    CHECK(parsed->username.empty());
    CHECK(parsed->password.empty());
    CHECK(parsed->proxy_app_package.empty());
}

TEST_CASE("outbound proxy config parsing falls back on wrong field types") {
    const auto parsed = AppConfig::from_value(parse_or_fail(
        R"({"enabled":"yes","protocol":7,"host":null,"port":"7890","username":1,)"
        R"("password":[],"proxyAppPackage":{},"scope":false,)"
        R"("targetPackages":["com.a",2,null,"com.b"]})"));
    REQUIRE(parsed.has_value());
    CHECK(!parsed->enabled);
    CHECK(parsed->protocol == "socks5");
    CHECK(parsed->host == "127.0.0.1");
    CHECK(parsed->port == 7890);
    CHECK(parsed->username.empty());
    CHECK(parsed->password.empty());
    CHECK(parsed->proxy_app_package.empty());
    CHECK(parsed->scope == "all");
    CHECK(parsed->target_packages == std::vector<std::string>{"com.a", "com.b"});

    const auto fractional = AppConfig::from_value(parse_or_fail(R"({"port":7890.5})"));
    REQUIRE(fractional.has_value());
    CHECK(fractional->port == 7890);
    const auto huge = AppConfig::from_value(parse_or_fail(R"({"port":9223372036854775808})"));
    REQUIRE(huge.has_value());
    CHECK(huge->port == 7890);
    const auto wrong_array =
        AppConfig::from_value(parse_or_fail(R"({"targetPackages":"com.a"})"));
    REQUIRE(wrong_array.has_value());
    CHECK(wrong_array->target_packages.empty());
    CHECK(!AppConfig::from_value(parse_or_fail("[]")).has_value());
    CHECK(!AppConfig::from_value(parse_or_fail("null")).has_value());
}

TEST_CASE("outbound proxy normalize host accepts only loopback forms") {
    CHECK(normalize_host("127.0.0.1") == std::optional<std::string>("127.0.0.1"));
    CHECK(normalize_host(" 127.0.0.2\t") == std::optional<std::string>("127.0.0.2"));
    CHECK(normalize_host("127.255.255.255") == std::optional<std::string>("127.255.255.255"));
    CHECK(normalize_host("::1") == std::optional<std::string>("::1"));
    CHECK(normalize_host(" 0:0:0:0:0:0:0:1 ") == std::optional<std::string>("::1"));
    CHECK(normalize_host("::ffff:127.0.0.1") == std::optional<std::string>("127.0.0.1"));
    CHECK(normalize_host("0:0:0:0:0:ffff:7f00:1") == std::optional<std::string>("127.0.0.1"));
    CHECK(normalize_host("::FFFF:127.1.2.3") == std::optional<std::string>("127.1.2.3"));
    CHECK(!normalize_host("").has_value());
    CHECK(!normalize_host("localhost").has_value());
    CHECK(!normalize_host("126.0.0.1").has_value());
    CHECK(!normalize_host("0.0.0.0").has_value());
    CHECK(!normalize_host("127.0.0.01").has_value());
    CHECK(!normalize_host("127.0.0").has_value());
    CHECK(!normalize_host("127.0.0.1:7890").has_value());
    CHECK(!normalize_host("::").has_value());
    CHECK(!normalize_host("::2").has_value());
    CHECK(!normalize_host("::ffff:126.0.0.1").has_value());
    CHECK(!normalize_host("::ffff:127.0.0.01").has_value());
    CHECK(!normalize_host("::127.0.0.1").has_value());
    CHECK(!normalize_host("1::2::3").has_value());
    CHECK(!normalize_host(":::").has_value());
    CHECK(!normalize_host("fe80::1%1").has_value());
}

TEST_CASE("outbound proxy operations are dispatched") {
    const Value config = parse_or_fail(R"({
        "enabled": true,
        "protocol": "socks5",
        "host": "127.0.0.1",
        "port": 7890,
        "proxyAppPackage": "com.proxy",
        "scope": "apps",
        "targetPackages": ["com.a", "com.proxy"]
    })");
    const auto validate = handle_operation(parse_or_fail(R"({"op":"validate"})"));
    CHECK(!validate.has_value());
    const Value validate_request = {{"op", "validate"}, {"config", config}};
    const auto validated = handle_operation(validate_request);
    REQUIRE(validated.has_value());
    CHECK((*validated)["code"].is_null());

    const Value engine_request = {{"op", "engineJson"}, {"config", config}};
    const auto engine = handle_operation(engine_request);
    REQUIRE(engine.has_value());
    CHECK((*engine)["json"].get<std::string>().contains("\"packages\":[\"com.a\"]"));

    const Value targets_request = {{"op", "effectiveTargets"}, {"config", config}};
    const auto targets = handle_operation(targets_request);
    REQUIRE(targets.has_value());
    CHECK((*targets)["values"] == parse_or_fail(R"(["com.a"])"));

    const auto protocol = handle_operation(parse_or_fail(R"({"op":"normalizeProtocol","value":"HTTP"})"));
    REQUIRE(protocol.has_value());
    CHECK((*protocol)["value"] == "http");
    const auto scope = handle_operation(parse_or_fail(R"({"op":"normalizeScope","value":"APPS"})"));
    REQUIRE(scope.has_value());
    CHECK((*scope)["value"] == "apps");
    const auto missing = handle_operation(parse_or_fail(R"({"op":"normalizeProtocol"})"));
    REQUIRE(missing.has_value());
    CHECK((*missing)["value"] == "socks5");
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":1})")).has_value());
    CHECK(!handle_operation(parse_or_fail("{}")).has_value());
}

TEST_CASE("outbound proxy validate operation passes self and installed packages") {
    const Value base = parse_or_fail(R"({
        "enabled": true,
        "host": "::1",
        "port": 1080,
        "proxyAppPackage": "com.proxy",
        "scope": "apps",
        "targetPackages": ["com.a"]
    })");
    Value request = {{"op", "validate"}, {"config", base}, {"selfPackage", "com.proxy"}};
    auto answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK((*answer)["code"] == "proxyAppSelf");

    request["selfPackage"] = 7;
    request["installedPackages"] = parse_or_fail(R"(["com.other", 3])");
    answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK((*answer)["code"] == "proxyAppMissing");

    request["installedPackages"] = parse_or_fail(R"(["com.proxy", 3])");
    answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK((*answer)["code"].is_null());

    request["installedPackages"] = "com.proxy";
    answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK((*answer)["code"].is_null());

    request["config"]["host"] = "10.0.0.1";
    answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK((*answer)["code"] == "host");
    request["config"] = parse_or_fail("[]");
    CHECK(!handle_operation(request).has_value());
}

TEST_CASE("outbound proxy c abi exports version alloc free and call") {
    CHECK(diting_outbound_proxy_core_abi_version() == 1);
    CHECK(diting_outbound_proxy_core_alloc(0) == nullptr);
    uint8_t* buffer = diting_outbound_proxy_core_alloc(16);
    REQUIRE(buffer != nullptr);
    for (size_t index = 0; index < 16; ++index) {
        CHECK(buffer[index] == 0);
    }
    diting_outbound_proxy_core_free(buffer, 16);
    diting_outbound_proxy_core_free(nullptr, 16);

    const std::string request = R"({"op":"normalizeProtocol","value":" HTTP "})";
    size_t out_len = 0;
    uint8_t* response = diting_outbound_proxy_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(response != nullptr);
    REQUIRE(out_len == 8 + std::string(R"({"value":"http"})").size());
    CHECK(std::string_view(reinterpret_cast<const char*>(response), 4) == "DOP1");
    CHECK(response[4] == 1);
    CHECK(response[5] == 0);
    CHECK(response[6] == 0);
    CHECK(response[7] == 0);
    CHECK(std::string_view(reinterpret_cast<const char*>(response) + 8, out_len - 8) ==
          R"({"value":"http"})");
    diting_outbound_proxy_core_free(response, out_len);

    size_t malformed_len = 42;
    CHECK(diting_outbound_proxy_core_call(reinterpret_cast<const uint8_t*>("{"), 1,
                                          &malformed_len) == nullptr);
    CHECK(malformed_len == 0);
    size_t empty_len = 42;
    CHECK(diting_outbound_proxy_core_call(nullptr, 0, &empty_len) == nullptr);
    CHECK(empty_len == 0);
    size_t bom_len = 42;
    const std::string bom = "\xef\xbb\xbf" R"({"op":"normalizeProtocol","value":"HTTP"})";
    CHECK(diting_outbound_proxy_core_call(reinterpret_cast<const uint8_t*>(bom.data()),
                                          bom.size(), &bom_len) == nullptr);
    CHECK(bom_len == 0);
    size_t unknown_len = 42;
    const std::string unknown = R"({"op":"nope"})";
    CHECK(diting_outbound_proxy_core_call(reinterpret_cast<const uint8_t*>(unknown.data()),
                                          unknown.size(), &unknown_len) == nullptr);
    CHECK(unknown_len == 0);
    const std::string valid = R"({"op":"normalizeScope","value":"APPS"})";
    CHECK(diting_outbound_proxy_core_call(reinterpret_cast<const uint8_t*>(valid.data()),
                                          valid.size(), nullptr) == nullptr);
}
