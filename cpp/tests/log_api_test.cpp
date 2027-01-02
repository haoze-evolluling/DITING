#include <doctest/doctest.h>

#include <cstdint>
#include <limits>
#include <tuple>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "kernels/log/api.hpp"
#include "kernels/log/jni_common.hpp"
#include "kernels/log/payload.hpp"

using namespace diting::log;

namespace {

std::string_view bytes_view(const std::vector<uint8_t>& bytes) {
    if (bytes.empty()) {
        return {};
    }
    return std::string_view(reinterpret_cast<const char*>(bytes.data()), bytes.size());
}

std::optional<std::optional<std::string>> read_optional(Reader& reader) {
    const auto present = reader.u8();
    if (!present) return std::nullopt;
    if (*present == 0) return std::optional<std::optional<std::string>>(std::nullopt);
    if (*present == 1) {
        auto text = reader.string();
        if (!text) return std::nullopt;
        return std::optional<std::optional<std::string>>(std::move(*text));
    }
    return std::nullopt;
}

std::optional<std::optional<std::string>> some_text(std::string value) {
    return std::optional<std::optional<std::string>>(std::move(value));
}

std::optional<std::optional<std::string>> none_text() {
    return std::optional<std::optional<std::string>>(std::nullopt);
}

std::optional<std::optional<int64_t>> read_optional_i64(Reader& reader) {
    const auto present = reader.u8();
    if (!present) return std::nullopt;
    if (*present == 0) return std::optional<std::optional<int64_t>>(std::nullopt);
    if (*present == 1) {
        const auto value = reader.i64();
        if (!value) return std::nullopt;
        return std::optional<std::optional<int64_t>>(value);
    }
    return std::nullopt;
}

std::vector<std::vector<uint8_t>> split_rows(std::string_view payload) {
    Reader reader(payload);
    const auto count = reader.u32();
    REQUIRE(count.has_value());
    std::vector<std::vector<uint8_t>> rows;
    for (uint32_t index = 0; index < *count; ++index) {
        const auto blob = reader.blob();
        REQUIRE(blob.has_value());
        rows.emplace_back(blob->begin(), blob->end());
    }
    CHECK(reader.finish());
    return rows;
}

std::vector<uint8_t> two_row_dns_batch() {
    Writer writer;
    writer.u32(2);
    writer.i64(0);
    writer.string("Example.com");
    writer.i32(1);
    writer.u8(0);
    writer.string("");
    writer.string("");
    writer.u8(1);
    writer.string("com.app");
    writer.string("1.2.3.4");
    writer.i64(5);
    writer.i64(30);
    for (int index = 0; index < 6; ++index) {
        writer.string("");
    }
    writer.i64(100);
    writer.string("ads.example");
    writer.i32(1);
    writer.u8(1);
    writer.string("firewall:2");
    writer.string("");
    writer.u8(0);
    writer.string("");
    writer.string("");
    writer.i64(0);
    writer.i64(0);
    for (int index = 0; index < 6; ++index) {
        writer.string("");
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> race_input_payload(std::string_view query_name) {
    Writer writer;
    writer.string(query_name);
    writer.i32(28);
    writer.string("race");
    writer.i32(2);
    writer.u8(1);
    writer.i64(9);
    writer.string("p1");
    writer.i64(4);
    writer.string("");
    writer.i64(0);
    writer.u8(0);
    writer.u8(0);
    writer.string("");
    return std::move(writer).into_vec();
}

std::vector<uint8_t> bootstrap_input_payload(std::string_view host) {
    Writer writer;
    writer.string("cloudflare");
    writer.string("Cloudflare");
    writer.string("1.1.1.1");
    writer.string(host);
    writer.u8(1);
    writer.i64(12);
    writer.u8(0);
    writer.string("");
    return std::move(writer).into_vec();
}

std::vector<uint8_t> rows_payload(const std::vector<std::vector<uint8_t>>& rows) {
    Writer writer;
    writer.u32(static_cast<uint32_t>(rows.size()));
    for (const auto& row : rows) {
        writer.blob(bytes_view(row));
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> event_payload(std::string_view time, uint8_t level,
                                   std::string_view module, std::string_view code,
                                   const std::vector<std::pair<std::string, std::string>>& fields) {
    Writer writer;
    writer.string(time);
    writer.u8(level);
    writer.string(module);
    writer.string(code);
    writer.u32(static_cast<uint32_t>(fields.size()));
    for (const auto& [key, value] : fields) {
        writer.string(key);
        writer.string(value);
    }
    return std::move(writer).into_vec();
}

}  // namespace

TEST_CASE("log api http event answers nothing when the mode hides it") {
    Stats stats;
    Writer writer;
    writer.string("");
    writer.string("");
    writer.string("");
    writer.string("allowed");
    writer.string("");
    const auto payload = std::move(writer).into_vec();
    const auto hidden = api::http_event(stats, LogMode::BlockedAndErrors, bytes_view(payload), 1);
    REQUIRE(hidden.has_value());
    CHECK(hidden->empty());
    CHECK(stats.request_snapshot().passed == 1);

    const auto all = api::http_event(stats, LogMode::All, bytes_view(payload), 1);
    REQUIRE(all.has_value());
    Reader reader(bytes_view(*all));
    CHECK(reader.i64() == std::optional<int64_t>(1));
    CHECK(reader.string() == std::optional<std::string>("unknown"));
    CHECK(read_optional(reader) == none_text());
    CHECK(reader.string() == std::optional<std::string>(""));
    CHECK(reader.string() == std::optional<std::string>("allowed"));
    CHECK(read_optional(reader) == none_text());
    CHECK(read_optional_i64(reader) == std::optional<std::optional<int64_t>>(std::nullopt));
    CHECK(reader.finish());
}

TEST_CASE("log api http event batch classifies and enqueues in one pass") {
    Stats stats;
    Queue queue(kHttpSettings);
    Writer writer;
    writer.u32(2);
    for (const auto& [outcome, authority] :
         std::vector<std::pair<std::string, std::string>>{{"allowed", "a.test"},
                                                          {"blocked", "b.test"}}) {
        writer.string("com.app");
        writer.string(authority);
        writer.string("https");
        writer.string(outcome);
        writer.string("");
    }
    const auto payload = std::move(writer).into_vec();
    const auto answer =
        api::http_event_batch(stats, queue, LogMode::All, bytes_view(payload), 5);
    REQUIRE(answer.has_value());
    {
        Reader reader(bytes_view(*answer));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(kHttpSettings.flush_interval_ms));
        CHECK(reader.finish());
    }
    CHECK(queue.pending_len() == 2);
    CHECK(stats.request_snapshot().total == 2);

    Stats filtered_stats;
    Queue filtered_queue(kHttpSettings);
    const auto filtered = api::http_event_batch(filtered_stats, filtered_queue,
                                                LogMode::BlockedAndErrors, bytes_view(payload), 5);
    REQUIRE(filtered.has_value());
    {
        Reader reader(bytes_view(*filtered));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(kHttpSettings.flush_interval_ms));
        CHECK(reader.finish());
    }
    CHECK(filtered_queue.pending_len() == 1);
    CHECK(filtered_stats.request_snapshot().total == 2);

    Writer hidden;
    hidden.u32(1);
    hidden.string("com.app");
    hidden.string("a.test");
    hidden.string("https");
    hidden.string("allowed");
    hidden.string("");
    const auto hidden_payload = std::move(hidden).into_vec();
    const auto off = api::http_event_batch(filtered_stats, filtered_queue, LogMode::Off,
                                           bytes_view(hidden_payload), 5);
    REQUIRE(off.has_value());
    CHECK(*off == std::vector<uint8_t>{1});
    CHECK(filtered_stats.request_snapshot().total == 3);
}

TEST_CASE("log api race and bootstrap batches enqueue without a round trip") {
    Writer race;
    race.u32(2);
    for (const char* name : {"a.test", "  "}) {
        race.string(name);
        race.i32(28);
        race.string("race");
        race.i32(2);
        race.u8(1);
        race.i64(9);
        race.string("p1");
        race.i64(4);
        race.string("");
        race.i64(0);
        race.u8(0);
        race.u8(0);
        race.string("");
    }
    const auto race_payload = std::move(race).into_vec();
    Queue queue(kLogTableSettings);
    const auto race_answer = api::race_batch_submit(queue, bytes_view(race_payload), 3);
    REQUIRE(race_answer.has_value());
    {
        Reader reader(bytes_view(*race_answer));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(kLogTableSettings.flush_interval_ms));
        CHECK(reader.finish());
    }
    CHECK(queue.pending_len() == 1);

    Writer bootstrap;
    bootstrap.u32(2);
    for (const char* host : {"dns.example", ""}) {
        bootstrap.string("cloudflare");
        bootstrap.string("Cloudflare");
        bootstrap.string("1.1.1.1");
        bootstrap.string(host);
        bootstrap.u8(1);
        bootstrap.i64(12);
        bootstrap.u8(0);
        bootstrap.string("");
    }
    const auto bootstrap_payload = std::move(bootstrap).into_vec();
    const auto bootstrap_answer = api::bootstrap_batch_submit(queue, bytes_view(bootstrap_payload), 3);
    REQUIRE(bootstrap_answer.has_value());
    {
        Reader reader(bytes_view(*bootstrap_answer));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(kLogTableSettings.flush_interval_ms));
        CHECK(reader.finish());
    }
    CHECK(queue.pending_len() == 2);
}

