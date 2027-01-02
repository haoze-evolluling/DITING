#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "kernels/log/attr.hpp"
#include "kernels/log/capture.hpp"
#include "kernels/log/health.hpp"
#include "kernels/log/mirror.hpp"
#include "kernels/log/queue.hpp"
#include "kernels/log/retention.hpp"
#include "kernels/log/row.hpp"
#include "kernels/log/runtime_event.hpp"
#include "kernels/log/stats.hpp"
#include "kernels/log/store.hpp"
#include "kernels/log/traffic.hpp"

namespace diting::log::api {

std::optional<QueueSettings> queue_settings(uint8_t tag);

std::optional<std::vector<uint8_t>> http_event(Stats& stats, LogMode mode,
                                               std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> http_event_batch(Stats& stats, Queue& queue, LogMode mode,
                                                      std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> dns_batch(Stats& stats, LogMode mode,
                                              std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> dns_batch_submit(Stats& stats, Queue& queue, LogMode mode,
                                                     std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> race(std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> race_batch(std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> race_batch_submit(Queue& queue, std::string_view payload,
                                                      int64_t now_ms);
std::optional<std::vector<uint8_t>> bootstrap(std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> bootstrap_batch(std::string_view payload, int64_t now_ms);
std::optional<std::vector<uint8_t>> bootstrap_batch_submit(Queue& queue,
                                                           std::string_view payload,
                                                           int64_t now_ms);

std::optional<std::vector<uint8_t>> retention_plan(std::string_view payload);
std::optional<std::vector<uint8_t>> crash_select(std::string_view payload);

std::optional<std::vector<uint8_t>> queue_submit(Queue& queue, std::string_view payload,
                                                 int64_t now_ms);
std::optional<std::vector<uint8_t>> queue_submit_many(Queue& queue, std::string_view payload,
                                                      int64_t now_ms);
std::vector<uint8_t> queue_take(Queue& queue);
std::optional<uint32_t> queue_requeue(Queue& queue, std::string_view payload);

std::optional<std::vector<uint8_t>> store_index(std::string_view payload);
std::optional<std::vector<uint8_t>> store_document(std::string_view payload);
std::vector<uint8_t> capture_plan(int32_t pid, int32_t uid, bool detailed);
std::optional<std::vector<uint8_t>> capture_line(Session& session, std::string_view payload);
std::optional<std::vector<uint8_t>> runtime_event_line(Gate& gate, std::string_view payload,
                                                       int64_t now_ms);
std::vector<uint8_t> mirror_layout();
std::optional<std::vector<uint8_t>> mirror_rows(std::string_view payload);

std::vector<uint8_t> stats_snapshot(const Stats& stats);
std::vector<uint8_t> rate_snapshot(const Stats& stats, int64_t now_ms);
std::optional<std::vector<uint8_t>> traffic_on_tick(Traffic& traffic, std::string_view payload);
std::vector<uint8_t> traffic_take(Traffic& traffic);
bool traffic_requeue(Traffic& traffic, std::string_view payload);
bool attr_uid_store(Attr& attr, std::string_view payload, int32_t uid, int64_t now_ms);
std::optional<std::vector<uint8_t>> attr_uid_lookup(Attr& attr, std::string_view payload,
                                                    int64_t now_ms);
std::vector<uint8_t> attr_package_lookup(Attr& attr, int32_t uid);

struct DecodedHealthDropped {
    int32_t rows = 0;
    DropReason reason = DropReason::Overflow;
    std::string table;
};
std::optional<DecodedHealthDropped> decode_health_dropped(std::string_view payload);
std::vector<uint8_t> warn_answer(const std::optional<std::string>& line);
std::vector<uint8_t> health_snapshot(const HealthSnapshot& snapshot);

}  // namespace diting::log::api
