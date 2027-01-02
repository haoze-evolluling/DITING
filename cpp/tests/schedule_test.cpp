#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>
#include <vector>

#include "common/json.hpp"
#include "kernels/schedule/civil.hpp"
#include "kernels/schedule/cron.hpp"
#include "kernels/schedule/schedule.hpp"

using diting::json::Value;
using namespace diting::schedule;

namespace {

constexpr int64_t kHour = 3'600'000;
constexpr int64_t kDay = 86'400'000;
constexpr int64_t kMinute = 60'000;

Value slots_around(int64_t around) {
    Value list = Value::array();
    for (int64_t day = around - 4; day <= around + 8; ++day) {
        list.push_back(Value{{"day", day}, {"ms", day * kDay + 4 * kHour}});
    }
    return list;
}

int64_t floor_div(int64_t value, int64_t divisor) {
    return diting::schedule::rem_euclid(value, divisor) == 0
               ? value / divisor
               : (value < 0 ? (value / divisor) - 1 : value / divisor);
}

Value make_request(const std::string& schedule, int64_t since_ms, int64_t now_ms) {
    const int64_t now_day = floor_div(now_ms, kDay);
    const int64_t since_day = floor_div(since_ms > 0 ? since_ms : 0, kDay);
    const int64_t since_before = floor_div(since_ms > 1 ? since_ms - 1 : 0, kDay);
    return Value{
        {"schedule", schedule},
        {"intervalHours", 24},
        {"timeMinutes", 4 * 60},
        {"sinceMs", since_ms},
        {"nowMs", now_ms},
        {"nowDay", now_day},
        {"sinceDay", since_day},
        {"sinceBeforeDay", since_before},
        {"slots", slots_around(now_day > since_day ? now_day : since_day)},
        {"records", Value::array()},
    };
}

Value evaluate_records(Value base, const std::vector<std::pair<int64_t, int64_t>>& rows) {
    Value records = Value::array();
    for (const auto& [id, last] : rows) {
        records.push_back(Value{{"id", id}, {"lastAttemptAt", last}});
    }
    base["records"] = records;
    auto answer = evaluate(base);
    REQUIRE(answer.has_value());
    return *answer;
}

int64_t civil_ms(int64_t year, int64_t month, int64_t day, int64_t hour, int64_t minute) {
    const int64_t days = days_from_civil(year, month, day);
    return epoch_ms(days, hour * 60 + minute);
}

Civil civil_at(int64_t year, int64_t month, int64_t day, int64_t hour, int64_t minute) {
    return split(civil_ms(year, month, day, hour, minute));
}

}  // namespace

TEST_CASE("civil round trips epoch and leap days") {
    CHECK(civil_from_days(0).year == 1970);
    CHECK(civil_from_days(0).month == 1);
    CHECK(civil_from_days(0).day == 1);
    CHECK(days_from_civil(1970, 1, 1) == 0);
    const int64_t leap = days_from_civil(2024, 2, 29);
    CHECK(civil_from_days(leap).year == 2024);
    CHECK(civil_from_days(leap).month == 2);
    CHECK(civil_from_days(leap).day == 29);
    const int64_t old = days_from_civil(1965, 7, 4);
    CHECK(civil_from_days(old).year == 1965);
    CHECK(civil_from_days(old).month == 7);
    CHECK(civil_from_days(old).day == 4);
}

TEST_CASE("civil split reports weekday and minute of day") {
    const int64_t ms = epoch_ms(days_from_civil(2024, 1, 1), 23 * 60 + 30);
    const Civil civil = split(ms);
    CHECK(civil.year == 2024);
    CHECK(civil.month == 1);
    CHECK(civil.day == 1);
    CHECK(civil.hour == 23);
    CHECK(civil.minute == 30);
    CHECK(civil.weekday == 1);
    CHECK(civil.minute_of_day == 23 * 60 + 30);
}