TEST_CASE("log api presence tags reject unknown values") {
    {
        Writer writer;
        writer.u8(2);
        writer.i32(0);
        writer.u8(0);
        writer.i32(0);
        writer.i64(0);
        CHECK(!api::retention_plan(bytes_view(std::move(writer).into_vec())).has_value());
    }
    {
        Writer writer;
        writer.u32(1);
        writer.string("runtime.log");
        writer.u8(2);
        writer.string("stamp");
        CHECK(!api::store_document(bytes_view(std::move(writer).into_vec())).has_value());
    }
    {
        Writer writer;
        writer.i32(1);
        writer.u8(4);
        writer.string("dns_log");
        CHECK(!api::decode_health_dropped(bytes_view(std::move(writer).into_vec())).has_value());
    }
}

TEST_CASE("log api off mode rejects invalid log text before counting the batch") {
    Stats stats;
    auto payload = two_row_dns_batch();
    payload.back() = 1;
    payload.push_back(0xFF);
    CHECK(!api::dns_batch(stats, LogMode::Off, bytes_view(payload), 7).has_value());
    CHECK(stats.request_snapshot().total == 0);
}

TEST_CASE("log api dns batch counts every row and keeps the mode filter") {
    Stats stats;
    const auto payload = two_row_dns_batch();
    const auto all = api::dns_batch(stats, LogMode::All, bytes_view(payload), 7);
    REQUIRE(all.has_value());
    const auto rows = split_rows(bytes_view(*all));
    REQUIRE(rows.size() == 2);
    {
        Reader reader(bytes_view(rows[0]));
        CHECK(reader.i64() == std::optional<int64_t>(7));
        CHECK(reader.string() == std::optional<std::string>("example.com"));
        CHECK(reader.i32() == std::optional<int32_t>(1));
        CHECK(reader.string() == std::optional<std::string>("PASSED"));
        CHECK(read_optional(reader) ==
              some_text("app=com.app, resolved=1.2.3.4, elapsed=5ms"));
        CHECK(reader.u8() == std::optional<uint8_t>(1));
        CHECK(read_optional_i64(reader) == std::optional<std::optional<int64_t>>(std::nullopt));
        CHECK(read_optional(reader) == some_text("com.app"));
        for (int index = 0; index < 6; ++index) {
            CHECK(reader.string() == std::optional<std::string>(""));
        }
        CHECK(reader.i64() == std::optional<int64_t>(5));
        CHECK(reader.i64() == std::optional<int64_t>(30));
        CHECK(reader.finish());
    }
    {
        Reader reader(bytes_view(rows[1]));
        CHECK(reader.i64() == std::optional<int64_t>(100));
        CHECK(reader.string() == std::optional<std::string>("ads.example"));
        CHECK(reader.i32() == std::optional<int32_t>(1));
        CHECK(reader.string() == std::optional<std::string>("BLOCKED"));
        CHECK(read_optional(reader) == some_text("blocked_by=firewall:2"));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(read_optional_i64(reader) == std::optional<std::optional<int64_t>>(std::nullopt));
        CHECK(read_optional(reader) == none_text());
        for (int index = 0; index < 6; ++index) {
            CHECK(reader.string() == std::optional<std::string>(""));
        }
        CHECK(reader.i64() == std::optional<int64_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(0));
        CHECK(reader.finish());
    }
    CHECK(stats.request_snapshot().total == 1);
    CHECK(stats.request_snapshot().passed == 1);
    CHECK(stats.request_snapshot().cached == 1);

    const auto blocked_only = api::dns_batch(stats, LogMode::BlockedAndErrors, bytes_view(payload), 7);
    REQUIRE(blocked_only.has_value());
    const auto blocked_rows = split_rows(bytes_view(*blocked_only));
    REQUIRE(blocked_rows.size() == 1);
    {
        Reader reader(bytes_view(blocked_rows[0]));
        CHECK(reader.i64() == std::optional<int64_t>(100));
        CHECK(reader.string() == std::optional<std::string>("ads.example"));
    }
    CHECK(stats.request_snapshot().total == 2);

    const auto off = api::dns_batch(stats, LogMode::Off, bytes_view(payload), 7);
    REQUIRE(off.has_value());
    CHECK(*off == std::vector<uint8_t>{0, 0, 0, 0});
    CHECK(stats.request_snapshot().total == 3);
}

