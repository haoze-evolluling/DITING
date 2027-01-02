#include <doctest/doctest.h>

#include <cstdint>
#include <optional>
#include <string>
#include <vector>

#include "kernels/log/queue.hpp"

using namespace diting::log;

namespace {

std::vector<uint8_t> queue_row(std::string_view name) {
    return std::vector<uint8_t>(name.begin(), name.end());
}

std::vector<std::string> row_names(const std::vector<std::vector<uint8_t>>& batch) {
    std::vector<std::string> names;
    names.reserve(batch.size());
    for (const auto& row : batch) {
        names.emplace_back(row.begin(), row.end());
    }
    return names;
}

}  // namespace

TEST_CASE("log queue a batch submit keeps the single row semantics") {
    Queue queue(kLogTableSettings);
    std::vector<std::vector<uint8_t>> rows;
    for (size_t index = 0; index < kLogTableSettings.batch_size - 1; ++index) {
        rows.push_back(queue_row(std::to_string(index)));
    }
    const auto submit = queue.submit_many(std::move(rows), 0);
    REQUIRE(submit.has_value());
    CHECK(!submit->batch_full);
    CHECK(submit->overflow == 0);
    CHECK(queue.pending_len() == kLogTableSettings.batch_size - 1);

    std::vector<std::vector<uint8_t>> last;
    last.push_back(queue_row("last"));
    const auto full = queue.submit_many(std::move(last), 0);
    REQUIRE(full.has_value());
    CHECK(full->batch_full);
    const auto taken = queue.take();
    REQUIRE(taken.has_value());
    const auto names = row_names(*taken);
    CHECK(names.front() == "0");
    CHECK(names.back() == "last");
}

TEST_CASE("log queue a batch submit reports every dropped row") {
    Queue queue(kHttpSettings);
    for (size_t index = 0; index < kHttpSettings.max_pending - 1; ++index) {
        CHECK(queue.submit(queue_row(std::to_string(index)), 0).has_value());
    }
    std::vector<std::vector<uint8_t>> batch;
    batch.push_back(queue_row("a"));
    batch.push_back(queue_row("b"));
    batch.push_back(queue_row("c"));
    const auto submit = queue.submit_many(std::move(batch), 0);
    REQUIRE(submit.has_value());
    CHECK(submit->overflow == 2);
    CHECK(queue.pending_len() == kHttpSettings.max_pending);
    const auto taken = queue.take();
    REQUIRE(taken.has_value());
    const auto names = row_names(*taken);
    CHECK(names.front() == "2");
    CHECK(names.back() == "c");
}

TEST_CASE("log queue a closed queue refuses a whole batch") {
    Queue queue(kHttpSettings);
    CHECK(queue.submit_many({}, 0).has_value());
    queue.mark_closed();
    std::vector<std::vector<uint8_t>> batch;
    batch.push_back(queue_row("a"));
    CHECK(!queue.submit_many(std::move(batch), 0).has_value());
    CHECK(queue.pending_len() == 0);
}

