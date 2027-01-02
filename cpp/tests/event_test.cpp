#include <doctest/doctest.h>

#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"
#include "kernels/event/event.hpp"

using namespace diting::event;
using diting::json::Value;

namespace {

Value parse_value(const char* text) {
    const auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

Value valid_envelope() {
    return state_changed("dns", true, false, true, 1, 0, std::nullopt, 5);
}

std::string_view error_of(const Value& value) {
    const auto result = validate(value);
    REQUIRE(!result.has_value());
    return result.error();
}

std::string_view text_field(const Value& value, std::string_view key) {
    const auto text = diting::json::as_str(diting::json::member(value, key));
    REQUIRE(text.has_value());
    return *text;
}

}  // namespace

TEST_CASE("event envelope round trips through validation") {
    const auto envelope =
        state_changed("normal", true, false, true, 1710000000000, 0, std::nullopt, 42);
    CHECK(text_field(envelope, "schema") == kSchemaVersion);
    CHECK(text_field(envelope, "event") == kEventStateChanged);
    const Value* data = diting::json::member(envelope, "data");
    REQUIRE(data != nullptr);
    CHECK(text_field(*data, "workMode") == "normal");
    CHECK(diting::json::as_bool(diting::json::member(*data, "running")) == true);
    CHECK(diting::json::as_bool(diting::json::member(*data, "reclaiming")) == false);
    CHECK(diting::json::as_bool(diting::json::member(*data, "persisted")) == true);
    CHECK(diting::json::is_null(diting::json::member(*data, "error")));
    CHECK(validate(envelope).has_value());
    CHECK(diting::json::dump(envelope) ==
          R"({"data":{"error":null,"pausedUntil":0,"persisted":true,"reclaiming":false,"running":true,"startedAt":1710000000000,"workMode":"normal"},"event":"state_changed","schema":"diting.event/1","source":"android","ts":42})");
}

TEST_CASE("event unknown work mode folds to unknown") {
    const auto envelope =
        state_changed("weird", false, false, false, 0, 0, std::string_view("boom"), 1);
    const Value* data = diting::json::member(envelope, "data");
    REQUIRE(data != nullptr);
    CHECK(text_field(*data, "workMode") == "unknown");
    CHECK(text_field(*data, "error") == "boom");
    CHECK(validate(envelope).has_value());
}

TEST_CASE("event known work modes pass through and others fold") {
    for (const std::string_view mode : {"normal", "dns", "express"}) {
        CHECK(normalize_work_mode(mode) == mode);
        const auto envelope = state_changed(mode, true, false, true, 0, 0, std::nullopt, 0);
        const Value* data = diting::json::member(envelope, "data");
        REQUIRE(data != nullptr);
        CHECK(text_field(*data, "workMode") == mode);
        CHECK(validate(envelope).has_value());
    }
    for (const std::string_view mode :
         {"", "unknown", " normal", "NORMAL", "dns ", "模式", "😀"}) {
        CHECK(normalize_work_mode(mode) == "unknown");
    }
}

TEST_CASE("event state changed clamps negative timestamps") {
    const auto envelope = state_changed("dns", false, false, false, -1, -2, std::nullopt, -3);
    CHECK(diting::json::as_i64(diting::json::member(envelope, "ts")) == 0);
    const Value* data = diting::json::member(envelope, "data");
    REQUIRE(data != nullptr);
    CHECK(diting::json::as_i64(diting::json::member(*data, "startedAt")) == 0);
    CHECK(diting::json::as_i64(diting::json::member(*data, "pausedUntil")) == 0);
    CHECK(validate(envelope).has_value());
}

TEST_CASE("event state changed keeps positive timestamps and empty errors") {
    const auto envelope = state_changed(
        "express", true, true, true, std::numeric_limits<int64_t>::max(),
        std::numeric_limits<int64_t>::max(), std::string_view(""), std::numeric_limits<int64_t>::max());
    CHECK(diting::json::as_i64(diting::json::member(envelope, "ts")) ==
          std::numeric_limits<int64_t>::max());
    const Value* data = diting::json::member(envelope, "data");
    REQUIRE(data != nullptr);
    CHECK(diting::json::as_i64(diting::json::member(*data, "startedAt")) ==
          std::numeric_limits<int64_t>::max());
    CHECK(diting::json::as_i64(diting::json::member(*data, "pausedUntil")) ==
          std::numeric_limits<int64_t>::max());
    CHECK(text_field(*data, "error") == "");
    CHECK(validate(envelope).has_value());
}

TEST_CASE("event rejects broken envelopes") {
    CHECK(error_of(parse_value("\"nope\"")) == "envelope is not an object");
    CHECK(error_of(parse_value("[]")) == "envelope is not an object");
    CHECK(error_of(parse_value("null")) == "envelope is not an object");
    CHECK(error_of(parse_value(R"({"schema":"diting.event/2"})")) ==
          "unexpected schema version");
    CHECK(error_of(parse_value(R"({"schema":1})")) == "unexpected schema version");
    CHECK(error_of(parse_value("{}")) == "unexpected schema version");
    CHECK(error_of(parse_value(R"({"schema":"diting.event/1"})")) == "missing event name");
    CHECK(error_of(parse_value(R"({"schema":"diting.event/1","event":5})")) ==
          "missing event name");
    CHECK(error_of(parse_value(R"({"schema":"diting.event/1","event":"other"})")) ==
          "unexpected event name");
    CHECK(error_of(parse_value(R"({"schema":"diting.event/1","event":"state_changed"})")) ==
          "missing ts");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":"5"})")) == "missing ts");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":5.0})")) == "missing ts");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":-1})")) ==
          "negative ts");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":5})")) ==
          "missing source");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":5,"source":1})")) ==
          "missing source");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":5,"source":"android"})")) ==
          "missing data");
    CHECK(error_of(parse_value(
              R"({"schema":"diting.event/1","event":"state_changed","ts":5,"source":"android","data":[]})")) ==
          "missing data");
}

