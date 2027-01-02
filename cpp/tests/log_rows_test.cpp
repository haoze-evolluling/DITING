#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "kernels/log/crash.hpp"
#include "kernels/log/payload.hpp"
#include "kernels/log/retention.hpp"
#include "kernels/log/row.hpp"

using namespace diting::log;

namespace {

std::string_view view(const std::vector<uint8_t>& bytes) {
    if (bytes.empty()) {
        return {};
    }
    return std::string_view(reinterpret_cast<const char*>(bytes.data()), bytes.size());
}

void read_all(Reader& reader) {
    CHECK(reader.u8() == std::optional<uint8_t>(7));
    CHECK(reader.u32() == std::optional<uint32_t>(4));
    CHECK(reader.i32() == std::optional<int32_t>(-4));
    CHECK(reader.f64() == std::optional<double>(1.5));
    const auto blob = reader.blob();
    REQUIRE(blob.has_value());
    CHECK(*blob == std::string_view("\x01\x02\x03", 3));
    CHECK(reader.string() == std::optional<std::string>("example.com"));
}

DnsInput dns_input(std::string domain) {
    DnsInput input;
    input.domain = std::move(domain);
    return input;
}

}  // namespace

TEST_CASE("log payload round trips and rejects drift") {
    Writer writer;
    writer.u8(7);
    writer.u32(4);
    writer.i32(-4);
    writer.f64(1.5);
    writer.blob(std::string_view("\x01\x02\x03", 3));
    writer.string("example.com");
    const auto payload = std::move(writer).into_vec();

    Reader reader(view(payload));
    read_all(reader);
    CHECK(reader.finish());

    auto padded = payload;
    padded.push_back(0);
    Reader padded_reader(view(padded));
    read_all(padded_reader);
    CHECK(!padded_reader.finish());

    Reader truncated(view(payload).substr(0, payload.size() - 2));
    CHECK(truncated.u8().has_value());
    CHECK(truncated.u32().has_value());
    CHECK(truncated.i32().has_value());
    CHECK(truncated.f64().has_value());
    CHECK(truncated.blob().has_value());
    CHECK(!truncated.string().has_value());
}

TEST_CASE("log payload encodes big endian integers and validates utf8") {
    Writer writer;
    writer.u16(0x1234);
    writer.i64(0x0102030405060708LL);
    writer.string("ok");
    const auto payload = std::move(writer).into_vec();
    REQUIRE(payload.size() == 2 + 8 + 4 + 2);
    CHECK(payload[0] == 0x12);
    CHECK(payload[1] == 0x34);
    CHECK(payload[2] == 0x01);
    CHECK(payload[9] == 0x08);
    Reader reader(view(payload));
    CHECK(reader.u16() == std::optional<uint16_t>(0x1234));
    CHECK(reader.i64() == std::optional<int64_t>(0x0102030405060708LL));
    CHECK(reader.string() == std::optional<std::string>("ok"));
    CHECK(reader.finish());

    Writer bad;
    bad.u32(1);
    bad.u8(0xFF);
    Reader bad_reader(view(std::move(bad).into_vec()));
    CHECK(!bad_reader.string().has_value());
    CHECK(!bad_reader.text().has_value());

    Writer huge;
    huge.u32(0xFFFFFFFFu);
    Reader huge_reader(view(std::move(huge).into_vec()));
    CHECK(!huge_reader.blob().has_value());

    Writer blob_writer;
    blob_writer.write_blob([](Writer& inner) { inner.string("nested"); });
    const auto blob_payload = std::move(blob_writer).into_vec();
    Reader blob_reader(view(blob_payload));
    const auto nested = blob_reader.blob();
    REQUIRE(nested.has_value());
    Reader nested_reader(*nested);
    CHECK(nested_reader.string() == std::optional<std::string>("nested"));
    CHECK(nested_reader.finish());
    CHECK(blob_reader.finish());

    Reader rest_reader("abc");
    CHECK(rest_reader.rest() == "abc");
    CHECK(rest_reader.finish());
    CHECK(rest_reader.u8() == std::nullopt);
}

