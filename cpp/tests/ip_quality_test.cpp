#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/ip_quality/ip_quality.hpp"

using diting::json::Value;
using namespace diting::ip_quality;

extern "C" uint32_t diting_ip_quality_core_abi_version();
extern "C" uint8_t* diting_ip_quality_core_alloc(size_t);
extern "C" void diting_ip_quality_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_ip_quality_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

std::string field(const Value& row, const char* key) {
    const Value* value = diting::json::member(row, key);
    const auto text = diting::json::as_str(value);
    return text.has_value() ? std::string(*text) : std::string();
}

Value row_value(const char* status, const char* ip_type, const char* organization,
                const char* asn) {
    Value row = Value::object();
    row["status"] = status;
    row["ipType"] = ip_type;
    row["organization"] = organization;
    row["asn"] = asn;
    return row;
}

}  // namespace

TEST_CASE("ip quality reads plain and json probe bodies") {
    CHECK(parse_probe(" 9.9.9.9\n") == std::optional<std::string>("9.9.9.9"));
    CHECK(parse_probe(R"({"ip":"2001:4860:4860::8888"})") ==
          std::optional<std::string>("2001:4860:4860::8888"));
    CHECK(parse_probe(R"({ "ip" : " 1.2.3.4 " })") ==
          std::optional<std::string>("1.2.3.4"));
}

TEST_CASE("ip quality rejects html and malformed json probes") {
    for (const char* body : {
             "<html><body>captive portal</body></html>",
             "rate limited",
             R"({"address":"1.2.3.4"})",
             R"({"ip":1234})",
             R"({"ip":"not-an-ip"})",
             "{}",
             "",
             "1234567890123456789012345678901234567890123456",
             R"({"ip":"1.2.3.4"} trailing)",
         }) {
        CHECK(!parse_probe(body).has_value());
    }
}

TEST_CASE("ip quality ip-like matches the legacy gate") {
    CHECK(is_ip_like("1.2.3.4"));
    CHECK(is_ip_like("::1"));
    CHECK(is_ip_like("2001:db8::"));
    CHECK(!is_ip_like("localhost"));
    CHECK(!is_ip_like("[::1]"));
    CHECK(!is_ip_like("1.2.3.4 "));
    CHECK(!is_ip_like(""));
}

TEST_CASE("ip quality ip api success uses the legacy organization chain") {
    const Value row = source_result(
        Source::IpApi, 200,
        R"({"status":"success","as":"AS15169 Google LLC","isp":"Google"})");
    CHECK(field(row, "status") == "hit");
    CHECK(field(row, "ipType") == "hosting");
    CHECK(field(row, "organization") == "Google");
    CHECK(field(row, "asn") == "AS15169");
}

TEST_CASE("ip quality ip api failure keeps an empty message as detail") {
    const Value row = source_result(Source::IpApi, 200, R"({"status":"fail"})");
    CHECK(field(row, "status") == "failed");
    CHECK(field(row, "detail") == "");
    const Value non_object = source_result(Source::IpApi, 200, "[]");
    CHECK(field(non_object, "status") == "failed");
    CHECK(non_object["detail"].is_null());
}

TEST_CASE("ip quality ip who is prefixes the numeric asn") {
    const Value row = source_result(
        Source::IpWhoIs, 200,
        R"({"success":true,"connection":{"asn":15169,"isp":"Google LLC","domain":"google.com"}})");
    CHECK(field(row, "status") == "hit");
    CHECK(field(row, "organization") == "Google LLC");
    CHECK(field(row, "asn") == "AS15169");
    CHECK(field(row, "ipType") == "hosting");
    const Value failed = source_result(
        Source::IpWhoIs, 200, R"({"success":false,"message":"bad ip"})");
    CHECK(field(failed, "status") == "failed");
    CHECK(field(failed, "detail") == "bad ip");
}

TEST_CASE("ip quality ip info rate limit is not a failure") {
    const Value row = source_result(
        Source::IpInfo, 200, R"({"error":{"message":"rate limited"}})");
    CHECK(field(row, "status") == "rateLimited");
    CHECK(field(row, "detail") == "rate limited");
    const Value http = source_result(Source::IpInfo, 429, "irrelevant");
    CHECK(field(http, "status") == "rateLimited");
    CHECK(http["detail"].is_null());
    const Value non_object = source_result(Source::IpInfo, 200, R"({"error":"boom"})");
    CHECK(field(non_object, "status") == "rateLimited");
    CHECK(non_object["detail"].is_null());
}

TEST_CASE("ip quality ip info org is split into name and asn") {
    const Value row = source_result(Source::IpInfo, 200, R"({"org":"AS15169 Google LLC"})");
    CHECK(field(row, "organization") == "Google LLC");
    CHECK(field(row, "asn") == "AS15169");
}

TEST_CASE("ip quality http status and invalid json are decided here") {
    const Value row = source_result(Source::IpApi, 500, "oops");
    CHECK(field(row, "status") == "failed");
    CHECK(field(row, "detail") == "HTTP 500");
    const Value invalid = source_result(Source::IpApi, 200, "<html>");
    CHECK(field(invalid, "detail") == "invalidJson");
    const Value negative = source_result(Source::IpApi, -1, "");
    CHECK(field(negative, "detail") == "HTTP -1");
}

