#include "kernels/log/api.hpp"

#include <algorithm>

#include "kernels/log/payload.hpp"

namespace diting::log::api {
namespace {

constexpr size_t kMaxTickRowsHint = 4096;
constexpr size_t kMaxRequeueBatchesHint = 64;

std::optional<FlowKey> decode_flow_key(Reader& reader) {
    FlowKey key;
    const auto protocol = reader.i64();
    if (!protocol) return std::nullopt;
    key.protocol = *protocol;
    auto local_ip = reader.string();
    if (!local_ip) return std::nullopt;
    key.local_ip = std::move(*local_ip);
    const auto local_port = reader.i64();
    if (!local_port) return std::nullopt;
    key.local_port = *local_port;
    auto remote_ip = reader.string();
    if (!remote_ip) return std::nullopt;
    key.remote_ip = std::move(*remote_ip);
    const auto remote_port = reader.i64();
    if (!remote_port) return std::nullopt;
    key.remote_port = *remote_port;
    return key;
}

}  // namespace

std::vector<uint8_t> stats_snapshot(const Stats& stats) {
    const RequestSnapshot snapshot = stats.request_snapshot();
    const int64_t counters[] = {snapshot.total, snapshot.passed, snapshot.filtered,
                                snapshot.cached, snapshot.rewritten, snapshot.failed};
    Writer writer(sizeof(counters));
    for (const int64_t value : counters) {
        writer.i64(value);
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> rate_snapshot(const Stats& stats, int64_t now_ms) {
    const auto [tx_bps, rx_bps] = stats.rate_snapshot(now_ms);
    Writer writer(16);
    writer.i64(tx_bps);
    writer.i64(rx_bps);
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> traffic_on_tick(Traffic& traffic, std::string_view payload) {
    Reader reader(payload);
    const auto date = reader.text();
    if (!date) return std::nullopt;
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<TickRow> rows;
    rows.reserve(std::min<size_t>(*count, kMaxTickRowsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        TickRow row;
        const auto uid = reader.i32();
        if (!uid) return std::nullopt;
        row.uid = *uid;
        const auto tx = reader.i64();
        if (!tx) return std::nullopt;
        row.tx = *tx;
        const auto rx = reader.i64();
        if (!rx) return std::nullopt;
        row.rx = *rx;
        const auto package = reader.text();
        if (!package) return std::nullopt;
        row.package = std::string(*package);
        rows.push_back(std::move(row));
    }
    if (!reader.finish()) return std::nullopt;
    const TickOutcome outcome = traffic.on_tick(*date, rows);
    const std::string_view dropped_date =
        outcome.dropped_date.has_value() ? std::string_view(*outcome.dropped_date)
                                         : std::string_view{};
    Writer writer(1 + 2 * 8 + 2 * 4 + dropped_date.size());
    uint8_t flags = 0;
    if (outcome.flush) flags |= 1;
    if (outcome.dropped_date.has_value()) flags |= 2;
    writer.u8(flags);
    writer.i64(outcome.tick_tx);
    writer.i64(outcome.tick_rx);
    writer.string(dropped_date);
    writer.u32(outcome.dropped_packages);
    return std::move(writer).into_vec();
}

std::vector<uint8_t> traffic_take(Traffic& traffic) {
    const auto buckets = traffic.take();
    Writer writer;
    writer.u32(static_cast<uint32_t>(buckets.size()));
    for (const auto& [date, rows] : buckets) {
        writer.string(date);
        writer.u32(static_cast<uint32_t>(rows.size()));
        for (const auto& [package, delta] : rows) {
            writer.string(package);
            writer.i64(delta.tx);
            writer.i64(delta.rx);
        }
    }
    return std::move(writer).into_vec();
}

bool traffic_requeue(Traffic& traffic, std::string_view payload) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return false;
    std::vector<std::pair<std::string, Bucket>> failed;
    failed.reserve(std::min<size_t>(*count, kMaxRequeueBatchesHint));
    for (uint32_t index = 0; index < *count; ++index) {
        auto date = reader.string();
        if (!date) return false;
        const auto row_count = reader.u32();
        if (!row_count) return false;
        Bucket rows;
        rows.reserve(std::min<size_t>(*row_count, kMaxTickRowsHint));
        for (uint32_t row_index = 0; row_index < *row_count; ++row_index) {
            auto package = reader.string();
            if (!package) return false;
            const auto tx = reader.i64();
            if (!tx) return false;
            const auto rx = reader.i64();
            if (!rx) return false;
            rows.emplace_back(std::move(*package), Delta{*tx, *rx});
        }
        failed.emplace_back(std::move(*date), std::move(rows));
    }
    if (!reader.finish()) return false;
    traffic.requeue(failed);
    return true;
}

bool attr_uid_store(Attr& attr, std::string_view payload, int32_t uid, int64_t now_ms) {
    Reader reader(payload);
    auto key = decode_flow_key(reader);
    if (!key || !reader.finish()) {
        return false;
    }
    attr.store_uid(std::move(*key), uid, now_ms);
    return true;
}

std::optional<std::vector<uint8_t>> attr_uid_lookup(Attr& attr, std::string_view payload,
                                                    int64_t now_ms) {
    Reader reader(payload);
    auto key = decode_flow_key(reader);
    if (!key || !reader.finish()) {
        return std::nullopt;
    }
    Writer writer;
    const auto uid = attr.lookup_uid(*key, now_ms);
    if (uid.has_value()) {
        writer.u8(1);
        writer.i32(*uid);
    } else {
        writer.u8(0);
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> attr_package_lookup(Attr& attr, int32_t uid) {
    const PackageLookup lookup = attr.lookup_package(uid);
    uint8_t status = 0;
    std::string_view name;
    switch (lookup.kind) {
        case PackageLookup::Kind::Hit:
            status = 1;
            name = lookup.name;
            break;
        case PackageLookup::Kind::Miss:
            status = 0;
            break;
        case PackageLookup::Kind::NotKnown:
            status = 2;
            break;
    }
    Writer writer(1 + 4 + name.size());
    writer.u8(status);
    writer.string(name);
    return std::move(writer).into_vec();
}

std::optional<DecodedHealthDropped> decode_health_dropped(std::string_view payload) {
    Reader reader(payload);
    const auto rows = reader.i32();
    if (!rows) return std::nullopt;
    const auto tag = reader.u8();
    if (!tag) return std::nullopt;
    const auto reason = drop_reason_from_tag(*tag);
    if (!reason) return std::nullopt;
    auto table = reader.string();
    if (!table || !reader.finish()) {
        return std::nullopt;
    }
    return DecodedHealthDropped{*rows, *reason, std::move(*table)};
}

std::vector<uint8_t> warn_answer(const std::optional<std::string>& line) {
    Writer writer;
    if (line.has_value()) {
        writer.u8(1);
        writer.string(*line);
    } else {
        writer.u8(0);
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> health_snapshot(const HealthSnapshot& snapshot) {
    Writer writer;
    writer.i64(snapshot.dropped_rows);
    for (size_t index = 0; index < kDropReasons.size(); ++index) {
        writer.string(drop_reason_key(kDropReasons[index]));
        writer.i64(snapshot.dropped_by_reason[index]);
    }
    writer.string(snapshot.last_drop);
    writer.i64(snapshot.open_failures);
    writer.i64(snapshot.suppressed);
    writer.string(snapshot.last_cause);
    return std::move(writer).into_vec();
}

}  // namespace diting::log::api