TEST_CASE("log rows dns result follows the error rewrite block order") {
    auto input = dns_input("example.com");
    CHECK(dns_result(input) == DnsResult::Passed);
    input.blocked = true;
    CHECK(dns_result(input) == DnsResult::Blocked);
    input.blocked_by = "rewrite=1.2.3.4";
    CHECK(dns_result(input) == DnsResult::Rewritten);
    input.error = "timeout";
    CHECK(dns_result(input) == DnsResult::Error);
    input.error = "  ";
    CHECK(dns_result(input) == DnsResult::Rewritten);
    input.error = "\u3000";
    CHECK(dns_result(input) == DnsResult::Rewritten);
}

TEST_CASE("log rows dns builds the message in the kotlin order") {
    DnsInput input;
    input.timestamp = 1'700'000'000'123;
    input.domain = "Ads.Example.COM";
    input.query_type = 1;
    input.blocked = true;
    input.blocked_by = "sub_42,firewall:3";
    input.cached = true;
    input.app = "com.example.app";
    input.resolved = "1.2.3.4";
    input.elapsed_ms = 12;
    const auto row = dns_row(input, LogMode::All, 5);
    REQUIRE(row.has_value());
    CHECK(row->timestamp == 1'700'000'000'123);
    CHECK(row->query_name == "ads.example.com");
    CHECK(row->result == DnsResult::Blocked);
    CHECK(row->message ==
          std::optional<std::string>(
              "app=com.example.app, resolved=1.2.3.4, blocked_by=sub_42,firewall:3, elapsed=12ms"));
    CHECK(row->block_subscription_id == std::optional<int64_t>(42));
    CHECK(row->package_name == std::optional<std::string>("com.example.app"));

    const auto bare = dns_input("example.com");
    const auto bare_row = dns_row(bare, LogMode::All, 777);
    REQUIRE(bare_row.has_value());
    CHECK(bare_row->timestamp == 777);
    CHECK(!bare_row->message.has_value());
    CHECK(!bare_row->package_name.has_value());
}

TEST_CASE("log rows dns mode filter only hides passed rows") {
    const auto passed = dns_input("example.com");
    CHECK(!dns_row(passed, LogMode::BlockedAndErrors, 0).has_value());
    auto blocked = passed;
    blocked.blocked = true;
    CHECK(dns_row(blocked, LogMode::BlockedAndErrors, 0).has_value());
    CHECK(dns_row(blocked, LogMode::Off, 0).has_value());
    CHECK(!dns_row(dns_input("   "), LogMode::All, 0).has_value());
    CHECK(!dns_row(dns_input("\u3000"), LogMode::All, 0).has_value());
}

TEST_CASE("log rows dns message clamps durations and keeps unicode lowercasing") {
    DnsInput input = dns_input("ÄÖÜΣ Example.COM");
    input.elapsed_ms = -5;
    input.ttl = -1;
    const auto row = dns_row(input, LogMode::All, 1);
    REQUIRE(row.has_value());
    CHECK(row->query_name == "äöüς example.com");
    CHECK(row->duration_ms == 0);
    CHECK(row->ttl == 0);
    CHECK(!row->message.has_value());

    input.elapsed_ms = 5;
    input.error = "\u3000";
    input.app = "\u00a0";
    input.resolved = "r";
    input.blocked_by = "b";
    const auto row2 = dns_row(input, LogMode::All, 1);
    REQUIRE(row2.has_value());
    CHECK(row2->message ==
          std::optional<std::string>("resolved=r, blocked_by=b, elapsed=5ms"));
    CHECK(!row2->package_name.has_value());
}

TEST_CASE("log rows subscription ids come from the first sub token") {
    CHECK(subscription_id("sub_7") == std::optional<int64_t>(7));
    CHECK(subscription_id("firewall:1, sub_9 ") == std::optional<int64_t>(9));
    CHECK(!subscription_id("sub_").has_value());
    CHECK(subscription_id("sub_abc,sub_3") == std::optional<int64_t>(3));
    CHECK(!subscription_id("").has_value());
    CHECK(!subscription_id("sub_99999999999999999999").has_value());
    CHECK(subscription_id("conn:host:sub_5") == std::optional<int64_t>(5));
    CHECK(subscription_id("conn:host:sub_5, sub_9") == std::optional<int64_t>(5));
    CHECK(!subscription_id("conn:host:ads.example.com").has_value());
    CHECK(!subscription_id("firewall:uid_blocked").has_value());
    CHECK(subscription_id("sub_+12") == std::optional<int64_t>(12));
    CHECK(subscription_id("sub_-7") == std::optional<int64_t>(-7));
    CHECK(!subscription_id("sub_+").has_value());
    CHECK(!subscription_id("sub_ 5").has_value());
    CHECK(subscription_id("sub_9223372036854775807") ==
          std::optional<int64_t>(9223372036854775807LL));
    CHECK(subscription_id("sub_-9223372036854775808") ==
          std::optional<int64_t>(INT64_MIN));
    CHECK(!subscription_id("sub_9223372036854775808").has_value());
}

