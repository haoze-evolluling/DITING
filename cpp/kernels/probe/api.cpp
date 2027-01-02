#include "kernels/probe/probe.hpp"

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <initializer_list>
#include <optional>
#include <string>
#include <vector>

#include "kernels/probe/payload.hpp"

namespace diting::probe {
namespace {

uint8_t optional_flags(std::initializer_list<bool> present) {
    uint8_t flags = 0;
    uint8_t bit = 1;
    size_t index = 0;
    for (const bool value : present) {
        if (index >= 8) {
            break;
        }
        if (value) {
            flags |= bit;
        }
        bit = static_cast<uint8_t>(bit << 1);
        ++index;
    }
    return flags;
}

std::optional<std::string> read_text(const std::vector<uint8_t>& payload) {
    Reader reader(payload);
    const auto text = reader.string();
    if (!text.has_value() || !reader.finish()) {
        return std::nullopt;
    }
    return text;
}

std::vector<uint8_t> copy_bytes(std::string_view view) {
    if (view.empty()) {
        return {};
    }
    const auto* begin = reinterpret_cast<const uint8_t*>(view.data());
    return std::vector<uint8_t>(begin, begin + view.size());
}

}  // namespace

std::optional<std::vector<uint8_t>> build_dns_query(const std::vector<uint8_t>& payload) {
    Reader reader(payload);
    const auto id = reader.u16();
    if (!id.has_value()) {
        return std::nullopt;
    }
    const auto flag = reader.u8();
    if (!flag.has_value()) {
        return std::nullopt;
    }
    QueryType qtype;
    if (*flag == 0) {
        qtype = QueryType::A;
    } else if (*flag == 1) {
        qtype = QueryType::Aaaa;
    } else {
        return std::nullopt;
    }
    const auto domain = reader.string();
    if (!domain.has_value() || !reader.finish()) {
        return std::nullopt;
    }
    return build_query(*id, qtype, *domain);
}

std::optional<std::vector<uint8_t>> parse_dns_server_reply(
    const std::vector<uint8_t>& payload) {
    Reader reader(payload);
    const auto ipv4_flag = reader.u8();
    if (!ipv4_flag.has_value()) {
        return std::nullopt;
    }
    bool ipv4 = false;
    if (*ipv4_flag == 0) {
        ipv4 = false;
    } else if (*ipv4_flag == 1) {
        ipv4 = true;
    } else {
        return std::nullopt;
    }
    const auto length = reader.u32();
    if (!length.has_value()) {
        return std::nullopt;
    }
    const auto wire_view = reader.bytes(static_cast<size_t>(*length));
    if (!wire_view.has_value() || !reader.finish()) {
        return std::nullopt;
    }

    const Reply reply = parse_server_reply(copy_bytes(*wire_view), ipv4);
    Writer writer;
    switch (reply.kind) {
        case ReplyKind::Ok:
            writer.u8(0);
            writer.u32(static_cast<uint32_t>(reply.answers.size()));
            for (const Answer& answer : reply.answers) {
                writer.u8(answer.ipv4 ? 1 : 2);
                writer.u32(answer.ttl);
                writer.string(answer.value);
            }
            break;
        case ReplyKind::Invalid:
            writer.u8(1);
            break;
        case ReplyKind::Truncated:
            writer.u8(2);
            break;
        case ReplyKind::Rcode:
            writer.u8(3);
            writer.u8(reply.rcode);
            break;
        case ReplyKind::Incomplete:
            writer.u8(4);
            break;
    }
    return writer.take();
}

std::optional<std::vector<uint8_t>> ping_summary(const std::vector<uint8_t>& payload) {
    const auto text = read_text(payload);
    if (!text.has_value()) {
        return std::nullopt;
    }
    Writer writer;
    const auto summary = parse_summary(*text);
    if (!summary.has_value()) {
        writer.u8(1);
        return writer.take();
    }
    writer.u8(0);
    writer.i32(summary->transmitted);
    writer.i32(summary->received);
    writer.f64(summary->loss_percent);
    writer.u8(optional_flags({
        summary->min_ms.has_value(),
        summary->avg_ms.has_value(),
        summary->max_ms.has_value(),
        summary->jitter_ms.has_value(),
    }));
    writer.f64(summary->min_ms.value_or(0.0));
    writer.f64(summary->avg_ms.value_or(0.0));
    writer.f64(summary->max_ms.value_or(0.0));
    writer.f64(summary->jitter_ms.value_or(0.0));
    writer.u32(static_cast<uint32_t>(summary->replies.size()));
    for (const PingReply& reply : summary->replies) {
        writer.i32(reply.sequence);
        writer.u8(optional_flags({reply.elapsed_ms.has_value(), reply.ttl.has_value()}));
        writer.f64(reply.elapsed_ms.value_or(0.0));
        writer.i32(reply.ttl.value_or(0));
        writer.u8(reply.timeout ? 1 : 0);
    }
    return writer.take();
}

std::optional<std::vector<uint8_t>> latency_stats_payload(
    const std::vector<uint8_t>& payload) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    const size_t count_value = static_cast<size_t>(*count);
    std::vector<double> samples;
    samples.reserve(std::min<size_t>(count_value, 4096));
    for (size_t index = 0; index < count_value; ++index) {
        const auto sample = reader.f64();
        if (!sample.has_value()) {
            return std::nullopt;
        }
        samples.push_back(*sample);
    }
    if (!reader.finish()) {
        return std::nullopt;
    }

    const LatencyStats stats = latency_stats(samples);
    Writer writer;
    writer.u8(optional_flags({
        stats.min_ms.has_value(),
        stats.avg_ms.has_value(),
        stats.max_ms.has_value(),
        stats.jitter_ms.has_value(),
    }));
    writer.f64(stats.min_ms.value_or(0.0));
    writer.f64(stats.avg_ms.value_or(0.0));
    writer.f64(stats.max_ms.value_or(0.0));
    writer.f64(stats.jitter_ms.value_or(0.0));
    writer.i64(stats.rounded_average_ms);
    return writer.take();
}

std::optional<std::vector<uint8_t>> trace_hop(const std::vector<uint8_t>& payload) {
    Reader reader(payload);
    const auto resolved = reader.string();
    if (!resolved.has_value()) {
        return std::nullopt;
    }
    const auto text = reader.string();
    if (!text.has_value() || !reader.finish()) {
        return std::nullopt;
    }

    const Hop hop = parse_hop(*text, *resolved);
    Writer writer;
    switch (hop.kind) {
        case HopKind::Reached:
            writer.u8(0);
            writer.u8(optional_flags({hop.address.has_value(), hop.elapsed_ms.has_value()}));
            if (hop.address.has_value()) {
                writer.string(*hop.address);
            }
            writer.f64(hop.elapsed_ms.value_or(0.0));
            break;
        case HopKind::Answered:
            writer.u8(1);
            writer.u8(optional_flags({true, false, hop.unreachable}));
            writer.string(hop.address.value_or(""));
            break;
        case HopKind::NetUnreachable:
            writer.u8(2);
            break;
        case HopKind::NoMatch:
            writer.u8(3);
            break;
        case HopKind::Unsupported:
            writer.u8(4);
            break;
    }
    return writer.take();
}

}  // namespace diting::probe