TEST_CASE("log queue a full batch flushes now and a small one waits for the timer") {
    Queue queue(kLogTableSettings);
    for (size_t index = 0; index < kLogTableSettings.batch_size - 1; ++index) {
        const auto submit = queue.submit(queue_row(std::to_string(index)), 0);
        REQUIRE(submit.has_value());
        CHECK(!submit->batch_full);
        CHECK(submit->flush_delay_ms(kLogTableSettings) == 1'000);
    }
    const auto submit = queue.submit(queue_row("last"), 0);
    REQUIRE(submit.has_value());
    CHECK(submit->batch_full);
    CHECK(submit->flush_delay_ms(kLogTableSettings) == 0);
    CHECK(queue.pending_len() == kLogTableSettings.batch_size);
}

TEST_CASE("log queue the http writer flushes every ten rows") {
    Queue queue(kHttpSettings);
    CHECK(queue.submit(queue_row("1"), 0)->flush_delay_ms(kHttpSettings) == 500);
    for (int index = 2; index < 10; ++index) {
        queue.submit(queue_row(std::to_string(index)), 0);
    }
    CHECK(queue.submit(queue_row("10"), 0)->flush_delay_ms(kHttpSettings) == 0);
}

TEST_CASE("log queue past the cap the oldest rows are dropped") {
    Queue queue(kHttpSettings);
    for (size_t index = 0; index < kHttpSettings.max_pending; ++index) {
        const auto submit = queue.submit(queue_row(std::to_string(index)), 0);
        REQUIRE(submit.has_value());
        CHECK(submit->overflow == 0);
    }
    const auto submit = queue.submit(queue_row("newest"), 0);
    REQUIRE(submit.has_value());
    CHECK(submit->overflow == 1);
    CHECK(queue.pending_len() == kHttpSettings.max_pending);
    const auto taken = queue.take();
    REQUIRE(taken.has_value());
    const auto names = row_names(*taken);
    CHECK(names.front() == "1");
    CHECK(names[kHttpSettings.max_pending - 1] == "newest");
}

TEST_CASE("log queue one transaction takes a chunk and the rest stays queued") {
    Queue queue(kLogTableSettings);
    for (int index = 0; index < 600; ++index) {
        queue.submit(queue_row(std::to_string(index)), 0);
    }
    const auto first = queue.take();
    REQUIRE(first.has_value());
    CHECK(first->size() == 500);
    CHECK(row_names(*first).front() == "0");
    CHECK(row_names(*first)[499] == "499");
    const auto second = queue.take();
    REQUIRE(second.has_value());
    CHECK(second->size() == 100);
    CHECK(row_names(*second).front() == "500");
    CHECK(row_names(*second)[99] == "599");
    CHECK(!queue.take().has_value());
}

TEST_CASE("log queue requeue restores the chronological order in front") {
    Queue queue(kLogTableSettings);
    queue.submit(queue_row("a"), 0);
    queue.submit(queue_row("b"), 0);
    auto batch = queue.take();
    REQUIRE(batch.has_value());
    queue.submit(queue_row("c"), 0);
    CHECK(queue.requeue(std::move(*batch)) == 0);
    const auto taken = queue.take();
    REQUIRE(taken.has_value());
    CHECK(row_names(*taken) == std::vector<std::string>{"a", "b", "c"});
}

TEST_CASE("log queue requeue past the cap reports the overflow") {
    Queue queue(kHttpSettings);
    std::vector<std::vector<uint8_t>> batch;
    for (size_t index = 0; index < kHttpSettings.max_pending; ++index) {
        batch.push_back(queue_row("x"));
    }
    CHECK(queue.requeue(std::move(batch)) == 0);
    std::vector<std::vector<uint8_t>> extra;
    extra.push_back(queue_row("y"));
    extra.push_back(queue_row("z"));
    CHECK(queue.requeue(std::move(extra)) == 2);
    CHECK(queue.pending_len() == kHttpSettings.max_pending);
}

TEST_CASE("log queue backoff doubles from the minimum to the cap") {
    Queue queue(kLogTableSettings);
    CHECK(queue.backoff(1'000) == 1'000);
    CHECK(queue.backoff(2'000) == 2'000);
    CHECK(queue.backoff(4'000) == 4'000);
    CHECK(queue.retry_wait_ms(5'000) == 3'000);
    CHECK(queue.in_backoff(7'999));
    CHECK(!queue.in_backoff(8'000));
    for (const int64_t now : {10'000, 20'000, 40'000, 80'000, 160'000}) {
        queue.backoff(now);
    }
    CHECK(queue.retry_wait_ms(160'000) == 30'000);
    queue.reset_backoff();
    CHECK(queue.retry_wait_ms(160'000) == 0);
    CHECK(!queue.in_backoff(160'000));
    CHECK(queue.backoff(200'000) == 1'000);
}

TEST_CASE("log queue the missing table latch expires and http never latches") {
    Queue queue(kLogTableSettings);
    CHECK(!queue.missing_latched(0));
    queue.latch_missing(1'000);
    CHECK(queue.missing_latched(30'999));
    CHECK(!queue.missing_latched(31'000));
    Queue http(kHttpSettings);
    http.latch_missing(1'000);
    CHECK(!http.missing_latched(1'001));
}

TEST_CASE("log queue a closed queue takes no more rows and reports the tail") {
    Queue queue(kHttpSettings);
    queue.submit(queue_row("a"), 0);
    queue.submit(queue_row("b"), 0);
    CHECK(queue.close() == 2);
    CHECK(queue.is_closed());
    CHECK(!queue.submit(queue_row("c"), 0).has_value());
    CHECK(!queue.take().has_value());
    CHECK(queue.close() == 0);
}

TEST_CASE("log queue requeue still accepts rows after close like rust") {
    Queue queue(kHttpSettings);
    queue.mark_closed();
    std::vector<std::vector<uint8_t>> batch;
    batch.push_back(queue_row("a"));
    CHECK(queue.requeue(std::move(batch)) == 0);
    CHECK(queue.pending_len() == 1);
    const auto taken = queue.take();
    REQUIRE(taken.has_value());
    CHECK(row_names(*taken) == std::vector<std::string>{"a"});
}

TEST_CASE("log queue backoff saturates at the clock edge") {
    Queue queue(kLogTableSettings);
    CHECK(queue.backoff(INT64_MAX) == 1'000);
    CHECK(queue.retry_wait_ms(INT64_MAX) == 0);
    CHECK(!queue.in_backoff(INT64_MAX));
    CHECK(queue.retry_wait_ms(-100) == INT64_MAX);
    queue.reset_backoff();
    CHECK(queue.retry_wait_ms(-100) == 100);
    queue.latch_missing(INT64_MAX);
    CHECK(!queue.missing_latched(INT64_MAX));
    CHECK(queue.missing_latched(INT64_MAX - 1));
}