TEST_CASE("log rows connection layer rule block keeps its subscription") {
    DnsInput input = dns_input("ads.example.com");
    input.blocked = true;
    input.blocked_by = "conn:host:sub_5";
    const auto row = dns_row(input, LogMode::All, 0);
    REQUIRE(row.has_value());
    CHECK(row->result == DnsResult::Blocked);
    CHECK(row->block_subscription_id == std::optional<int64_t>(5));
}

TEST_CASE("log rows http defaults blanks and honours the pass through filter") {
    HttpInput input;
    input.package_name = "  ";
    input.matched_rule = "  ";
    const auto row = http_row(input, LogMode::All, 9);
    REQUIRE(row.has_value());
    CHECK(row->package_name == "unknown");
    CHECK(!row->authority.has_value());
    CHECK(row->outcome == "error");
    CHECK(!row->matched_rule.has_value());
    CHECK(!row->block_subscription_id.has_value());

    const HttpInput blank_outcome;
    CHECK(http_row(blank_outcome, LogMode::BlockedAndErrors, 0).has_value());
    HttpInput allowed;
    allowed.outcome = "allowed";
    CHECK(!http_row(allowed, LogMode::BlockedAndErrors, 0).has_value());
    CHECK(http_row(allowed, LogMode::All, 0).has_value());
    CHECK(!http_row(allowed, LogMode::Off, 0).has_value());
    HttpInput cased;
    cased.outcome = "Allowed";
    CHECK(http_row(cased, LogMode::BlockedAndErrors, 0).has_value());
    HttpInput passthrough;
    passthrough.outcome = "passthrough";
    CHECK(!http_row(passthrough, LogMode::BlockedAndErrors, 0).has_value());
}

TEST_CASE("log rows http domain rule blocks are attributed to their subscription") {
    HttpInput blocked;
    blocked.package_name = "com.app";
    blocked.authority = "ads.example.com";
    blocked.protocol = "https";
    blocked.outcome = "blocked";
    blocked.matched_rule = "sub_12";
    const auto row = http_row(blocked, LogMode::All, 0);
    REQUIRE(row.has_value());
    CHECK(row->outcome == "blocked");
    CHECK(row->block_subscription_id == std::optional<int64_t>(12));

    HttpInput by_request_rule = blocked;
    by_request_rule.matched_rule = "||ads^";
    const auto rule_row = http_row(by_request_rule, LogMode::All, 0);
    REQUIRE(rule_row.has_value());
    CHECK(!rule_row->block_subscription_id.has_value());
    CHECK(normalized_outcome("  ") == "error");
    CHECK(optional_text("  p1  ") == std::optional<std::string>("  p1  "));
    CHECK(!optional_text("\u3000").has_value());
}

TEST_CASE("log rows race keeps zero elapsed as null") {
    RaceInput input;
    input.query_name = " Example.COM ";
    input.query_type = 28;
    input.strategy = "smart_prediction";
    input.provider_count = 3;
    input.success = true;
    input.elapsed_ms = 40;
    input.selected_provider_id = "p1";
    input.selected_elapsed_ms = 0;
    input.winner_provider_id = "";
    input.winner_elapsed_ms = 12;
    const auto row = race_row(input, 100);
    REQUIRE(row.has_value());
    CHECK(row->query_name == " example.com ");
    CHECK(!row->selected_elapsed_ms.has_value());
    CHECK(row->winner_elapsed_ms == std::optional<int64_t>(12));
    CHECK(!row->winner_provider_id.has_value());
    CHECK(!row->message.has_value());
    CHECK(!race_row(RaceInput{}, 0).has_value());
}