TEST_CASE("log api dns batch submit classifies and enqueues in one pass") {
    Stats stats;
    Queue queue(kLogTableSettings);
    const auto payload = two_row_dns_batch();
    const auto answer = api::dns_batch_submit(stats, queue, LogMode::All, bytes_view(payload), 5);
    REQUIRE(answer.has_value());
    {
        Reader reader(bytes_view(*answer));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(kLogTableSettings.flush_interval_ms));
        CHECK(reader.finish());
    }
    CHECK(queue.pending_len() == 2);
    CHECK(stats.request_snapshot().total == 1);

    const auto blocked =
        api::dns_batch_submit(stats, queue, LogMode::BlockedAndErrors, bytes_view(payload), 5);
    REQUIRE(blocked.has_value());
    CHECK(blocked->size() == 14);
    CHECK(queue.pending_len() == 3);
    CHECK(stats.request_snapshot().total == 2);

    const auto off = api::dns_batch_submit(stats, queue, LogMode::Off, bytes_view(payload), 5);
    REQUIRE(off.has_value());
    CHECK(*off == std::vector<uint8_t>{1});
    CHECK(queue.pending_len() == 3);
    CHECK(stats.request_snapshot().total == 3);
}

TEST_CASE("log api retention payload carries the tables and the batch size") {
    Writer writer;
    writer.u8(0);
    writer.i32(0);
    writer.u8(1);
    writer.i32(60);
    writer.i64(1'000 * kDayMs);
    const auto payload = api::retention_plan(bytes_view(std::move(writer).into_vec()));
    REQUIRE(payload.has_value());
    Reader reader(bytes_view(*payload));
    CHECK(reader.i32() == std::optional<int32_t>(7));
    CHECK(reader.i64() == std::optional<int64_t>(993 * kDayMs));
    CHECK(reader.i32() == std::optional<int32_t>(60));
    CHECK(reader.i64() == std::optional<int64_t>(940 * kDayMs));
    CHECK(reader.u32() == std::optional<uint32_t>(4));
    CHECK(reader.string() == std::optional<std::string>("dns_log"));
    CHECK(reader.string() == std::optional<std::string>("http_request_log"));
    CHECK(reader.string() == std::optional<std::string>("dns_race_log"));
    CHECK(reader.string() == std::optional<std::string>("bootstrap_log"));
    CHECK(reader.string() == std::optional<std::string>("app_traffic_daily"));
    CHECK(reader.i64() == std::optional<int64_t>(5'000));
    CHECK(reader.finish());
}

TEST_CASE("log api crash selection round trips") {
    Writer writer;
    writer.string("com.haoze.diting");
    writer.u32(3);
    writer.string("keep com.haoze.diting");
    writer.string("--------- beginning of crash");
    writer.string("drop com.other.app");
    const auto payload = api::crash_select(bytes_view(std::move(writer).into_vec()));
    REQUIRE(payload.has_value());
    Reader reader(bytes_view(*payload));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.string() == std::optional<std::string>("keep com.haoze.diting"));
    CHECK(reader.finish());
}

TEST_CASE("log api queue submit answers the overflow and the flush delay") {
    Queue queue(kLogTableSettings);
    Writer single;
    single.blob(std::string_view("first"));
    const auto answer = api::queue_submit(queue, bytes_view(std::move(single).into_vec()), 0);
    REQUIRE(answer.has_value());
    Reader reader(bytes_view(*answer));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(0));
    CHECK(reader.u8() == std::optional<uint8_t>(0));
    CHECK(reader.i64() == std::optional<int64_t>(kLogTableSettings.flush_interval_ms));
    CHECK(reader.finish());
}

TEST_CASE("log api queue submit many queues every row with one answer") {
    Queue queue(kLogTableSettings);
    std::vector<std::vector<uint8_t>> rows;
    for (size_t index = 0; index < kLogTableSettings.batch_size; ++index) {
        Writer row_writer;
        row_writer.string(std::to_string(index));
        rows.push_back(std::move(row_writer).into_vec());
    }
    const auto payload = rows_payload(rows);
    const auto answer = api::queue_submit_many(queue, bytes_view(payload), 0);
    REQUIRE(answer.has_value());
    {
        Reader reader(bytes_view(*answer));
        CHECK(reader.u8() == std::optional<uint8_t>(1));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.u8() == std::optional<uint8_t>(1));
        CHECK(reader.i64() == std::optional<int64_t>(0));
        CHECK(reader.finish());
    }
    CHECK(queue.pending_len() == kLogTableSettings.batch_size);

    const auto taken = api::queue_take(queue);
    Reader reader(bytes_view(taken));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(kLogTableSettings.batch_size));
    std::vector<std::vector<uint8_t>> blobs;
    for (size_t index = 0; index < kLogTableSettings.batch_size; ++index) {
        const auto blob = reader.blob();
        REQUIRE(blob.has_value());
        blobs.emplace_back(blob->begin(), blob->end());
    }
    CHECK(blobs.front() == rows.front());
    CHECK(blobs.back() == rows.back());
    CHECK(reader.finish());
}

