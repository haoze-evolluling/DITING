#include <doctest/doctest.h>

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <utility>
#include <vector>

#include "kernels/log/attr.hpp"
#include "kernels/log/health.hpp"
#include "kernels/log/stats.hpp"
#include "kernels/log/traffic.hpp"

using namespace diting::log;

namespace {

DnsInput dns_query(std::string domain) {
    DnsInput input;
    input.domain = std::move(domain);
    input.query_type = 1;
    return input;
}

FlowKey flow_key(int64_t local_port) {
    FlowKey key;
    key.protocol = 6;
    key.local_ip = "10.0.0.2";
    key.local_port = local_port;
    key.remote_ip = "1.2.3.4";
    key.remote_port = 443;
    return key;
}

TickRow traffic_row(int32_t uid, int64_t tx, int64_t rx, std::string package) {
    TickRow row;
    row.uid = uid;
    row.tx = tx;
    row.rx = rx;
    row.package = std::move(package);
    return row;
}

}  // namespace

TEST_CASE("log stats dns buckets follow the dashboard rules") {
    Stats stats;
    stats.record_dns(dns_query("example.com"));
    auto snapshot = stats.request_snapshot();
    CHECK(snapshot.total == 1);
    CHECK(snapshot.passed == 1);
    CHECK(snapshot.cached == 0);

    auto cached = dns_query("example.com");
    cached.cached = true;
    stats.record_dns(cached);
    snapshot = stats.request_snapshot();
    CHECK(snapshot.total == 2);
    CHECK(snapshot.passed == 2);
    CHECK(snapshot.cached == 1);

    auto blocked = dns_query("ads.example");
    blocked.blocked = true;
    stats.record_dns(blocked);
    CHECK(stats.request_snapshot().filtered == 1);

    auto rewritten = dns_query("example.com");
    rewritten.blocked_by = "rewrite=1.2.3.4";
    stats.record_dns(rewritten);
    snapshot = stats.request_snapshot();
    CHECK(snapshot.rewritten == 1);
    CHECK(snapshot.passed == 3);

    auto failed = dns_query("example.com");
    failed.error = "timeout";
    stats.record_dns(failed);
    CHECK(stats.request_snapshot().failed == 1);
}

TEST_CASE("log stats flows and blank domains are not queries") {
    Stats stats;
    auto connection = dns_query("example.com");
    connection.blocked_by = "connection";
    stats.record_dns(connection);
    auto firewall = dns_query("example.com");
    firewall.blocked_by = "firewall:3";
    stats.record_dns(firewall);
    auto no_type = dns_query("example.com");
    no_type.query_type = 0;
    stats.record_dns(no_type);
    stats.record_dns(dns_query("  "));
    stats.record_dns(dns_query("\u3000"));
    CHECK(stats.request_snapshot().total == 0);
}

TEST_CASE("log stats http outcomes map like the dart statuses") {
    Stats stats;
    for (const char* outcome : {"allowed", "rewritten", "blocked", "invalid"}) {
        stats.record_http(outcome);
    }
    for (const char* outcome :
         {"passthrough", "bypassed", "unsupported_protocol", "resource_bypass"}) {
        stats.record_http(outcome);
    }
    stats.record_http("error");
    stats.record_http("");
    const auto snapshot = stats.request_snapshot();
    CHECK(snapshot.total == 10);
    CHECK(snapshot.passed == 2);
    CHECK(snapshot.rewritten == 1);
    CHECK(snapshot.filtered == 2);
    CHECK(snapshot.failed == 2);
    CHECK(snapshot.cached == 0);
}