TEST_CASE("ip quality classifier prefers mobile then datacenter then business") {
    CHECK(classify("T-Mobile USA") == "mobile");
    CHECK(classify("Amazon.com Inc.") == "hosting");
    CHECK(classify("Some Random ISP") == "business");
    CHECK(classify("Some University") == "business");
    CHECK(classify("CHINA MOBILE") == "mobile");
    CHECK(classify("中国移动") == "mobile");
    CHECK(classify("Cloudflare") == "hosting");
}

TEST_CASE("ip quality asn and org helpers match the dart regex") {
    CHECK(asn_of("AS15169 Google LLC") == "AS15169");
    CHECK(asn_of("prefix AS42 suffix") == "AS42");
    CHECK(asn_of("AS") == "");
    CHECK(asn_of("no number") == "");
    CHECK(asn_of("ASAS123") == "AS123");
    CHECK(org_name_of("AS15169 Google LLC") == "Google LLC");
    CHECK(org_name_of("AS15169") == "");
    CHECK(org_name_of("  Google  ") == "Google");
    CHECK(org_name_of("ASX Google") == "ASX Google");
}

TEST_CASE("ip quality summary majority type wins") {
    const Value report = summarize(
        "1.2.3.4",
        Value::array({row_value("hit", "hosting", "", "AS1"),
                      row_value("hit", "hosting", "Google", ""),
                      row_value("hit", "mobile", "", "")}));
    CHECK(report["ipType"] == Value("hosting"));
    CHECK(report["level"] == Value("risky"));
    CHECK(report["organization"] == Value("Google"));
    CHECK(report["asn"] == Value("AS1"));
    CHECK(report["ip"] == Value("1.2.3.4"));
}

TEST_CASE("ip quality summary ties break toward the more severe type") {
    const Value report = summarize(
        "1.2.3.4",
        Value::array({row_value("hit", "mobile", "", ""),
                      row_value("hit", "business", "", "")}));
    CHECK(report["ipType"] == Value("business"));
    CHECK(report["level"] == Value("normal"));
}

TEST_CASE("ip quality summary only counts hits and falls back to business") {
    const Value report = summarize(
        "1.2.3.4",
        Value::array({row_value("failed", "mobile", "ignored", "AS9"),
                      row_value("hit", "", "", "")}));
    CHECK(report["ipType"] == Value("business"));
    CHECK(report["level"] == Value("normal"));
    CHECK(report["organization"] == Value(""));
    CHECK(report["asn"] == Value(""));
}

TEST_CASE("ip quality summary mobile is excellent") {
    const Value report = summarize(
        "1.2.3.4", Value::array({row_value("hit", "mobile", "", "")}));
    CHECK(report["level"] == Value("good"));
}

TEST_CASE("ip quality summary handles non-object sources and unknown types") {
    const Value report = summarize(
        "1.2.3.4", Value::array({Value(nullptr), Value::object(),
                                 row_value("hit", "weird", "Org", "AS7")}));
    CHECK(report["ipType"] == Value("weird"));
    CHECK(report["level"] == Value("normal"));
    CHECK(report["organization"] == Value("Org"));
    CHECK(report["asn"] == Value("AS7"));
}

TEST_CASE("ip quality dispatches operations") {
    const Value probe = *handle_operation(
        parse_or_fail(R"({"op":"parseProbe","body":"1.2.3.4"})"));
    CHECK(probe["ip"] == Value("1.2.3.4"));
    const Value source = *handle_operation(parse_or_fail(
        R"({"op":"sourceResult","source":"ipApi","status":200,"body":"{\"status\":\"success\",\"as\":\"AS15169 Google LLC\",\"isp\":\"Google\"}"})"));
    CHECK(source["status"] == Value("hit"));
    const Value report = *handle_operation(parse_or_fail(
        R"({"op":"summarize","ip":"1.2.3.4","sources":[{"status":"hit","ipType":"hosting"}]})"));
    CHECK(report["ipType"] == Value("hosting"));
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"sourceResult","source":"nope","status":200,"body":""})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"summarize","ip":"1.2.3.4","sources":{}})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"parseProbe","body":1})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"sourceResult","source":"ipApi","status":200.0,"body":""})")).has_value());
    const Value null_probe =
        *handle_operation(parse_or_fail(R"({"op":"parseProbe","body":"nope"})"));
    CHECK(null_probe["ip"].is_null());
}

TEST_CASE("ip quality source result handles non-string fields") {
    const Value api = source_result(
        Source::IpApi, 200,
        R"({"status":"success","as":123,"isp":true,"org":{"a":1},"message":false})");
    CHECK(field(api, "status") == "hit");
    CHECK(field(api, "asn") == "");
    CHECK(field(api, "ipType") == "business");
    CHECK(field(api, "organization") == "true");
    const Value failed =
        source_result(Source::IpApi, 200, R"({"status":"fail","message":123})");
    CHECK(field(failed, "detail") == "123");
    const Value whois = source_result(
        Source::IpWhoIs, 200,
        R"({"success":false,"message":null})");
    CHECK(field(whois, "detail") == "");
}

TEST_CASE("ip quality ffi round trip") {
    CHECK(diting_ip_quality_core_abi_version() == 1);
    const std::string request = R"({"op":"parseProbe","body":" 9.9.9.9 "})";
    size_t out_len = 0;
    uint8_t* pointer = diting_ip_quality_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DIQ1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["ip"] == Value("9.9.9.9"));
    diting_ip_quality_core_free(pointer, out_len);
    CHECK(diting_ip_quality_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_ip_quality_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