TEST_CASE("cron parses lists ranges steps and matches") {
    const auto hourly = Cron::parse("*/15 9-17 * * 1-5");
    REQUIRE(hourly.has_value());
    CHECK(hourly->matches(civil_at(2024, 1, 1, 9, 0)));
    CHECK(hourly->matches(civil_at(2024, 1, 1, 17, 45)));
    CHECK(!hourly->matches(civil_at(2024, 1, 1, 17, 50)));
    CHECK(!hourly->matches(civil_at(2024, 1, 1, 8, 0)));
    CHECK(!hourly->matches(civil_at(2024, 1, 6, 9, 0)));

    const auto listy = Cron::parse("0,30 8,20 1,15 * *");
    REQUIRE(listy.has_value());
    CHECK(listy->matches(civil_at(2024, 3, 15, 20, 30)));
    CHECK(!listy->matches(civil_at(2024, 3, 14, 20, 30)));

    const auto sunday7 = Cron::parse("0 0 * * 7");
    REQUIRE(sunday7.has_value());
    CHECK(sunday7->matches(civil_at(2024, 1, 7, 0, 0)));
    const auto sunday0 = Cron::parse("0 0 * * 0");
    REQUIRE(sunday0.has_value());
    CHECK(sunday0->matches(civil_at(2024, 1, 7, 0, 0)));
}

TEST_CASE("cron rejects malformed expressions") {
    CHECK(!Cron::parse("* * * *").has_value());
    CHECK(!Cron::parse("60 * * * *").has_value());
    CHECK(!Cron::parse("* 24 * * *").has_value());
    CHECK(!Cron::parse("*/0 * * * *").has_value());
    CHECK(!Cron::parse("a * * * *").has_value());
}

TEST_CASE("cron next and latest cross midnight and month") {
    const auto cron = Cron::parse("30 23 * * *");
    REQUIRE(cron.has_value());
    const int64_t from = epoch_ms(days_from_civil(2024, 1, 31), 23 * 60 + 45);
    const auto next = cron->next_after(from);
    REQUIRE(next.has_value());
    const Civil civil_next = split(*next);
    CHECK(civil_next.month == 2);
    CHECK(civil_next.day == 1);
    CHECK(civil_next.hour == 23);
    CHECK(civil_next.minute == 30);
    const auto latest = cron->latest_at_or_before(from);
    REQUIRE(latest.has_value());
    CHECK(split(*latest).day == 31);
}

TEST_CASE("cron huge steps stop at the end") {
    const auto cron = Cron::parse("1-59/9223372036854775807 * * * *");
    REQUIRE(cron.has_value());
    CHECK(cron->matches(civil_at(2024, 1, 1, 0, 1)));
    CHECK(!cron->matches(civil_at(2024, 1, 1, 0, 2)));
    CHECK(!cron->matches(civil_at(2024, 1, 1, 0, 59)));
}

TEST_CASE("cron extreme timestamps stay on the minute grid") {
    const auto every_minute = Cron::parse("* * * * *");
    REQUIRE(every_minute.has_value());
    CHECK(!every_minute->next_after(INT64_MAX).has_value());
    CHECK(!every_minute->latest_at_or_before(INT64_MIN).has_value());
    const int64_t last_minute = (INT64_MAX / kMinute) * kMinute;
    CHECK(every_minute->next_after(last_minute - kMinute) == last_minute);
    CHECK(every_minute->latest_at_or_before(last_minute) == last_minute);
    const int64_t first_minute =
        INT64_MIN + (kMinute - diting::schedule::rem_euclid(INT64_MIN, kMinute));
    CHECK(every_minute->next_after(INT64_MIN) == first_minute);
    CHECK(every_minute->latest_at_or_before(first_minute) == first_minute);
    CHECK(!every_minute->latest_at_or_before(first_minute - 1).has_value());
}