TEST_CASE("log api queue submit many rejects drift and a closed queue") {
    Queue queue(kLogTableSettings);
    CHECK(!api::queue_submit_many(queue, std::string_view("\0\0\0\x01", 4), 0).has_value());
    queue.mark_closed();
    Writer row;
    row.string("a");
    const auto payload = rows_payload({std::move(row).into_vec()});
    const auto answer = api::queue_submit_many(queue, bytes_view(payload), 0);
    REQUIRE(answer.has_value());
    CHECK(*answer == std::vector<uint8_t>{0});
    CHECK(queue.pending_len() == 0);
}

TEST_CASE("log api queue take answers the rows and requeue takes them alone") {
    Queue queue(kHttpSettings);
    for (int index = 0; index < 3; ++index) {
        Writer row;
        row.string(std::to_string(index));
        Writer single;
        single.blob(bytes_view(std::move(row).into_vec()));
        const auto answer = api::queue_submit(queue, bytes_view(std::move(single).into_vec()), 0);
        REQUIRE(answer.has_value());
    }
    const auto taken = api::queue_take(queue);
    {
        Reader reader(bytes_view(taken));
        CHECK(reader.u8() == std::optional<uint8_t>(1));
        CHECK(reader.u32() == std::optional<uint32_t>(3));
        for (int index = 0; index < 3; ++index) {
            const auto blob = reader.blob();
            REQUIRE(blob.has_value());
            Reader row_reader(*blob);
            CHECK(row_reader.string() == std::optional<std::string>(std::to_string(index)));
        }
        CHECK(reader.finish());
    }
    const auto taken_rows = split_rows(bytes_view(taken).substr(1));
    const auto requeue = rows_payload(taken_rows);
    CHECK(api::queue_requeue(queue, bytes_view(requeue)) == std::optional<uint32_t>(0));
    CHECK(queue.pending_len() == 3);
    CHECK(api::queue_take(queue) == taken);
}