TEST_CASE("event rejects broken state data") {
    {
        Value envelope = valid_envelope();
        envelope["data"]["running"] = "yes";
        CHECK(error_of(envelope) == "missing boolean data flag");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["reclaiming"] = 1;
        CHECK(error_of(envelope) == "missing boolean data flag");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"].erase("persisted");
        CHECK(error_of(envelope) == "missing boolean data flag");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"].erase("pausedUntil");
        CHECK(error_of(envelope) == "missing numeric data field");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["startedAt"] = 1.0;
        CHECK(error_of(envelope) == "missing numeric data field");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["startedAt"] = -1;
        CHECK(error_of(envelope) == "negative numeric data field");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["pausedUntil"] = "0";
        CHECK(error_of(envelope) == "missing numeric data field");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"].erase("workMode");
        CHECK(error_of(envelope) == "missing data.workMode");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["workMode"] = 1;
        CHECK(error_of(envelope) == "missing data.workMode");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["workMode"] = "weird";
        CHECK(error_of(envelope) == "invalid data.workMode");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"].erase("error");
        CHECK(error_of(envelope) == "invalid data.error");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["error"] = true;
        CHECK(error_of(envelope) == "invalid data.error");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["error"] = 1;
        CHECK(error_of(envelope) == "invalid data.error");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["error"] = Value::array({1});
        CHECK(error_of(envelope) == "invalid data.error");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["error"] = Value::object();
        CHECK(error_of(envelope) == "invalid data.error");
    }
    {
        Value envelope = valid_envelope();
        envelope["data"]["workMode"] = "unknown";
        envelope["data"]["error"] = nullptr;
        CHECK(validate(envelope).has_value());
    }
    {
        Value envelope = valid_envelope();
        envelope["ts"] = 18446744073709551615ULL;
        CHECK(error_of(envelope) == "missing ts");
    }
}