TEST_CASE("interval boundaries") {
    const int64_t now = 100 * kDay + 9 * kHour;
    const Value base = make_request("interval", 0, now);
    auto answer = evaluate_records(base, {{1, 0}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
    CHECK(answer["nextDueAt"] == Value(now));
    answer = evaluate_records(base, {{1, now - 23 * kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(now + kHour));
    answer = evaluate_records(base, {{1, now - 24 * kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
}

TEST_CASE("interval picks the earliest of several rows") {
    const int64_t now = 100 * kDay + 9 * kHour;
    const Value base = make_request("interval", 0, now);
    const auto answer = evaluate_records(
        base, {{1, now - 2 * kHour}, {2, now - 20 * kHour}, {3, now - 10 * kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(now + 4 * kHour));
}

TEST_CASE("daily waits for the slot and uses last attempt") {
    const int64_t since = 100 * kDay + 12 * kHour;
    const int64_t now = 102 * kDay + 9 * kHour;
    const Value base = make_request("daily", since, now);
    auto answer = evaluate_records(base, {{1, 101 * kDay + 5 * kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
    const int64_t fresh = 102 * kDay + 4 * kHour + kMinute;
    answer = evaluate_records(base, {{1, fresh}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(103 * kDay + 4 * kHour));
}

TEST_CASE("a slot that already passed today does not fire at once") {
    const int64_t since = 102 * kDay + 12 * kHour;
    const int64_t now = since + kMinute;
    const Value base = make_request("daily", since, now);
    const auto answer = evaluate_records(base, {{1, 100 * kDay + 4 * kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(103 * kDay + 4 * kHour));
}

TEST_CASE("every other day counts from the first slot") {
    const int64_t since = 102 * kDay + 12 * kHour;
    const int64_t now = 104 * kDay + 9 * kHour;
    const int64_t ran = 103 * kDay + 4 * kHour + 5 * kMinute;
    auto answer = evaluate_records(make_request("every_other_day", since, now), {{1, ran}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(105 * kDay + 4 * kHour));
    answer = evaluate_records(
        make_request("every_other_day", since, 105 * kDay + 4 * kHour + kMinute), {{1, ran}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
}

TEST_CASE("never attempted is due at once") {
    const Value base = make_request("daily", 102 * kDay + 12 * kHour, 102 * kDay + 13 * kHour);
    const auto answer = evaluate_records(base, {{1, 0}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
}

TEST_CASE("no records means no next time") {
    const Value base = make_request("interval", 0, 100 * kDay);
    const auto answer = evaluate_records(base, {});
    CHECK(diting::json::equal(answer,
                              Value{{"due", Value::array()},
                                    {"nextDueAt", nullptr},
                                    {"windowActive", false}}));
}

TEST_CASE("daily across a short dst day follows the injected slot") {
    const int64_t day = 20'000;
    const int64_t dst_slot = day * kDay + 3 * kHour;
    const int64_t next_slot = (day + 1) * kDay + 4 * kHour;
    const Value base{
        {"schedule", "daily"},
        {"intervalHours", 24},
        {"sinceMs", dst_slot - kDay},
        {"nowMs", dst_slot + kMinute},
        {"nowDay", day},
        {"sinceDay", day - 1},
        {"sinceBeforeDay", day - 2},
        {"slots", Value::array({
                      Value{{"day", day - 1}, {"ms", (day - 1) * kDay + 4 * kHour}},
                      Value{{"day", day}, {"ms", dst_slot}},
                      Value{{"day", day + 1}, {"ms", next_slot}},
                  })},
        {"records", Value::array()},
    };
    auto due = evaluate_records(base, {{1, dst_slot - kHour}});
    CHECK(diting::json::equal(due["due"], Value::array({1})));
    auto fresh = evaluate_records(base, {{1, dst_slot + kMinute}});
    CHECK(diting::json::equal(fresh["due"], Value::array()));
    CHECK(fresh["nextDueAt"] == Value(next_slot));
}

TEST_CASE("cron crosses midnight and month boundary") {
    const int64_t now = civil_ms(2024, 1, 31, 23, 45);
    const Value base{
        {"schedule", "cron"},
        {"cron", "30 23 * * *"},
        {"nowMs", now},
        {"records", Value::array()},
    };
    auto due = evaluate_records(base, {{1, civil_ms(2024, 1, 30, 23, 30)}});
    CHECK(diting::json::equal(due["due"], Value::array({1})));
    auto fresh = evaluate_records(base, {{1, now}});
    CHECK(diting::json::equal(fresh["due"], Value::array()));
    CHECK(fresh["nextDueAt"] == Value(civil_ms(2024, 2, 1, 23, 30)));
}

TEST_CASE("cron rejects malformed expression through evaluate") {
    const Value request{{"schedule", "cron"},
                        {"cron", "not a cron"},
                        {"nowMs", 0},
                        {"records", Value::array()}};
    CHECK(!evaluate(request).has_value());
}

TEST_CASE("window activates only inside the interval") {
    Value base{{"schedule", "window"},
               {"windowStartMinutes", 120},
               {"windowEndMinutes", 240},
               {"records", Value::array()}};
    Value inside = base;
    inside["nowMs"] = civil_ms(2024, 3, 1, 3, 0);
    auto answer = evaluate_records(inside, {{1, 0}});
    CHECK(answer["windowActive"] == Value(true));
    CHECK(diting::json::equal(answer["due"], Value::array({1})));

    Value outside = base;
    outside["nowMs"] = civil_ms(2024, 3, 1, 5, 0);
    answer = evaluate_records(outside, {{1, civil_ms(2024, 3, 1, 3, 30)}});
    CHECK(answer["windowActive"] == Value(false));
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(civil_ms(2024, 3, 2, 2, 0)));
}

TEST_CASE("overnight window wraps midnight") {
    Value after_midnight{{"schedule", "window"},
                         {"windowStartMinutes", 23 * 60},
                         {"windowEndMinutes", 120},
                         {"records", Value::array()}};
    after_midnight["nowMs"] = civil_ms(2024, 3, 1, 0, 30);
    auto answer = evaluate_records(after_midnight, {{1, 0}});
    CHECK(answer["windowActive"] == Value(true));

    Value evening{{"schedule", "window"},
                  {"windowStartMinutes", 23 * 60},
                  {"windowEndMinutes", 120},
                  {"records", Value::array()}};
    evening["nowMs"] = civil_ms(2024, 3, 1, 22, 0);
    answer = evaluate_records(evening, {{1, 0}});
    CHECK(answer["windowActive"] == Value(false));
    CHECK(answer["nextDueAt"] == Value(civil_ms(2024, 3, 1, 23, 0)));
}

TEST_CASE("pause suppresses until expiry then runs once") {
    const int64_t until = civil_ms(2024, 4, 1, 12, 0);
    const Value before{{"schedule", "pause"},
                       {"pauseUntilMs", until},
                       {"nowMs", civil_ms(2024, 4, 1, 11, 0)},
                       {"records", Value::array()}};
    auto answer = evaluate_records(before, {{1, 0}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(until));

    const Value after{{"schedule", "pause"},
                      {"pauseUntilMs", until},
                      {"nowMs", civil_ms(2024, 4, 1, 12, 5)},
                      {"records", Value::array()}};
    answer = evaluate_records(after, {{1, until - kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array({1})));
    answer = evaluate_records(after, {{1, civil_ms(2024, 4, 1, 12, 1)}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"].is_null());
}

TEST_CASE("evaluate rules aggregates due and earliest next") {
    const int64_t now = 100 * kDay + 9 * kHour;
    const Value document{
        {"nowMs", now},
        {"rules", Value::array({
                      Value{{"id", "a"},
                            {"kind", "interval"},
                            {"intervalHours", 24},
                            {"lastAttemptAt", 0}},
                      Value{{"id", "b"},
                            {"kind", "interval"},
                            {"intervalHours", 24},
                            {"lastAttemptAt", now - 23 * kHour}},
                  })},
    };
    const Value answer = evaluate_rules(now, document);
    CHECK(diting::json::equal(answer["due"], Value::array({"a"})));
    CHECK(answer["nextDueAt"] == Value(now));
    CHECK(answer["windowActive"] == Value(false));
}

TEST_CASE("cron with max step stays bounded") {
    const int64_t now = civil_ms(2024, 1, 1, 12, 0);
    const Value base{{"schedule", "cron"},
                     {"cron", "1-59/9223372036854775807 * * * *"},
                     {"nowMs", now},
                     {"records", Value::array()}};
    const auto answer = evaluate_records(base, {{1, now}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(civil_ms(2024, 1, 1, 12, 1)));
}

TEST_CASE("cron search handles extreme now") {
    const Value at_max{{"schedule", "cron"},
                       {"cron", "* * * * *"},
                       {"nowMs", INT64_MAX},
                       {"records", Value::array({Value{{"id", 1}, {"lastAttemptAt", INT64_MAX}}})}};
    CHECK(!evaluate(at_max).has_value());

    const int64_t first_minute =
        INT64_MIN + (kMinute - diting::schedule::rem_euclid(INT64_MIN, kMinute));
    const Value at_min{{"schedule", "cron"},
                       {"cron", "* * * * *"},
                       {"nowMs", INT64_MIN},
                       {"records", Value::array({Value{{"id", 1}, {"lastAttemptAt", 1}}})}};
    const auto answer = evaluate(at_min);
    REQUIRE(answer.has_value());
    CHECK(diting::json::equal((*answer)["due"], Value::array()));
    CHECK((*answer)["nextDueAt"] == Value(first_minute));
}

TEST_CASE("huge interval hours saturate instead of wrapping") {
    const int64_t now = civil_ms(2024, 1, 1, 12, 0);
    const Value base{{"schedule", "interval"},
                     {"intervalHours", INT64_MAX},
                     {"sinceMs", 0},
                     {"nowMs", now},
                     {"nowDay", floor_div(now, kDay)},
                     {"slots", Value::array()},
                     {"records", Value::array()}};
    const auto answer = evaluate_records(base, {{1, now - kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(INT64_MAX));
}

TEST_CASE("interval near max now saturates next time") {
    const int64_t now = INT64_MAX - 1'000;
    const Value base{{"schedule", "interval"},
                     {"intervalHours", 24},
                     {"sinceMs", 0},
                     {"nowMs", now},
                     {"nowDay", floor_div(now, kDay)},
                     {"slots", Value::array()},
                     {"records", Value::array()}};
    const auto answer = evaluate_records(base, {{1, now - kHour}});
    CHECK(diting::json::equal(answer["due"], Value::array()));
    CHECK(answer["nextDueAt"] == Value(INT64_MAX));
}

TEST_CASE("window near max now saturates next open") {
    const Value base{{"schedule", "window"},
                     {"windowStartMinutes", 120},
                     {"windowEndMinutes", 240},
                     {"nowMs", INT64_MAX},
                     {"records", Value::array()}};
    const auto answer = evaluate_records(base, {{1, 0}});
    CHECK(answer["windowActive"] == Value(false));
    CHECK(answer["nextDueAt"] == Value(INT64_MAX));
}

TEST_CASE("ffi rejects unknown op and evaluates interval plan") {
    CHECK(!handle_operation(Value{{"op", "nope"}}).has_value());
    const Value request{
        {"op", "schedule.evaluate"},
        {"schedule", "interval"},
        {"intervalHours", 24},
        {"nowMs", 100 * kDay},
        {"nowDay", 100},
        {"records", Value::array({Value{{"id", 7}, {"lastAttemptAt", 0}}})},
    };
    const auto answer = handle_operation(request);
    REQUIRE(answer.has_value());
    CHECK(diting::json::equal((*answer)["due"], Value::array({7})));
}
