#include "kernels/probe/probe.hpp"

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "kernels/probe/patterns.hpp"

namespace diting::probe {
namespace {

struct PingMatch {
    std::string_view address;
    std::string_view sequence;
    std::optional<std::string_view> ttl;
    std::string_view elapsed;
    size_t end = 0;
};

std::optional<PingMatch> find_ping_reply(std::string_view text, size_t search_start) {
    size_t search = search_start;
    while (search < text.size()) {
        const size_t candidate = text.find("from", search);
        if (candidate == std::string_view::npos) {
            return std::nullopt;
        }
        const auto prefix = match_reply_prefix_at(text, candidate);
        if (prefix.has_value()) {
            const size_t limit = prefix->line_limit;
            for (size_t q = prefix->after_sequence; q < limit; ++q) {
                if (text.size() - q < 4 || text.compare(q, 4, "ttl=") != 0) {
                    continue;
                }
                size_t digits_start = q + 4;
                size_t digits_end = digits_start;
                while (digits_end < text.size() && text[digits_end] >= '0' &&
                       text[digits_end] <= '9') {
                    ++digits_end;
                }
                if (digits_end == digits_start) {
                    continue;
                }
                const auto time = find_time_after(text, digits_end, limit);
                if (time.has_value()) {
                    return PingMatch{prefix->address, prefix->sequence,
                                     text.substr(digits_start, digits_end - digits_start),
                                     time->value, time->end};
                }
            }
            const auto time = find_time_after(text, prefix->after_sequence, limit);
            if (time.has_value()) {
                return PingMatch{prefix->address, prefix->sequence, std::nullopt,
                                 time->value, time->end};
            }
        }
        search = candidate + 1;
    }
    return std::nullopt;
}

std::optional<std::string_view> find_loss(std::string_view text) {
    for (size_t position = 0; position < text.size(); ++position) {
        const char byte = text[position];
        if (!((byte >= '0' && byte <= '9') || byte == '.')) {
            continue;
        }
        size_t end = position;
        while (end < text.size() &&
               ((text[end] >= '0' && text[end] <= '9') || text[end] == '.')) {
            ++end;
        }
        if (text.size() - end >= 13 && text.compare(end, 13, "% packet loss") == 0) {
            return text.substr(position, end - position);
        }
    }
    return std::nullopt;
}

std::optional<std::string_view> find_transmitted(std::string_view text) {
    for (size_t position = 0; position < text.size(); ++position) {
        if (text[position] < '0' || text[position] > '9') {
            continue;
        }
        size_t end = position;
        while (end < text.size() && text[end] >= '0' && text[end] <= '9') {
            ++end;
        }
        const std::string_view digits = text.substr(position, end - position);
        const bool plural = text.size() - end >= 20 &&
                            text.compare(end, 20, " packets transmitted") == 0;
        const bool singular = text.size() - end >= 19 &&
                              text.compare(end, 19, " packet transmitted") == 0;
        if (plural || singular) {
            return digits;
        }
    }
    return std::nullopt;
}

std::optional<std::string_view> find_received(std::string_view text) {
    for (size_t position = 0; position < text.size(); ++position) {
        if (text[position] < '0' || text[position] > '9') {
            continue;
        }
        size_t end = position;
        while (end < text.size() && text[end] >= '0' && text[end] <= '9') {
            ++end;
        }
        if (end >= text.size() || text[end] != ' ') {
            continue;
        }
        const std::string_view digits = text.substr(position, end - position);
        const size_t after_space = end + 1;
        if (text.size() - after_space >= 8 &&
            text.compare(after_space, 8, "received") == 0) {
            return digits;
        }
        if (text.size() - after_space >= 6 &&
            text.compare(after_space, 6, "packet") == 0) {
            size_t cursor = after_space + 6;
            if (cursor < text.size() && text[cursor] == 's') {
                ++cursor;
            }
            if (cursor < text.size() && text[cursor] == ' ' &&
                text.size() - (cursor + 1) >= 8 &&
                text.compare(cursor + 1, 8, "received") == 0) {
                return digits;
            }
        }
    }
    return std::nullopt;
}

struct RttCaptures {
    std::string_view min_ms;
    std::string_view avg_ms;
    std::string_view max_ms;
    std::optional<std::string_view> jitter_ms;
};

std::pair<size_t, size_t> number_run(std::string_view text, size_t start) {
    size_t end = start;
    while (end < text.size() &&
           ((text[end] >= '0' && text[end] <= '9') || text[end] == '.')) {
        ++end;
    }
    return {start, end};
}

std::optional<RttCaptures> find_rtt(std::string_view text) {
    for (size_t position = 0; position < text.size(); ++position) {
        if (text[position] != '=') {
            continue;
        }
        size_t pos = position + 1;
        while (pos < text.size() && is_space_byte(text[pos])) {
            ++pos;
        }
        const auto first = number_run(text, pos);
        if (first.second == first.first || first.second >= text.size() ||
            text[first.second] != '/') {
            continue;
        }
        pos = first.second + 1;
        const auto second = number_run(text, pos);
        if (second.second == second.first || second.second >= text.size() ||
            text[second.second] != '/') {
            continue;
        }
        pos = second.second + 1;
        const auto third = number_run(text, pos);
        if (third.second == third.first) {
            continue;
        }
        pos = third.second;
        std::optional<std::string_view> jitter;
        if (pos < text.size() && text[pos] == '/') {
            const auto fourth = number_run(text, pos + 1);
            if (fourth.second == fourth.first) {
                continue;
            }
            jitter = text.substr(fourth.first, fourth.second - fourth.first);
            pos = fourth.second;
        }
        while (pos < text.size() && is_space_byte(text[pos])) {
            ++pos;
        }
        if (text.size() - pos < 2 || text.compare(pos, 2, "ms") != 0) {
            continue;
        }
        return RttCaptures{
            text.substr(first.first, first.second - first.first),
            text.substr(second.first, second.second - second.first),
            text.substr(third.first, third.second - third.first),
            jitter,
        };
    }
    return std::nullopt;
}

int64_t rust_round_to_i64(double value) {
    if (std::isnan(value)) {
        return 0;
    }
    constexpr double kTwo63 = 9223372036854775808.0;
    if (value >= kTwo63) {
        return std::numeric_limits<int64_t>::max();
    }
    if (value <= -kTwo63) {
        return std::numeric_limits<int64_t>::min();
    }
    return static_cast<int64_t>(std::round(value));
}

struct ParsedReply {
    std::optional<int32_t> sequence;
    std::optional<double> elapsed_ms;
    std::optional<int32_t> ttl;
};

}  // namespace

std::optional<Summary> parse_summary(std::string_view output) {
    const auto loss = find_loss(output);
    if (!loss.has_value()) {
        return std::nullopt;
    }

    std::vector<ParsedReply> parsed;
    size_t search = 0;
    while (search < output.size()) {
        const auto match = find_ping_reply(output, search);
        if (!match.has_value()) {
            break;
        }
        parsed.push_back(ParsedReply{
            parse_i32_text(match->sequence),
            parse_f64_text(match->elapsed),
            match->ttl.has_value() ? parse_i32_text(*match->ttl) : std::nullopt,
        });
        search = match->end;
    }

    const auto transmitted_capture = find_transmitted(output);
    int32_t transmitted = 0;
    bool transmitted_found = false;
    if (transmitted_capture.has_value()) {
        const auto parsed_count = parse_i32_text(*transmitted_capture);
        if (parsed_count.has_value()) {
            transmitted = *parsed_count;
            transmitted_found = true;
        }
    }
    if (!transmitted_found) {
        transmitted = static_cast<int32_t>(std::max<size_t>(parsed.size(), 1));
    }

    const auto received_capture = find_received(output);
    int32_t received = 0;
    bool received_found = false;
    if (received_capture.has_value()) {
        const auto parsed_count = parse_i32_text(*received_capture);
        if (parsed_count.has_value()) {
            received = *parsed_count;
            received_found = true;
        }
    }
    if (!received_found) {
        received = 0;
        for (const auto& reply : parsed) {
            if (reply.elapsed_ms.has_value()) {
                ++received;
            }
        }
    }

    const auto loss_value = parse_f64_text(*loss);
    const double loss_percent =
        loss_value.has_value()
            ? *loss_value
            : (transmitted > 0
                   ? static_cast<double>(transmitted - received) * 100.0 /
                         static_cast<double>(transmitted)
                   : 100.0);

    const auto rtt = find_rtt(output);

    std::vector<std::pair<int32_t, size_t>> by_sequence;
    for (size_t index = 0; index < parsed.size(); ++index) {
        const int32_t key = parsed[index].sequence.value_or(-1);
        bool updated = false;
        for (auto& entry : by_sequence) {
            if (entry.first == key) {
                entry.second = index;
                updated = true;
                break;
            }
        }
        if (!updated) {
            by_sequence.push_back({key, index});
        }
    }

    int32_t base = 1;
    for (const auto& entry : by_sequence) {
        if (entry.first == 0) {
            base = 0;
            break;
        }
    }

    std::vector<PingReply> replies;
    if (transmitted > 0) {
        replies.reserve(static_cast<size_t>(transmitted));
    }
    const int64_t range_end = static_cast<int64_t>(base) + static_cast<int64_t>(transmitted);
    for (int64_t sequence = base; sequence < range_end; ++sequence) {
        const int32_t key = static_cast<int32_t>(sequence);
        bool found = false;
        for (const auto& entry : by_sequence) {
            if (entry.first == key) {
                const ParsedReply& reply = parsed[entry.second];
                replies.push_back(PingReply{key, reply.elapsed_ms, reply.ttl, false});
                found = true;
                break;
            }
        }
        if (!found) {
            replies.push_back(PingReply{key, std::nullopt, std::nullopt, true});
        }
    }

    std::vector<double> samples;
    for (const auto& reply : parsed) {
        if (reply.elapsed_ms.has_value()) {
            samples.push_back(*reply.elapsed_ms);
        }
    }
    const LatencyStats stats = latency_stats(samples);

    const auto rtt_value = [&](std::string_view value) -> std::optional<double> {
        return parse_f64_text(value);
    };

    Summary summary;
    summary.transmitted = transmitted;
    summary.received = received;
    summary.loss_percent = loss_percent;
    const auto rtt_min = rtt.has_value() ? rtt_value(rtt->min_ms) : std::nullopt;
    const auto rtt_avg = rtt.has_value() ? rtt_value(rtt->avg_ms) : std::nullopt;
    const auto rtt_max = rtt.has_value() ? rtt_value(rtt->max_ms) : std::nullopt;
    const auto rtt_jitter =
        rtt.has_value() && rtt->jitter_ms.has_value() ? rtt_value(*rtt->jitter_ms)
                                                      : std::nullopt;
    summary.min_ms = rtt_min.has_value() ? rtt_min : stats.min_ms;
    summary.avg_ms = rtt_avg.has_value() ? rtt_avg : stats.avg_ms;
    summary.max_ms = rtt_max.has_value() ? rtt_max : stats.max_ms;
    summary.jitter_ms = rtt_jitter.has_value() ? rtt_jitter : stats.jitter_ms;
    summary.replies = std::move(replies);
    return summary;
}

LatencyStats latency_stats(const std::vector<double>& samples) {
    if (samples.empty()) {
        return LatencyStats{std::nullopt, std::nullopt, std::nullopt, std::nullopt, 1};
    }
    double min = samples[0];
    double max = samples[0];
    double sum = 0.0;
    for (const double sample : samples) {
        sum += sample;
        if (sample < min) {
            min = sample;
        }
        if (sample > max) {
            max = sample;
        }
    }
    const double mean = sum / static_cast<double>(samples.size());
    std::optional<double> jitter;
    if (samples.size() >= 2) {
        double jitter_sum = 0.0;
        for (const double sample : samples) {
            jitter_sum += std::fabs(sample - mean);
        }
        jitter = jitter_sum / static_cast<double>(samples.size());
    }
    int64_t rounded = rust_round_to_i64(mean);
    if (rounded < 1) {
        rounded = 1;
    }
    return LatencyStats{min, mean, max, jitter, rounded};
}

}  // namespace diting::probe