TEST_CASE("log rows bootstrap falls back to the raw id") {
    BootstrapInput input;
    input.ip_name = "Cloudflare";
    input.ip = "1.1.1.1";
    input.host = "DNS.Google";
    input.success = true;
    input.elapsed_ms = 7;
    const auto row = bootstrap_row(input, 0);
    REQUIRE(row.has_value());
    CHECK(row->ip_id == "unknown");
    CHECK(row->ip_name == "Cloudflare");
    CHECK(row->host == "dns.google");
    CHECK(!row->message.has_value());

    BootstrapInput blank_id = input;
    blank_id.ip_name.clear();
    const auto blank_row = bootstrap_row(blank_id, 0);
    REQUIRE(blank_row.has_value());
    CHECK(blank_row->ip_name.empty());
    CHECK(!bootstrap_row(BootstrapInput{}, 0).has_value());
}

TEST_CASE("log retention missing settings take the defaults") {
    constexpr int64_t kNow = 1'700'000'000'000;
    const auto planned = retention_plan(StoredDays::absent(), StoredDays::absent(), kNow);
    CHECK(planned.log_days == kDefaultLogRetentionDays);
    CHECK(planned.traffic_days == kDefaultTrafficRetentionDays);
    CHECK(planned.log_cutoff_ms == kNow - 7 * kDayMs);
    CHECK(planned.traffic_cutoff_ms == kNow - 30 * kDayMs);
}

TEST_CASE("log retention stored windows are clamped into range") {
    constexpr int64_t kNow = 1'700'000'000'000;
    CHECK(retention_plan(StoredDays::with_value(0), StoredDays::with_value(0), kNow).log_days ==
          1);
    CHECK(retention_plan(StoredDays::with_value(-3), StoredDays::with_value(-3), kNow)
              .traffic_days == 1);
    CHECK(retention_plan(StoredDays::with_value(90), StoredDays::with_value(90), kNow).log_days ==
          30);
    CHECK(retention_plan(StoredDays::with_value(1000), StoredDays::with_value(1000), kNow)
              .traffic_days == 90);
    CHECK(retention_plan(StoredDays::with_value(14), StoredDays::with_value(60), kNow).log_days ==
          14);
    CHECK(retention_plan(StoredDays::with_value(INT32_MIN), StoredDays::with_value(INT32_MAX),
                         kNow)
              .traffic_days == 90);
}

TEST_CASE("log retention tables and batch size are the old ones") {
    CHECK(kPrunedTables ==
          std::array<std::string_view, 4>{"dns_log", "http_request_log", "dns_race_log",
                                          "bootstrap_log"});
    CHECK(kTrafficTable == "app_traffic_daily");
    CHECK(kRetentionBatchRows == 5000);
}

TEST_CASE("log crash only this packages blocks survive") {
    const std::vector<std::string> buffer = {
        "--------- beginning of crash",
        "FATAL EXCEPTION: main",
        "Process: com.haoze.diting, PID: 1",
        "java.lang.IllegalStateException",
        "--------- beginning of crash",
        "FATAL EXCEPTION: main",
        "Process: com.other.app, PID: 2",
        "--------- beginning of system",
        "*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***",
        "pid: 3, tid: 3, name: x  >>> com.haoze.diting <<<",
    };
    const std::vector<std::string> expected = {
        "--------- beginning of crash",
        "FATAL EXCEPTION: main",
        "Process: com.haoze.diting, PID: 1",
        "java.lang.IllegalStateException",
        "*** *** *** *** *** *** *** *** *** *** *** *** *** *** *** ***",
        "pid: 3, tid: 3, name: x  >>> com.haoze.diting <<<",
    };
    CHECK(select_crash_blocks(buffer, "com.haoze.diting") == expected);
}

TEST_CASE("log crash a buffer without a header is one block") {
    const std::vector<std::string> buffer = {"first", "second com.haoze.diting"};
    CHECK(select_crash_blocks(buffer, "com.haoze.diting") == buffer);
    CHECK(select_crash_blocks(buffer, "com.other.app").empty());
    CHECK(select_crash_blocks({}, "com.haoze.diting").empty());
}

TEST_CASE("log crash a blank package matches every block") {
    const std::vector<std::string> buffer = {"a", "b", "c"};
    CHECK(select_crash_blocks(buffer, "") == buffer);
}
