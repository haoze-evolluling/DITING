#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <thread>
#include <vector>

#include "common/json.hpp"
#include "kernels/hit/hit.hpp"

using diting::json::Value;
using namespace diting::hit;

extern "C" uint32_t diting_hit_core_abi_version();
extern "C" uint8_t* diting_hit_core_alloc(size_t);
extern "C" void diting_hit_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_hit_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("hit counters collect and sort rows") {
    HitCounters counters;
    counters.increment(5, std::nullopt);
    counters.increment(5, 2);
    counters.increment(1, 9);
    counters.increment_by(1, 9, 3);
    const std::vector<HitEntry> snapshot = counters.snapshot();
    REQUIRE(snapshot.size() == 3);
    CHECK(snapshot[0] == HitEntry{1, 9, 4});
    CHECK(snapshot[1] == HitEntry{5, std::nullopt, 1});
    CHECK(snapshot[2] == HitEntry{5, 2, 1});
    CHECK(counters.total() == 6);
}

TEST_CASE("hit counters keep list and global keys distinct") {
    HitCounters counters(1);
    counters.increment(7, std::nullopt);
    counters.increment(7, 0);
    CHECK(counters.snapshot().size() == 2);
}

TEST_CASE("hit counters concurrent increments do not lose a count") {
    HitCounters counters;
    std::vector<std::thread> threads;
    for (int index = 0; index < 8; ++index) {
        threads.emplace_back([&counters] {
            for (int i = 0; i < 1000; ++i) {
                counters.increment(42, 1);
            }
        });
    }
    for (auto& thread : threads) {
        thread.join();
    }
    CHECK(counters.total() == 8000);
    const std::vector<HitEntry> snapshot = counters.snapshot();
    REQUIRE(snapshot.size() == 1);
    CHECK(snapshot[0].count == 8000);
}

TEST_CASE("hit counters reset clears every shard") {
    HitCounters counters;
    counters.increment(1, std::nullopt);
    counters.increment(2, 3);
    counters.reset();
    CHECK(counters.snapshot().empty());
    CHECK(counters.total() == 0);
}

TEST_CASE("hit rejects unknown and incomplete operations") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"hit.increment"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"hit.increment","ruleId":1.5})")).has_value());
    CHECK(!handle_operation(parse_or_fail(
              R"({"op":"hit.increment","ruleId":9223372036854775808})")).has_value());
}

TEST_CASE("hit increments and snapshots through the operation dispatch") {
    REQUIRE(handle_operation(parse_or_fail(R"({"op":"hit.reset"})")).has_value());
    REQUIRE(handle_operation(parse_or_fail(
                R"({"op":"hit.increment","ruleId":3,"listId":4,"count":2})"))
                .has_value());
    const Value answer = *handle_operation(parse_or_fail(R"({"op":"hit.snapshot"})"));
    const Value& items = answer["items"];
    REQUIRE(items.is_array());
    REQUIRE(items.size() == 1);
    CHECK(items[0]["ruleId"] == Value(3));
    CHECK(items[0]["listId"] == Value(4));
    CHECK(items[0]["count"] == Value(2));
    CHECK((*handle_operation(parse_or_fail(R"({"op":"hit.total"})")))["total"] ==
          Value(2));
    REQUIRE(handle_operation(parse_or_fail(R"({"op":"hit.reset"})")).has_value());
    CHECK((*handle_operation(parse_or_fail(R"({"op":"hit.snapshot"})")))["items"].empty());
}

TEST_CASE("hit treats zero or invalid counts as one and allows missing list id") {
    REQUIRE(handle_operation(parse_or_fail(R"({"op":"hit.reset"})")).has_value());
    REQUIRE(handle_operation(parse_or_fail(
                R"({"op":"hit.increment","ruleId":9,"count":0})"))
                .has_value());
    REQUIRE(handle_operation(parse_or_fail(
                R"({"op":"hit.increment","ruleId":9,"count":-5})"))
                .has_value());
    REQUIRE(handle_operation(parse_or_fail(
                R"({"op":"hit.increment","ruleId":9,"count":1.5})"))
                .has_value());
    const Value answer = *handle_operation(parse_or_fail(R"({"op":"hit.snapshot"})"));
    REQUIRE(answer["items"].size() == 1);
    CHECK(answer["items"][0]["ruleId"] == Value(9));
    CHECK(answer["items"][0]["listId"].is_null());
    CHECK(answer["items"][0]["count"] == Value(3));
    REQUIRE(handle_operation(parse_or_fail(R"({"op":"hit.reset"})")).has_value());
}

TEST_CASE("hit ffi round trip") {
    CHECK(diting_hit_core_abi_version() == 1);
    const auto call = [](const std::string& request) {
        size_t out_len = 0;
        uint8_t* pointer = diting_hit_core_call(
            reinterpret_cast<const uint8_t*>(request.data()), request.size(), &out_len);
        REQUIRE(pointer != nullptr);
        std::string bytes(reinterpret_cast<const char*>(pointer), out_len);
        diting_hit_core_free(pointer, out_len);
        return bytes;
    };
    const std::string reset = call(R"({"op":"hit.reset"})");
    CHECK(reset.substr(0, 4) == "DHC1");
    const std::string increment =
        call(R"({"op":"hit.increment","ruleId":3,"listId":4,"count":2})");
    CHECK(increment.substr(0, 4) == "DHC1");
    const std::string snapshot = call(R"({"op":"hit.snapshot"})");
    CHECK(snapshot.substr(0, 4) == "DHC1");
    const Value value = parse_or_fail(std::string_view(snapshot).substr(8));
    CHECK(value["items"][0]["count"] == Value(2));
    CHECK(call(R"({"op":"hit.reset"})").substr(0, 4) == "DHC1");
    CHECK(diting_hit_core_alloc(0) == nullptr);
    size_t bad_len = 99;
    CHECK(diting_hit_core_call(nullptr, 0, &bad_len) == nullptr);
    CHECK(bad_len == 0);
}