TEST_CASE("log api an empty queue answers a clear status") {
    Queue queue(kLogTableSettings);
    CHECK(api::queue_take(queue) == std::vector<uint8_t>{0});
}

TEST_CASE("log api a closed queue answers no acceptance") {
    Queue queue(kLogTableSettings);
    queue.mark_closed();
    Writer writer;
    writer.blob(std::string_view("row"));
    const auto answer = api::queue_submit(queue, bytes_view(std::move(writer).into_vec()), 0);
    REQUIRE(answer.has_value());
    CHECK(*answer == std::vector<uint8_t>{0});
}

TEST_CASE("log api queue drift is a failed decode") {
    Queue queue(kLogTableSettings);
    CHECK(!api::queue_submit(queue, std::string_view("\0\0\0\x04\x01", 5), 0).has_value());
    Writer writer;
    writer.blob(std::string_view("row"));
    auto padded = std::move(writer).into_vec();
    padded.push_back(0);
    CHECK(!api::queue_submit(queue, bytes_view(padded), 0).has_value());
    CHECK(!api::queue_requeue(queue, std::string_view("\0\0\0\x01", 4)).has_value());
}

TEST_CASE("log api the settings tags are the two writers") {
    CHECK(api::queue_settings(0) == std::optional<QueueSettings>(kLogTableSettings));
    CHECK(api::queue_settings(1) == std::optional<QueueSettings>(kHttpSettings));
    CHECK(!api::queue_settings(2).has_value());
}

TEST_CASE("log api the index filters sorts and counts the survivors") {
    Writer writer;
    writer.u32(3);
    for (const auto& [name, modified, length] :
         std::vector<std::tuple<std::string, int64_t, int64_t>>{
             {"a.log", 1, 10}, {".capture", 9, 1}, {"b.log", 3, 20}}) {
        writer.string(name);
        writer.i64(modified);
        writer.i64(length);
    }
    const auto answer = api::store_index(bytes_view(std::move(writer).into_vec()));
    REQUIRE(answer.has_value());
    Reader reader(bytes_view(*answer));
    CHECK(reader.u32() == std::optional<uint32_t>(2));
    CHECK(reader.u32() == std::optional<uint32_t>(2));
    CHECK(reader.string() == std::optional<std::string>("b.log"));
    CHECK(reader.i64() == std::optional<int64_t>(3));
    CHECK(reader.i64() == std::optional<int64_t>(20));
    CHECK(reader.string() == std::optional<std::string>("a.log"));
    CHECK(reader.i64() == std::optional<int64_t>(1));
    CHECK(reader.i64() == std::optional<int64_t>(10));
    CHECK(reader.finish());
}

