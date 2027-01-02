#include "kernels/log/api.hpp"

#include <algorithm>
#include <utility>

#include "kernels/log/payload.hpp"

namespace diting::log::api {
namespace {

constexpr size_t kMaxRowsHint = 4096;
constexpr size_t kMaxCrashLinesHint = 8192;

void write_optional(Writer& writer, const std::optional<std::string>& value) {
    if (value.has_value()) {
        writer.u8(1);
        writer.string(*value);
    } else {
        writer.u8(0);
    }
}

void write_optional_i64(Writer& writer, const std::optional<int64_t>& value) {
    if (value.has_value()) {
        writer.u8(1);
        writer.i64(*value);
    } else {
        writer.u8(0);
    }
}

std::vector<uint8_t> rows_payload(std::string_view prefix,
                                  const std::vector<std::vector<uint8_t>>& rows) {
    size_t capacity = prefix.size() + 4;
    for (const auto& row : rows) {
        capacity += 4 + row.size();
    }
    Writer writer(capacity);
    writer.bytes(prefix);
    writer.u32(static_cast<uint32_t>(rows.size()));
    for (const auto& row : rows) {
        const std::string_view view =
            row.empty() ? std::string_view{}
                        : std::string_view(reinterpret_cast<const char*>(row.data()), row.size());
        writer.blob(view);
    }
    return std::move(writer).into_vec();
}

std::vector<uint8_t> submit_classified(Queue& queue, std::vector<std::vector<uint8_t>> rows,
                                       int64_t now_ms) {
    if (rows.empty()) {
        return {1};
    }
    const auto submit = queue.submit_many(std::move(rows), now_ms);
    Writer writer;
    if (!submit.has_value()) {
        writer.u8(0);
        return std::move(writer).into_vec();
    }
    writer.u8(2);
    writer.u32(submit->overflow);
    writer.u8(submit->batch_full ? 1 : 0);
    writer.i64(submit->flush_delay_ms(queue.settings()));
    return std::move(writer).into_vec();
}

std::optional<DnsInput> decode_dns_input(Reader& reader) {
    DnsInput input;
    auto timestamp = reader.i64();
    if (!timestamp) return std::nullopt;
    input.timestamp = *timestamp;
    auto domain = reader.text();
    if (!domain) return std::nullopt;
    input.domain = std::string(*domain);
    auto query_type = reader.i32();
    if (!query_type) return std::nullopt;
    input.query_type = *query_type;
    auto blocked = reader.u8();
    if (!blocked) return std::nullopt;
    input.blocked = *blocked != 0;
    auto blocked_by = reader.text();
    if (!blocked_by) return std::nullopt;
    input.blocked_by = std::string(*blocked_by);
    auto error = reader.text();
    if (!error) return std::nullopt;
    input.error = std::string(*error);
    auto cached = reader.u8();
    if (!cached) return std::nullopt;
    input.cached = *cached != 0;
    auto app = reader.text();
    if (!app) return std::nullopt;
    input.app = std::string(*app);
    auto resolved = reader.text();
    if (!resolved) return std::nullopt;
    input.resolved = std::string(*resolved);
    auto elapsed_ms = reader.i64();
    if (!elapsed_ms) return std::nullopt;
    input.elapsed_ms = *elapsed_ms;
    auto ttl = reader.i64();
    if (!ttl) return std::nullopt;
    input.ttl = *ttl;
    auto client_ip = reader.text();
    if (!client_ip) return std::nullopt;
    input.client_ip = std::string(*client_ip);
    auto client_name = reader.text();
    if (!client_name) return std::nullopt;
    input.client_name = std::string(*client_name);
    auto protocol = reader.text();
    if (!protocol) return std::nullopt;
    input.protocol = std::string(*protocol);
    auto upstream_provider = reader.text();
    if (!upstream_provider) return std::nullopt;
    input.upstream_provider = std::string(*upstream_provider);
    auto rcode = reader.text();
    if (!rcode) return std::nullopt;
    input.rcode = std::string(*rcode);
    auto cache_hit = reader.text();
    if (!cache_hit) return std::nullopt;
    input.cache_hit = std::string(*cache_hit);
    return input;
}

std::vector<uint8_t> pack_dns_row(const DnsRow& row) {
    Writer writer;
    writer.i64(row.timestamp);
    writer.string(row.query_name);
    writer.i32(row.query_type);
    writer.string(dns_result_str(row.result));
    write_optional(writer, row.message);
    writer.u8(row.cached ? 1 : 0);
    write_optional_i64(writer, row.block_subscription_id);
    write_optional(writer, row.package_name);
    writer.string(row.client_ip);
    writer.string(row.client_name);
    writer.string(row.protocol);
    writer.string(row.upstream_provider);
    writer.string(row.rcode);
    writer.string(row.cache_hit);
    writer.i64(row.duration_ms);
    writer.i64(row.ttl);
    return std::move(writer).into_vec();
}

std::optional<std::vector<std::vector<uint8_t>>> classify_dns_batch(Stats& stats, LogMode mode,
                                                                     std::string_view payload,
                                                                     int64_t now_ms) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<DnsInput> inputs;
    inputs.reserve(std::min<size_t>(*count, kMaxRowsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        auto input = decode_dns_input(reader);
        if (!input) return std::nullopt;
        inputs.push_back(std::move(*input));
    }
    if (!reader.finish()) return std::nullopt;
    for (const auto& input : inputs) {
        stats.record_dns(input);
    }
    std::vector<std::vector<uint8_t>> rows;
    if (mode == LogMode::Off) {
        return rows;
    }
    for (const auto& input : inputs) {
        auto row = build_dns_row(input, mode, now_ms);
        if (row.has_value()) {
            rows.push_back(pack_dns_row(*row));
        }
    }
    return rows;
}

std::optional<HttpInput> decode_http_input(Reader& reader) {
    HttpInput input;
    auto package_name = reader.text();
    if (!package_name) return std::nullopt;
    input.package_name = std::string(*package_name);
    auto authority = reader.text();
    if (!authority) return std::nullopt;
    input.authority = std::string(*authority);
    auto protocol = reader.text();
    if (!protocol) return std::nullopt;
    input.protocol = std::string(*protocol);
    auto outcome = reader.text();
    if (!outcome) return std::nullopt;
    input.outcome = std::string(*outcome);
    auto matched_rule = reader.text();
    if (!matched_rule) return std::nullopt;
    input.matched_rule = std::string(*matched_rule);
    return input;
}

std::vector<uint8_t> pack_http_row(const HttpRow& row) {
    Writer writer;
    writer.i64(row.timestamp);
    writer.string(row.package_name);
    write_optional(writer, row.authority);
    writer.string(row.protocol);
    writer.string(row.outcome);
    write_optional(writer, row.matched_rule);
    write_optional_i64(writer, row.block_subscription_id);
    return std::move(writer).into_vec();
}

std::optional<RaceInput> decode_race_input(Reader& reader) {
    RaceInput input;
    auto query_name = reader.text();
    if (!query_name) return std::nullopt;
    input.query_name = std::string(*query_name);
    auto query_type = reader.i32();
    if (!query_type) return std::nullopt;
    input.query_type = *query_type;
    auto strategy = reader.text();
    if (!strategy) return std::nullopt;
    input.strategy = std::string(*strategy);
    auto provider_count = reader.i32();
    if (!provider_count) return std::nullopt;
    input.provider_count = *provider_count;
    auto success = reader.u8();
    if (!success) return std::nullopt;
    input.success = *success != 0;
    auto elapsed_ms = reader.i64();
    if (!elapsed_ms) return std::nullopt;
    input.elapsed_ms = *elapsed_ms;
    auto selected_provider_id = reader.text();
    if (!selected_provider_id) return std::nullopt;
    input.selected_provider_id = std::string(*selected_provider_id);
    auto selected_elapsed_ms = reader.i64();
    if (!selected_elapsed_ms) return std::nullopt;
    input.selected_elapsed_ms = *selected_elapsed_ms;
    auto winner_provider_id = reader.text();
    if (!winner_provider_id) return std::nullopt;
    input.winner_provider_id = std::string(*winner_provider_id);
    auto winner_elapsed_ms = reader.i64();
    if (!winner_elapsed_ms) return std::nullopt;
    input.winner_elapsed_ms = *winner_elapsed_ms;
    auto fallback_used = reader.u8();
    if (!fallback_used) return std::nullopt;
    input.fallback_used = *fallback_used != 0;
    auto fallback_success = reader.u8();
    if (!fallback_success) return std::nullopt;
    input.fallback_success = *fallback_success != 0;
    auto error_message = reader.text();
    if (!error_message) return std::nullopt;
    input.error_message = std::string(*error_message);
    return input;
}

std::vector<uint8_t> write_race_row(const RaceRow& row) {
    Writer writer;
    writer.i64(row.timestamp);
    writer.string(row.query_name);
    writer.i32(row.query_type);
    writer.string(row.strategy);
    writer.i32(row.provider_count);
    writer.u8(row.success ? 1 : 0);
    writer.i64(row.elapsed_ms);
    write_optional(writer, row.selected_provider_id);
    write_optional_i64(writer, row.selected_elapsed_ms);
    write_optional(writer, row.winner_provider_id);
    write_optional_i64(writer, row.winner_elapsed_ms);
    writer.u8(row.fallback_used ? 1 : 0);
    writer.u8(row.fallback_success ? 1 : 0);
    write_optional(writer, row.message);
    return std::move(writer).into_vec();
}

std::optional<std::vector<std::vector<uint8_t>>> race_rows(std::string_view payload,
                                                           int64_t now_ms) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<std::vector<uint8_t>> rows;
    rows.reserve(std::min<size_t>(*count, kMaxRowsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        auto input = decode_race_input(reader);
        if (!input) return std::nullopt;
        auto row = build_race_row(*input, now_ms);
        if (row.has_value()) {
            rows.push_back(write_race_row(*row));
        }
    }
    if (!reader.finish()) return std::nullopt;
    return rows;
}

std::optional<BootstrapInput> decode_bootstrap_input(Reader& reader) {
    BootstrapInput input;
    auto ip_id = reader.text();
    if (!ip_id) return std::nullopt;
    input.ip_id = std::string(*ip_id);
    auto ip_name = reader.text();
    if (!ip_name) return std::nullopt;
    input.ip_name = std::string(*ip_name);
    auto ip = reader.text();
    if (!ip) return std::nullopt;
    input.ip = std::string(*ip);
    auto host = reader.text();
    if (!host) return std::nullopt;
    input.host = std::string(*host);
    auto success = reader.u8();
    if (!success) return std::nullopt;
    input.success = *success != 0;
    auto elapsed_ms = reader.i64();
    if (!elapsed_ms) return std::nullopt;
    input.elapsed_ms = *elapsed_ms;
    auto fallback_used = reader.u8();
    if (!fallback_used) return std::nullopt;
    input.fallback_used = *fallback_used != 0;
    auto error_message = reader.text();
    if (!error_message) return std::nullopt;
    input.error_message = std::string(*error_message);
    return input;
}

std::vector<uint8_t> write_bootstrap_row(const BootstrapRow& row) {
    Writer writer;
    writer.i64(row.timestamp);
    writer.string(row.ip_id);
    writer.string(row.ip_name);
    writer.string(row.ip);
    writer.string(row.host);
    writer.u8(row.success ? 1 : 0);
    writer.i64(row.elapsed_ms);
    writer.u8(row.fallback_used ? 1 : 0);
    write_optional(writer, row.message);
    return std::move(writer).into_vec();
}

std::optional<std::vector<std::vector<uint8_t>>> bootstrap_rows(std::string_view payload,
                                                                int64_t now_ms) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<std::vector<uint8_t>> rows;
    rows.reserve(std::min<size_t>(*count, kMaxRowsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        auto input = decode_bootstrap_input(reader);
        if (!input) return std::nullopt;
        auto row = build_bootstrap_row(*input, now_ms);
        if (row.has_value()) {
            rows.push_back(write_bootstrap_row(*row));
        }
    }
    if (!reader.finish()) return std::nullopt;
    return rows;
}

}  // namespace

std::optional<QueueSettings> queue_settings(uint8_t tag) {
    switch (tag) {
        case 0:
            return kLogTableSettings;
        case 1:
            return kHttpSettings;
        default:
            return std::nullopt;
    }
}

std::optional<std::vector<uint8_t>> http_event(Stats& stats, LogMode mode,
                                               std::string_view payload, int64_t now_ms) {
    Reader reader(payload);
    auto input = decode_http_input(reader);
    if (!input || !reader.finish()) {
        return std::nullopt;
    }
    stats.record_http(input->outcome);
    auto row = build_http_row(*input, mode, now_ms);
    if (!row.has_value()) {
        return std::vector<uint8_t>{};
    }
    return pack_http_row(*row);
}

std::optional<std::vector<uint8_t>> http_event_batch(Stats& stats, Queue& queue, LogMode mode,
                                                      std::string_view payload, int64_t now_ms) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<HttpInput> inputs;
    inputs.reserve(std::min<size_t>(*count, kMaxRowsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        auto input = decode_http_input(reader);
        if (!input) return std::nullopt;
        inputs.push_back(std::move(*input));
    }
    if (!reader.finish()) return std::nullopt;
    std::vector<std::vector<uint8_t>> rows;
    for (const auto& input : inputs) {
        stats.record_http(input.outcome);
        auto row = build_http_row(input, mode, now_ms);
        if (row.has_value()) {
            rows.push_back(pack_http_row(*row));
        }
    }
    return submit_classified(queue, std::move(rows), now_ms);
}

std::optional<std::vector<uint8_t>> dns_batch(Stats& stats, LogMode mode,
                                              std::string_view payload, int64_t now_ms) {
    auto rows = classify_dns_batch(stats, mode, payload, now_ms);
    if (!rows) return std::nullopt;
    return rows_payload({}, *rows);
}

std::optional<std::vector<uint8_t>> dns_batch_submit(Stats& stats, Queue& queue, LogMode mode,
                                                     std::string_view payload, int64_t now_ms) {
    auto rows = classify_dns_batch(stats, mode, payload, now_ms);
    if (!rows) return std::nullopt;
    return submit_classified(queue, std::move(*rows), now_ms);
}

std::optional<std::vector<uint8_t>> race(std::string_view payload, int64_t now_ms) {
    Reader reader(payload);
    auto input = decode_race_input(reader);
    if (!input || !reader.finish()) {
        return std::nullopt;
    }
    auto row = build_race_row(*input, now_ms);
    if (!row.has_value()) {
        return std::vector<uint8_t>{};
    }
    return write_race_row(*row);
}

std::optional<std::vector<uint8_t>> race_batch(std::string_view payload, int64_t now_ms) {
    auto rows = race_rows(payload, now_ms);
    if (!rows) return std::nullopt;
    return rows_payload({}, *rows);
}

std::optional<std::vector<uint8_t>> race_batch_submit(Queue& queue, std::string_view payload,
                                                      int64_t now_ms) {
    auto rows = race_rows(payload, now_ms);
    if (!rows) return std::nullopt;
    return submit_classified(queue, std::move(*rows), now_ms);
}

std::optional<std::vector<uint8_t>> bootstrap(std::string_view payload, int64_t now_ms) {
    Reader reader(payload);
    auto input = decode_bootstrap_input(reader);
    if (!input || !reader.finish()) {
        return std::nullopt;
    }
    auto row = build_bootstrap_row(*input, now_ms);
    if (!row.has_value()) {
        return std::vector<uint8_t>{};
    }
    return write_bootstrap_row(*row);
}

std::optional<std::vector<uint8_t>> bootstrap_batch(std::string_view payload, int64_t now_ms) {
    auto rows = bootstrap_rows(payload, now_ms);
    if (!rows) return std::nullopt;
    return rows_payload({}, *rows);
}

std::optional<std::vector<uint8_t>> bootstrap_batch_submit(Queue& queue, std::string_view payload,
                                                           int64_t now_ms) {
    auto rows = bootstrap_rows(payload, now_ms);
    if (!rows) return std::nullopt;
    return submit_classified(queue, std::move(*rows), now_ms);
}

}  // namespace diting::log::api