TEST_CASE("log stats rates need two ticks and a positive interval") {
    Stats stats;
    stats.tick_rate(1000, 2000, 10'000);
    CHECK(stats.rate_snapshot(10'000) == std::pair<int64_t, int64_t>{0, 0});
    stats.tick_rate(3000, 5000, 11'000);
    CHECK(stats.rate_snapshot(11'000) == std::pair<int64_t, int64_t>{3000, 5000});
    stats.tick_rate(6000, 10'000, 13'000);
    CHECK(stats.rate_snapshot(13'000) == std::pair<int64_t, int64_t>{3000, 5000});
    stats.tick_rate(9000, 15'000, 13'000);
    CHECK(stats.rate_snapshot(13'000) == std::pair<int64_t, int64_t>{3000, 5000});
    stats.reset_rate();
    CHECK(stats.rate_snapshot(13'000) == std::pair<int64_t, int64_t>{0, 0});
}

TEST_CASE("log stats a stale snapshot reads zero and idle ticks decay") {
    Stats stats;
    stats.tick_rate(100'000, 200'000, 10'000);
    stats.tick_rate(100'000, 200'000, 11'000);
    CHECK(stats.rate_snapshot(11'000) == std::pair<int64_t, int64_t>{100'000, 200'000});
    CHECK(stats.rate_snapshot(15'000) == std::pair<int64_t, int64_t>{0, 0});
    stats.tick_rate(0, 0, 12'000);
    CHECK(stats.rate_snapshot(12'000) == std::pair<int64_t, int64_t>{0, 0});
}

TEST_CASE("log stats a post idle tick is not divided by the whole gap") {
    Stats stats;
    stats.tick_rate(1, 1, 1'000);
    stats.tick_rate(100'000, 100'000, 61'000);
    CHECK(stats.rate_snapshot(61'000) == std::pair<int64_t, int64_t>{50'000, 50'000});
}

TEST_CASE("log stats a backward clock step drops the rate and rebases") {
    Stats stats;
    stats.tick_rate(1'000, 2'000, 10'000);
    stats.tick_rate(3'000, 5'000, 11'000);
    CHECK(stats.rate_snapshot(11'000) == std::pair<int64_t, int64_t>{3'000, 5'000});
    stats.tick_rate(4'000, 6'000, 10'500);
    CHECK(stats.rate_snapshot(10'500) == std::pair<int64_t, int64_t>{0, 0});
    stats.tick_rate(5'000, 7'000, 11'500);
    CHECK(stats.rate_snapshot(11'500) == std::pair<int64_t, int64_t>{5'000, 7'000});
}

TEST_CASE("log stats a snapshot from behind the last tick reads zero") {
    Stats stats;
    stats.tick_rate(1'000, 2'000, 10'000);
    stats.tick_rate(3'000, 5'000, 11'000);
    CHECK(stats.rate_snapshot(10'500) == std::pair<int64_t, int64_t>{0, 0});
    CHECK(stats.rate_snapshot(11'000) == std::pair<int64_t, int64_t>{3'000, 5'000});
}

TEST_CASE("log stats resetting requests keeps the rates") {
    Stats stats;
    stats.record_http("allowed");
    stats.tick_rate(1, 1, 1);
    stats.tick_rate(10, 10, 2);
    stats.reset_requests();
    CHECK(stats.request_snapshot() == RequestSnapshot{});
    CHECK(stats.rate_snapshot(2) == std::pair<int64_t, int64_t>{10'000, 10'000});
}

TEST_CASE("log stats wrapping rate arithmetic matches rust release") {
    Stats stats;
    stats.tick_rate(1, 1, 1);
    stats.tick_rate(INT64_MAX, 1, 2);
    CHECK(stats.rate_snapshot(2) == std::pair<int64_t, int64_t>{-1000, 1000});
}

TEST_CASE("log health the first failure of a window is reported then suppressed") {
    Health health;
    const auto line = health.on_dropped(3, DropReason::Overflow, "dns_log", 1'000'000);
    REQUIRE(line.has_value());
    CHECK(*line == "dropped 3 row(s) from dns_log (overflow)");
    CHECK(!health.on_dropped(2, DropReason::Overflow, "dns_log", 1'030'000).has_value());
    CHECK(!health.warn("stuck", std::nullopt, 1'059'999).has_value());
    const auto next = health.on_dropped(1, DropReason::Closed, "http_request_log", 1'060'000);
    REQUIRE(next.has_value());
    CHECK(*next == "dropped 1 row(s) from http_request_log (closed) (+2 suppressed in 60s)");
    const auto snapshot = health.snapshot();
    CHECK(snapshot.dropped_rows == 6);
    CHECK(snapshot.dropped_by_reason == std::array<int64_t, 4>{5, 0, 0, 1});
    CHECK(snapshot.last_drop == "http_request_log:closed");
    CHECK(snapshot.suppressed == 0);
}

TEST_CASE("log health zero rows count nothing") {
    Health health;
    CHECK(!health.on_dropped(0, DropReason::Overflow, "dns_log", 1).has_value());
    CHECK(!health.on_dropped(-5, DropReason::Overflow, "dns_log", 1).has_value());
    CHECK(health.snapshot() == HealthSnapshot{});
}

TEST_CASE("log health open failures keep the last cause") {
    Health health;
    const auto line = health.on_open_failure("unable to open diting_normal_logs_v2",
                                             "SQLiteDatabaseLockedException: locked",
                                             5'000'000);
    REQUIRE(line.has_value());
    CHECK(*line == "unable to open diting_normal_logs_v2");
    auto snapshot = health.snapshot();
    CHECK(snapshot.open_failures == 1);
    CHECK(snapshot.last_cause == "SQLiteDatabaseLockedException: locked");
    CHECK(!health.on_open_failure("unable to open diting_express_logs_v2", "IOException: gone",
                                  5'001'000)
               .has_value());
    snapshot = health.snapshot();
    CHECK(snapshot.last_cause == "IOException: gone");
    CHECK(snapshot.suppressed == 1);
}

TEST_CASE("log health every reason has its kotlin key and order") {
    CHECK(drop_reason_key(DropReason::Overflow) == "overflow");
    CHECK(drop_reason_key(DropReason::TableMissing) == "tableMissing");
    CHECK(drop_reason_key(DropReason::NoDatabase) == "noDatabase");
    CHECK(drop_reason_key(DropReason::Closed) == "closed");
    for (size_t index = 0; index < kDropReasons.size(); ++index) {
        CHECK(drop_reason_tag(kDropReasons[index]) == index);
        CHECK(drop_reason_from_tag(static_cast<uint8_t>(index)) ==
              std::optional<DropReason>(kDropReasons[index]));
    }
    CHECK(!drop_reason_from_tag(4).has_value());
}

TEST_CASE("log attr known uids live ten seconds and unknown ones two") {
    Attr attr;
    attr.store_uid(flow_key(1), 10001, 1'000);
    CHECK(attr.lookup_uid(flow_key(1), 10'999) == std::optional<int32_t>(10001));
    CHECK(!attr.lookup_uid(flow_key(1), 11'000).has_value());
    attr.store_uid(flow_key(2), kInvalidUid, 1'000);
    CHECK(attr.lookup_uid(flow_key(2), 2'999) == std::optional<int32_t>(kInvalidUid));
    CHECK(!attr.lookup_uid(flow_key(2), 3'000).has_value());
    attr.store_uid(flow_key(3), 0, 1'000);
    CHECK(attr.lookup_uid(flow_key(3), 2'500) == std::optional<int32_t>(0));
    CHECK(!attr.lookup_uid(flow_key(3), 3'001).has_value());
}

TEST_CASE("log attr an expired flow entry is still promoted") {
    Attr attr;
    for (int64_t port = 1; port <= static_cast<int64_t>(kFlowCacheCapacity); ++port) {
        attr.store_uid(flow_key(port), 10001, 0);
    }
    CHECK(!attr.lookup_uid(flow_key(1), 20'000).has_value());
    attr.store_uid(flow_key(0), 10001, 20'000);
    CHECK(attr.flow_len() == kFlowCacheCapacity);
    CHECK(!attr.lookup_uid(flow_key(2), 20'000).has_value());
    CHECK(attr.flow_len() == kFlowCacheCapacity);
}

TEST_CASE("log attr the flow cache evicts the least recently used entry") {
    Attr attr;
    for (int64_t port = 1; port <= static_cast<int64_t>(kFlowCacheCapacity); ++port) {
        attr.store_uid(flow_key(port), 10001, 0);
    }
    CHECK(attr.lookup_uid(flow_key(1), 1) == std::optional<int32_t>(10001));
    attr.store_uid(flow_key(0), 10001, 1);
    CHECK(attr.flow_len() == kFlowCacheCapacity);
    CHECK(!attr.lookup_uid(flow_key(2), 2).has_value());
    CHECK(attr.lookup_uid(flow_key(1), 2) == std::optional<int32_t>(10001));
}

TEST_CASE("log attr packages are cached without a ttl") {
    Attr attr;
    CHECK(attr.lookup_package(10001).kind == PackageLookup::Kind::Miss);
    attr.store_package(10001, "com.example");
    const auto hit = attr.lookup_package(10001);
    CHECK(hit.kind == PackageLookup::Kind::Hit);
    CHECK(hit.name == "com.example");
    attr.store_package(10002, "");
    CHECK(attr.lookup_package(10002).kind == PackageLookup::Kind::Miss);
    CHECK(attr.lookup_package(0).kind == PackageLookup::Kind::NotKnown);
    CHECK(attr.lookup_package(kInvalidUid).kind == PackageLookup::Kind::NotKnown);
    CHECK(attr.package_len() == 1);
}

TEST_CASE("log attr the package cache evicts past its capacity") {
    Attr attr;
    for (int32_t uid = 1; uid <= static_cast<int32_t>(kPackageCacheCapacity); ++uid) {
        attr.store_package(uid + 10'000, "com.example");
    }
    attr.store_package(60'000, "com.last");
    CHECK(attr.package_len() == kPackageCacheCapacity);
    CHECK(attr.lookup_package(10'001).kind == PackageLookup::Kind::Miss);
    const auto hit = attr.lookup_package(60'000);
    CHECK(hit.kind == PackageLookup::Kind::Hit);
    CHECK(hit.name == "com.last");
    attr.clear();
    CHECK(attr.package_len() == 0);
    CHECK(attr.flow_len() == 0);
}

TEST_CASE("log traffic deltas bucket by date and package") {
    Traffic traffic;
    const auto outcome = traffic.on_tick(
        "2026-01-01", {traffic_row(10001, 100, 200, "com.a"), traffic_row(10002, 10, 0, "com.b"),
                       traffic_row(10003, 5, 5, ""), traffic_row(0, 100, 100, "com.c"),
                       traffic_row(10004, 0, 0, "com.d"), traffic_row(10005, -1, 0, "com.e")});
    CHECK(outcome.tick_tx == 115);
    CHECK(outcome.tick_rx == 205);
    CHECK(!outcome.flush);
    CHECK(!outcome.dropped_date.has_value());
    const auto taken = traffic.take();
    REQUIRE(taken.size() == 1);
    CHECK(taken[0].first == "2026-01-01");
    const Bucket expected = {{"com.a", Delta{100, 200}}, {"com.b", Delta{10, 0}}};
    CHECK(taken[0].second == expected);
    CHECK(traffic.buffered_bytes() == 0);
    CHECK(traffic.take().empty());
}

TEST_CASE("log traffic a second tick merges into the same package") {
    Traffic traffic;
    traffic.on_tick("2026-01-01", {traffic_row(1, 10, 10, "com.a")});
    traffic.on_tick("2026-01-01", {traffic_row(1, 5, 7, "com.a")});
    const auto taken = traffic.take();
    CHECK(taken[0].second == Bucket{{"com.a", Delta{15, 17}}});
}

TEST_CASE("log traffic the flush threshold is strictly greater") {
    Traffic traffic;
    const int64_t chunk = kFlushThresholdBytes / 2;
    CHECK(!traffic.on_tick("d", {traffic_row(1, chunk, 0, "com.a")}).flush);
    CHECK(!traffic.on_tick("d", {traffic_row(1, chunk, 0, "com.a")}).flush);
    CHECK(traffic.on_tick("d", {traffic_row(1, 1, 0, "com.a")}).flush);
}

TEST_CASE("log traffic overflow drops the oldest date and keeps the newest") {
    Traffic traffic;
    const int64_t chunk = kMaxBufferedBytes / 2;
    traffic.on_tick("2026-01-01",
                    {traffic_row(1, chunk, 0, "com.a"), traffic_row(2, 0, 0, "com.b")});
    const auto outcome = traffic.on_tick("2026-01-02", {traffic_row(3, chunk, 1, "com.c")});
    CHECK(outcome.dropped_date == std::optional<std::string>("2026-01-01"));
    CHECK(outcome.dropped_packages == 1);
    const auto taken = traffic.take();
    REQUIRE(taken.size() == 1);
    CHECK(taken[0].first == "2026-01-02");
    CHECK(taken[0].second == Bucket{{"com.c", Delta{chunk, 1}}});
}

TEST_CASE("log traffic overflow keeps dropping until the buffer fits") {
    Traffic traffic;
    const int64_t chunk = kMaxBufferedBytes / 2 + 10;
    traffic.on_tick("2026-01-01", {traffic_row(1, 1, 0, "com.tiny")});
    traffic.on_tick("2026-01-02", {traffic_row(2, chunk, 0, "com.b")});
    const auto outcome = traffic.on_tick("2026-01-03", {traffic_row(3, chunk, 0, "com.c")});
    CHECK(outcome.dropped_date == std::optional<std::string>("2026-01-01"));
    CHECK(outcome.dropped_packages == 2);
    CHECK(traffic.buffered_bytes() == chunk);
    const auto taken = traffic.take();
    REQUIRE(taken.size() == 1);
    CHECK(taken[0].first == "2026-01-03");
}

TEST_CASE("log traffic a single date bucket is never dropped") {
    Traffic traffic;
    const int64_t chunk = kMaxBufferedBytes / 2;
    traffic.on_tick("d", {traffic_row(1, chunk, 0, "com.a")});
    const auto outcome = traffic.on_tick("d", {traffic_row(1, chunk, 0, "com.b")});
    CHECK(!outcome.dropped_date.has_value());
    CHECK(traffic.take()[0].second.size() == 2);
}

TEST_CASE("log traffic requeue merges back under the original date") {
    Traffic traffic;
    traffic.on_tick("2026-01-01", {traffic_row(1, 10, 10, "com.a")});
    const auto taken = traffic.take();
    CHECK(traffic.buffered_bytes() == 0);
    traffic.on_tick("2026-01-01", {traffic_row(1, 1, 1, "com.a")});
    traffic.requeue(taken);
    CHECK(traffic.buffered_bytes() == 22);
    const auto again = traffic.take();
    REQUIRE(again.size() == 1);
    CHECK(again[0].second == Bucket{{"com.a", Delta{11, 11}}});
}

TEST_CASE("log traffic a failed write backs off from two seconds to a minute") {
    Traffic traffic;
    CHECK(!traffic.in_backoff(0));
    CHECK(traffic.backoff(1'000) == kTrafficMinBackoffMs);
    CHECK(traffic.in_backoff(2'999));
    CHECK(!traffic.in_backoff(3'000));
    CHECK(traffic.backoff(3'000) == 4'000);
    for (const int64_t now : {10'000, 20'000, 40'000, 80'000}) {
        traffic.backoff(now);
    }
    CHECK(traffic.backoff(90'000) == kTrafficMaxBackoffMs);
    traffic.reset_backoff();
    CHECK(!traffic.in_backoff(90'000));
    CHECK(traffic.backoff(100'000) == kTrafficMinBackoffMs);
}

TEST_CASE("log traffic clear reports the lost rows") {
    Traffic traffic;
    traffic.on_tick("d", {traffic_row(1, 1, 1, "com.a"), traffic_row(2, 1, 1, "com.b")});
    traffic.on_tick("d2", {traffic_row(3, 1, 1, "com.c")});
    CHECK(traffic.clear() == 3);
    CHECK(traffic.take().empty());
}

TEST_CASE("log traffic backoff saturates at the clock edge") {
    Traffic traffic;
    CHECK(traffic.backoff(INT64_MAX) == kTrafficMinBackoffMs);
    CHECK(!traffic.in_backoff(INT64_MAX));
    CHECK(traffic.in_backoff(-1));
}
