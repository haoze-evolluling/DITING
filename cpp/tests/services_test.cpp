#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/services/services.hpp"

using diting::json::Value;
using namespace diting::services;

extern "C" uint32_t diting_services_core_abi_version();
extern "C" uint8_t* diting_services_core_alloc(size_t);
extern "C" void diting_services_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_services_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

std::optional<std::string> call_raw(std::string_view request) {
    const auto* text = reinterpret_cast<const uint8_t*>(request.data());
    size_t out_len = 0;
    uint8_t* out = diting_services_core_call(text, request.size(), &out_len);
    if (out == nullptr || out_len == 0) {
        return std::nullopt;
    }
    std::string result(reinterpret_cast<const char*>(out), out_len);
    diting_services_core_free(out, out_len);
    return result;
}

}  // namespace

TEST_CASE("services catalog lists every category and service") {
    const auto answer = handle_operation(parse_or_fail(R"({"op":"services.catalog"})"));
    REQUIRE(answer.has_value());
    const auto* categories = diting::json::member(*answer, "categories");
    REQUIRE(categories != nullptr);
    REQUIRE(categories->is_array());
    CHECK(categories->size() == 5);
    CHECK((*categories)[0] == "social");
    const auto* services = diting::json::member(*answer, "services");
    REQUIRE(services != nullptr);
    REQUIRE(services->is_array());
    CHECK(services->size() >= 10);
    CHECK((*services)[0]["id"] == "facebook");
}

TEST_CASE("services expand emits host and wildcard rules in input order") {
    const auto answer = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["youtube"],"kind":"block"})"));
    REQUIRE(answer.has_value());
    CHECK((*answer)["kind"] == "block");
    CHECK((*answer)["count"] == 8);
    CHECK((*answer)["services"] == Value::array({"youtube"}));
    const auto& rules = (*answer)["rules"];
    REQUIRE(rules.is_array());
    REQUIRE(rules.size() == 8);
    CHECK(rules[0]["pattern"] == "youtube.com");
    CHECK(rules[1]["pattern"] == "*.youtube.com");
    CHECK(rules[0]["serviceId"] == "youtube");
    CHECK(rules[0]["serviceName"] == "YouTube");
    CHECK(rules[0]["kind"] == "block");
}

TEST_CASE("services expand deduplicates and reports unknown ids") {
    const auto answer = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["instagram"],"kind":"block"})"));
    REQUIRE(answer.has_value());
    CHECK((*answer)["count"] == 4);
    CHECK((*answer)["rules"][0]["pattern"] == "instagram.com");

    const auto unknown = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["youtube","nope","nope"],"kind":"block"})"));
    REQUIRE(unknown.has_value());
    CHECK((*unknown)["unknown"] == Value::array({"nope"}));
    CHECK((*unknown)["count"] == 8);
}

TEST_CASE("services expand honours allow kind and duplicate service ids") {
    const auto allow = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["steam"],"kind":"allow"})"));
    REQUIRE(allow.has_value());
    CHECK((*allow)["kind"] == "allow");
    CHECK((*allow)["rules"][0]["kind"] == "allow");

    const auto once = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["steam"],"kind":"block"})"));
    const auto twice = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":["steam","steam"],"kind":"block"})"));
    REQUIRE(once.has_value());
    REQUIRE(twice.has_value());
    CHECK((*twice)["count"] == (*once)["count"]);
    CHECK((*twice)["services"] == Value::array({"steam"}));
}

TEST_CASE("services expand handles empty and malformed selections") {
    const auto empty = handle_operation(parse_or_fail(R"({"op":"services.expand"})"));
    REQUIRE(empty.has_value());
    CHECK((*empty)["kind"] == "block");
    CHECK((*empty)["count"] == 0);
    CHECK((*empty)["services"] == Value::array());
    CHECK((*empty)["rules"] == Value::array());

    const auto filtered = handle_operation(parse_or_fail(
        R"({"op":"services.expand","serviceIds":[1,"youtube",null,true],"kind":7})"));
    REQUIRE(filtered.has_value());
    CHECK((*filtered)["kind"] == "block");
    CHECK((*filtered)["count"] == 8);
}

TEST_CASE("services rejects unknown operations and non-object requests") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":7})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"([])")).has_value());
}

TEST_CASE("services FFI publishes ABI and DSV1 payloads") {
    CHECK(diting_services_core_abi_version() == 1);
    const auto payload = call_raw(R"({"op":"services.expand","serviceIds":["youtube"]})");
    REQUIRE(payload.has_value());
    REQUIRE(payload->size() > 8);
    CHECK(payload->compare(0, 4, "DSV1") == 0);
    CHECK(static_cast<uint8_t>((*payload)[4]) == 1);
    CHECK(static_cast<uint8_t>((*payload)[5]) == 0);
    CHECK(static_cast<uint8_t>((*payload)[6]) == 0);
    CHECK(static_cast<uint8_t>((*payload)[7]) == 0);
    auto body = diting::json::parse(std::string_view(payload->data() + 8, payload->size() - 8));
    REQUIRE(body.has_value());
    CHECK((*body)["count"] == 8);

    CHECK(!call_raw("").has_value());
    CHECK(!call_raw("not json").has_value());
    CHECK(!call_raw(R"({"op":"nope"})").has_value());
    CHECK(diting_services_core_call(nullptr, 0, nullptr) == nullptr);
    size_t out_len = 0x1234;
    CHECK(diting_services_core_call(nullptr, 0, &out_len) == nullptr);
    CHECK(out_len == 0);
    CHECK(diting_services_core_alloc(0) == nullptr);
    diting_services_core_free(nullptr, 0);
}
