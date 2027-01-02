#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/leak/leak.hpp"

using diting::json::Value;
using namespace diting::leak;

extern "C" uint32_t diting_leak_core_abi_version();
extern "C" uint8_t* diting_leak_core_alloc(size_t);
extern "C" void diting_leak_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_leak_core_call(const uint8_t*, size_t, size_t*);

namespace {

Probe make_probe(std::optional<std::string> observed,
                 std::optional<std::string> expected) {
    Probe probe;
    probe.observed_exit_id = std::move(observed);
    probe.expected_exit_id = std::move(expected);
    return probe;
}

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("leak matching identity passes") {
    const Verdict verdict =
        evaluate(make_probe(std::string("Alt-DNS.example."), std::string("alt-dns.example")));
    CHECK(verdict.status == LeakStatus::Pass);
    CHECK(verdict.reason == "matches_configured_upstream");
}

TEST_CASE("leak differing identity leaks") {
    const Verdict verdict =
        evaluate(make_probe(std::string("isp-resolver"), std::string("doh.example")));
    CHECK(verdict.is_leak());
    CHECK(verdict.reason == "exit_mismatch");
}

TEST_CASE("leak plaintext egress leaks even with matching identity") {
    Probe probe = make_probe(std::string("doh.example"), std::string("doh.example"));
    probe.plaintext_dns_seen = true;
    CHECK(evaluate(probe).reason == "plaintext_dns_egress");
}

TEST_CASE("leak bypassing the configured upstream leaks") {
    Probe probe = make_probe(std::nullopt, std::nullopt);
    probe.used_configured_upstream = false;
    CHECK(evaluate(probe).reason == "bypass_upstream");
}

TEST_CASE("leak missing signals are unknown not pass") {
    const Verdict verdict = evaluate(Probe{});
    CHECK(verdict.status == LeakStatus::Unknown);
    CHECK(verdict.reason == "insufficient_data");
}

TEST_CASE("leak proxied without expected identity passes") {
    Probe probe = make_probe(std::string("resolver"), std::nullopt);
    probe.used_configured_upstream = true;
    CHECK(evaluate(probe).status == LeakStatus::Pass);
    CHECK(evaluate(probe).reason == "proxied_without_identity");
}

TEST_CASE("leak status strings are stable") {
    CHECK(std::string(leak_status_name(LeakStatus::Pass)) == "pass");
    CHECK(std::string(leak_status_name(LeakStatus::Leak)) == "leak");
    CHECK(std::string(leak_status_name(LeakStatus::Unknown)) == "unknown");
}

TEST_CASE("leak normalizes whitespace trailing dots and ascii case") {
    const Verdict verdict =
        evaluate(make_probe(std::string("  DoH.Example...  "), std::string("doh.example")));
    CHECK(verdict.status == LeakStatus::Pass);
    Probe partial = make_probe(std::nullopt, std::string("doh.example"));
    CHECK(evaluate(partial).status == LeakStatus::Unknown);
    partial = make_probe(std::string("resolver"), std::nullopt);
    CHECK(evaluate(partial).status == LeakStatus::Unknown);
    partial.used_configured_upstream = false;
    CHECK(evaluate(partial).reason == "bypass_upstream");
}

TEST_CASE("leak rejects unknown operations") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"observedExitId":"x"})")).has_value());
}

TEST_CASE("leak evaluates a proxied probe") {
    const Value answer = *handle_operation(parse_or_fail(
        R"({"op":"leak.evaluate","probe":{"observedExitId":"doh.example.","expectedExitId":"doh.example","plaintextDnsSeen":false,"usedConfiguredUpstream":true}})"));
    CHECK(answer["status"] == Value("pass"));
    CHECK(answer["reason"] == Value("matches_configured_upstream"));
}

TEST_CASE("leak decodes top level probes and strict flags") {
    const Value top = *handle_operation(parse_or_fail(
        R"({"op":"leak.evaluate","observedExitId":"  resolver.  ","usedConfiguredUpstream":true})"));
    CHECK(top["status"] == Value("pass"));
    CHECK(top["reason"] == Value("proxied_without_identity"));
    const Value non_bool = *handle_operation(parse_or_fail(
        R"({"op":"leak.evaluate","plaintextDnsSeen":1,"usedConfiguredUpstream":"false"})"));
    CHECK(non_bool["status"] == Value("unknown"));
    const Value null_probe = *handle_operation(parse_or_fail(
        R"({"op":"leak.evaluate","probe":null})"));
    CHECK(null_probe["status"] == Value("unknown"));
}

TEST_CASE("leak ffi round trip") {
    CHECK(diting_leak_core_abi_version() == 1);
    const std::string request =
        R"({"op":"leak.evaluate","probe":{"plaintextDnsSeen":true}})";
    size_t out_len = 0;
    uint8_t* pointer = diting_leak_core_call(
        reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
    REQUIRE(pointer != nullptr);
    const std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
    CHECK(bytes.substr(0, 4) == "DLK1");
    const Value value = parse_or_fail(std::string_view(bytes).substr(8));
    CHECK(value["status"] == Value("leak"));
    diting_leak_core_free(pointer, out_len);
    CHECK(diting_leak_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_leak_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