TEST_CASE("log api the document payload round trips both outcomes") {
    {
        Writer writer;
        writer.u32(0);
        writer.string("");
        writer.string("stamp");
        const auto none = api::store_document(bytes_view(std::move(writer).into_vec()));
        REQUIRE(none.has_value());
        CHECK(*none == std::vector<uint8_t>{0});
    }
    Writer writer;
    writer.u32(2);
    writer.string("runtime-1.log");
    writer.u8(1);
    writer.string("body");
    writer.string("runtime-2.log");
    writer.u8(0);
    writer.string("crash block");
    writer.string("stamp");
    const auto answer = api::store_document(bytes_view(std::move(writer).into_vec()));
    REQUIRE(answer.has_value());
    Reader reader(bytes_view(*answer));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    const auto text = reader.string();
    REQUIRE(text.has_value());
    CHECK(text->find("(2 FILE(S))") != std::string::npos);
    CHECK(text->find("---- runtime-1.log ----\nbody") != std::string::npos);
    CHECK(text->find("(无法读取该文件)") != std::string::npos);
    CHECK(text->ends_with("---- 系统 crash 缓冲区 ----\ncrash block"));
    CHECK(reader.finish());
}

TEST_CASE("log api the capture plan carries the attempts and the cadence") {
    const auto plan = api::capture_plan(4242, 10123, false);
    Reader reader(bytes_view(plan));
    CHECK(reader.i64() == std::optional<int64_t>(1'000));
    CHECK(reader.u32() == std::optional<uint32_t>(2));
    CHECK(reader.u32() == std::optional<uint32_t>(5));
    for (const char* expected : {"logcat", "-v", "time", "--uid", "10123"}) {
        CHECK(reader.string() == std::optional<std::string>(expected));
    }
    CHECK(reader.u32() == std::optional<uint32_t>(3));
    for (const char* expected : {"logcat", "-v", "time"}) {
        CHECK(reader.string() == std::optional<std::string>(expected));
    }
    CHECK(reader.finish());
}

TEST_CASE("log api the event gate writes a line and the answer carries it") {
    Gate gate(Level::Info, 0);
    const auto payload = event_payload("2026-01-02 03:04:05.000", level_tag(Level::Warn),
                                       "service", "engine.stop", {{"reason", "user"}});
    const auto answer = api::runtime_event_line(gate, bytes_view(payload), 0);
    REQUIRE(answer.has_value());
    Reader reader(bytes_view(*answer));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    CHECK(reader.string() ==
          std::optional<std::string>("2026-01-02 03:04:05.000 WARN service engine.stop reason=user"));
    CHECK(reader.finish());
}

TEST_CASE("log api a filtered event answers with no line") {
    Gate gate(Level::Error, 0);
    const auto payload = event_payload("t", level_tag(Level::Info), "m", "c", {});
    const auto answer = api::runtime_event_line(gate, bytes_view(payload), 0);
    REQUIRE(answer.has_value());
    Reader reader(bytes_view(*answer));
    CHECK(reader.u8() == std::optional<uint8_t>(0));
    CHECK(reader.string() == std::optional<std::string>(""));
    CHECK(reader.finish());
}

TEST_CASE("log api an unknown level tag is drift") {
    Gate gate(Level::Debug, 0);
    const auto payload = event_payload("t", 9, "m", "c", {});
    CHECK(!api::runtime_event_line(gate, bytes_view(payload), 0).has_value());
}

TEST_CASE("log api one line answers the budget and the rotation") {
    Session session;
    Writer writer;
    writer.string("hello");
    const auto line = api::capture_line(session, bytes_view(std::move(writer).into_vec()));
    REQUIRE(line.has_value());
    {
        Reader reader(bytes_view(*line));
        CHECK(reader.i64() == std::optional<int64_t>(6));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.finish());
    }
    CHECK(session.written() == 6);

    const std::string filler(static_cast<size_t>(kMaxFileBytes - 8), 'x');
    Writer filler_writer;
    filler_writer.string(filler);
    const auto second = api::capture_line(session, bytes_view(std::move(filler_writer).into_vec()));
    REQUIRE(second.has_value());
    {
        Reader reader(bytes_view(*second));
        CHECK(reader.i64() == std::optional<int64_t>(kMaxFileBytes - 1));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
    }
    Writer last;
    last.string("y");
    const auto third = api::capture_line(session, bytes_view(std::move(last).into_vec()));
    REQUIRE(third.has_value());
    Reader reader(bytes_view(*third));
    CHECK(reader.i64() == std::optional<int64_t>(kMaxFileBytes + 1));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
}

TEST_CASE("log api the mirror payload pins the two columns") {
    const auto layout = api::mirror_layout();
    {
        Reader reader(bytes_view(layout));
        CHECK(reader.i64() == std::optional<int64_t>(200));
        CHECK(reader.i64() == std::optional<int64_t>(5'000));
        CHECK(reader.i64() == std::optional<int64_t>(10'000));
        CHECK(reader.finish());
    }
    Writer writer;
    writer.u32(1);
    writer.string("key");
    writer.string("example.com");
    writer.i32(1);
    writer.i32(1);
    writer.i64(1'000);
    writer.i64(301'000);
    writer.i64(2'000);
    writer.i64(7);
    writer.i64(300);
    writer.i32(45);
    const auto rows = api::mirror_rows(bytes_view(std::move(writer).into_vec()));
    REQUIRE(rows.has_value());
    Reader outer(bytes_view(*rows));
    CHECK(outer.u32() == std::optional<uint32_t>(1));
    const auto blob = outer.blob();
    REQUIRE(blob.has_value());
    Reader reader(*blob);
    CHECK(reader.string() == std::optional<std::string>("key"));
    CHECK(reader.string() == std::optional<std::string>("example.com"));
    CHECK(reader.i32() == std::optional<int32_t>(1));
    CHECK(reader.i32() == std::optional<int32_t>(1));
    CHECK(reader.i64() == std::optional<int64_t>(1'000));
    CHECK(reader.i64() == std::optional<int64_t>(301'000));
    CHECK(reader.i64() == std::optional<int64_t>(2'000));
    CHECK(reader.i64() == std::optional<int64_t>(7));
    CHECK(reader.i64() == std::optional<int64_t>(300));
    CHECK(reader.string() == std::optional<std::string>(""));
    CHECK(reader.blob() == std::optional<std::string_view>(""));
    CHECK(reader.i32() == std::optional<int32_t>(45));
    CHECK(reader.finish());
    CHECK(outer.finish());
}

TEST_CASE("log api runtime drift is a failed decode") {
    CHECK(!api::store_index(std::string_view("\0\0\0\x01", 4)).has_value());
    CHECK(!api::store_document(std::string_view("\0\0\0\x01", 4)).has_value());
    CHECK(!api::mirror_rows(std::string_view("\0\0\0\x01", 4)).has_value());
    Writer writer;
    writer.u32(1);
    writer.string("runtime.log");
    writer.u8(2);
    writer.string("stamp");
    CHECK(!api::store_document(bytes_view(std::move(writer).into_vec())).has_value());
}

TEST_CASE("log api invalid package in last tick row leaves traffic untouched") {
    Traffic traffic;
    Writer writer;
    writer.string("2026-01-01");
    writer.u32(2);
    for (const std::string_view package : {std::string_view("app"), std::string_view("\xFF", 1)}) {
        writer.i32(10001);
        writer.i64(10);
        writer.i64(20);
        writer.blob(package);
    }
    CHECK(!api::traffic_on_tick(traffic, bytes_view(std::move(writer).into_vec())).has_value());
    CHECK(traffic.take().empty());
}

TEST_CASE("log api traffic take and requeue share a layout") {
    Traffic traffic;
    Writer writer;
    writer.string("2026-01-01");
    writer.u32(1);
    writer.i32(10001);
    writer.i64(10);
    writer.i64(20);
    writer.string("com.a");
    const auto payload = api::traffic_on_tick(traffic, bytes_view(std::move(writer).into_vec()));
    REQUIRE(payload.has_value());
    {
        Reader reader(bytes_view(*payload));
        CHECK(reader.u8() == std::optional<uint8_t>(0));
        CHECK(reader.i64() == std::optional<int64_t>(10));
        CHECK(reader.i64() == std::optional<int64_t>(20));
        CHECK(reader.string() == std::optional<std::string>(""));
        CHECK(reader.u32() == std::optional<uint32_t>(0));
        CHECK(reader.finish());
    }
    const auto taken = api::traffic_take(traffic);
    CHECK(api::traffic_requeue(traffic, bytes_view(taken)));
    CHECK(traffic.buffered_bytes() == 30);
    CHECK(api::traffic_take(traffic) == taken);
}

TEST_CASE("log api the health snapshot carries its reason keys") {
    Health health;
    health.on_dropped(4, DropReason::TableMissing, "dns_log", 1'700'000'000'000);
    const auto payload = api::health_snapshot(health.snapshot());
    Reader reader(bytes_view(payload));
    CHECK(reader.i64() == std::optional<int64_t>(4));
    CHECK(reader.string() == std::optional<std::string>("overflow"));
    CHECK(reader.i64() == std::optional<int64_t>(0));
    CHECK(reader.string() == std::optional<std::string>("tableMissing"));
    CHECK(reader.i64() == std::optional<int64_t>(4));
    CHECK(reader.string() == std::optional<std::string>("noDatabase"));
    CHECK(reader.i64() == std::optional<int64_t>(0));
    CHECK(reader.string() == std::optional<std::string>("closed"));
    CHECK(reader.i64() == std::optional<int64_t>(0));
    CHECK(reader.string() == std::optional<std::string>("dns_log:tableMissing"));
    CHECK(reader.i64() == std::optional<int64_t>(0));
    CHECK(reader.i64() == std::optional<int64_t>(0));
    CHECK(reader.string() == std::optional<std::string>(""));
    CHECK(reader.finish());
}

TEST_CASE("log api warn answers a presence flag") {
    CHECK(api::warn_answer(std::nullopt) == std::vector<uint8_t>{0});
    const auto payload = api::warn_answer(std::optional<std::string>("dropped 1 row(s)"));
    Reader reader(bytes_view(payload));
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    CHECK(reader.string() == std::optional<std::string>("dropped 1 row(s)"));
    CHECK(reader.finish());
}

TEST_CASE("log api attr and traffic decoders reject malformed payloads") {
    Attr attr;
    Traffic traffic;
    CHECK(!api::attr_uid_store(attr, std::string_view(""), 1, 0));
    CHECK(!api::attr_uid_lookup(attr, std::string_view("\0\0\0\x04", 4), 0).has_value());
    CHECK(!api::traffic_requeue(traffic, std::string_view("")));
    CHECK(!api::traffic_on_tick(traffic, std::string_view("\0\0\0\x01", 4)).has_value());
    Stats empty_stats;
    Queue empty_queue(kHttpSettings);
    CHECK(!api::dns_batch(empty_stats, LogMode::All, std::string_view(""), 0).has_value());
    CHECK(!api::http_event_batch(empty_stats, empty_queue, LogMode::All, std::string_view(""), 0)
               .has_value());
    CHECK(!api::race_batch(std::string_view("\0\0\0\x01", 4), 0).has_value());
    CHECK(!api::bootstrap_batch(std::string_view("\0\0\0\x01", 4), 0).has_value());
    CHECK(!api::crash_select(std::string_view("")).has_value());
}

TEST_CASE("log jni a registered handle resolves the object") {
    const uint64_t handle = jni::queue_registry().emplace(kLogTableSettings);
    CHECK(handle != 0);
    const auto queue = jni::resolve_handle(jni::queue_registry(), static_cast<jlong>(handle));
    REQUIRE(queue);
    CHECK(queue->pending_len() == 0);
    jni::free_handle(jni::queue_registry(), static_cast<jlong>(handle));
}

TEST_CASE("log jni freed forged and reserved handles do not resolve") {
    const uint64_t handle = jni::queue_registry().emplace(kLogTableSettings);
    jni::free_handle(jni::queue_registry(), static_cast<jlong>(handle));
    CHECK(!jni::resolve_handle(jni::queue_registry(), static_cast<jlong>(handle)));
    jni::free_handle(jni::queue_registry(), static_cast<jlong>(handle));
    for (const jlong forged : {jlong{0}, jlong{-1}, std::numeric_limits<jlong>::min(),
                               std::numeric_limits<jlong>::max()}) {
        CHECK(!jni::resolve_handle(jni::queue_registry(), forged));
    }
}

TEST_CASE("log jni a locked handle mutates the registered gate") {
    const uint64_t handle =
        jni::gate_registry().emplace(Gate(Level::Error, 0));
    const auto gate = jni::resolve_handle(jni::gate_registry(), static_cast<jlong>(handle));
    REQUIRE(gate);
    gate->with_lock([](Gate& inner) { inner.set_min_level(Level::Debug); });
    const auto level = gate->with_lock([](Gate& inner) { return inner.min_level(); });
    CHECK(level == Level::Debug);
    jni::free_handle(jni::gate_registry(), static_cast<jlong>(handle));
    CHECK(!jni::resolve_handle(jni::gate_registry(), static_cast<jlong>(handle)));
}
