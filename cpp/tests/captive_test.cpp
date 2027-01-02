#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/captive/captive.hpp"

using diting::json::Value;
using namespace diting::captive;

extern "C" uint32_t diting_captive_core_abi_version();
extern "C" uint8_t* diting_captive_core_alloc(size_t);
extern "C" void diting_captive_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_captive_core_call(const uint8_t*, size_t, size_t*);

namespace {

Probe make_probe(uint16_t status, std::optional<std::string> redirect,
                 std::optional<bool> body_ok) {
    Probe probe;
    probe.status_code = status;
    probe.redirect_url = std::move(redirect);
    probe.body_matches_expected = body_ok;
    return probe;
}

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("captive clean 204 is open") {
    const PortalVerdict verdict = evaluate(make_probe(204, std::nullopt, true));
    CHECK(verdict.state == PortalState::Open);
    CHECK(!verdict.suspend_blocking);
    CHECK(!verdict.portal_url.has_value());
}

TEST_CASE("captive redirect is portal") {
    const PortalVerdict verdict =
        evaluate(make_probe(302, std::string("http://wifi.portal/login"), std::nullopt));
    CHECK(verdict.state == PortalState::Portal);
    CHECK(verdict.suspend_blocking);
    CHECK(verdict.portal_url == std::optional<std::string>("http://wifi.portal/login"));
}

TEST_CASE("captive network auth required is portal") {
    const PortalVerdict verdict = evaluate(make_probe(511, std::nullopt, std::nullopt));
    CHECK(verdict.state == PortalState::Portal);
    CHECK(verdict.suspend_blocking);
}

TEST_CASE("captive wrong body on 204 is portal") {
    const PortalVerdict verdict = evaluate(make_probe(204, std::nullopt, false));
    CHECK(verdict.state == PortalState::Portal);
    CHECK(verdict.suspend_blocking);
}

TEST_CASE("captive missing status is unknown") {
    CHECK(evaluate(Probe{}).state == PortalState::Unknown);
}

TEST_CASE("captive portal url requires an http scheme") {
    CHECK(parse_portal_url("http://portal").has_value());
    CHECK(parse_portal_url("https://portal.example/login").has_value());
    CHECK(parse_portal_url("HTTP://PORTAL").has_value());
    CHECK(!parse_portal_url("portal.example").has_value());
    CHECK(!parse_portal_url("javascript:alert(1)").has_value());
    CHECK(!parse_portal_url("   ").has_value());
    CHECK(!parse_portal_url("http://a b").has_value());
    CHECK(!parse_portal_url("http://").has_value());
    CHECK(parse_portal_url("  http://portal  ") == std::optional<std::string>("http://portal"));
}

TEST_CASE("captive gate suspends on portal or capability") {
    const PortalVerdict open = evaluate(make_probe(204, std::nullopt, true));
    CHECK(!gate(true, false, open).suspend_blocking);
    CHECK(gate(false, true, open).suspend_blocking);
    const PortalVerdict portal =
        evaluate(make_probe(302, std::string("http://p"), std::nullopt));
    CHECK(gate(true, false, portal).suspend_blocking);
    CHECK(gate(true, false, portal).portal_url == std::optional<std::string>("http://p"));
    CHECK(gate(false, false, open).reason == "validated_open");
    CHECK(gate(false, false, PortalVerdict{}).reason == "unknown");
}

TEST_CASE("captive state strings are stable") {
    CHECK(std::string(portal_state_name(PortalState::Open)) == "open");
    CHECK(std::string(portal_state_name(PortalState::Portal)) == "portal");
    CHECK(std::string(portal_state_name(PortalState::Unknown)) == "unknown");
}

TEST_CASE("captive rejects unknown operations") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"probe":{"statusCode":204}})")).has_value());
}

TEST_CASE("captive evaluates a redirect portal") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","probe":{"statusCode":302,"redirectUrl":"http://portal/login"}})"));
    CHECK(answer["state"] == Value("portal"));
    CHECK(answer["suspendBlocking"] == Value(true));
    CHECK(answer["portalUrl"] == Value("http://portal/login"));
}

TEST_CASE("captive decodes nested and top level probes with truncation") {
    const Value top = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","statusCode":204,"bodyMatchesExpected":true})"));
    CHECK(top["state"] == Value("open"));
    CHECK(top["portalUrl"].is_null());
    const Value unknown = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","probe":{"statusCode":200,"redirectUrl":" http://p "}})"));
    CHECK(unknown["state"] == Value("unknown"));
    CHECK(unknown["portalUrl"] == Value("http://p"));
    const Value wrapped = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","probe":{"statusCode":65540}})"));
    CHECK(wrapped["state"] == Value("unknown"));
    const Value non_object = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","probe":null})"));
    CHECK(non_object["state"] == Value("unknown"));
    const Value bad_redirect = *handle_operation(parse_or_fail(
        R"({"op":"captive.evaluate","probe":{"statusCode":302,"redirectUrl":"javascript:x"}})"));
    CHECK(bad_redirect["state"] == Value("portal"));
    CHECK(bad_redirect["portalUrl"].is_null());
}

TEST_CASE("captive ffi round trip") {
    CHECK(diting_captive_core_abi_version() == 1);
    const std::string request =
        R"({"op":"captive.evaluate","probe":{"statusCode":204,"bodyMatchesExpected":true}})";
    size_t out_len = 0;
    uint8_t* pointer = diting_captive_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DCP1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["state"] == Value("open"));
    diting_captive_core_free(pointer, out_len);
    CHECK(diting_captive_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_captive_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
