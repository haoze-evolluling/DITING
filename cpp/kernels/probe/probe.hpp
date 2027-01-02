#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::probe {

enum class QueryType { A, Aaaa };

std::optional<std::vector<uint8_t>> build_query(uint16_t id, QueryType qtype,
                                                std::string_view domain);
bool response_succeeded(const std::vector<uint8_t>& wire);
std::string format_ipv4(const uint8_t* bytes);
std::string format_ipv6(const uint8_t* bytes);
std::string doh_endpoint(std::string_view url, std::string_view host);

struct Answer {
    bool ipv4 = false;
    uint32_t ttl = 0;
    std::string value;
};

enum class ReplyKind { Ok, Invalid, Truncated, Rcode, Incomplete };

struct Reply {
    ReplyKind kind = ReplyKind::Invalid;
    uint8_t rcode = 0;
    std::vector<Answer> answers;
};

Reply parse_server_reply(const std::vector<uint8_t>& wire, bool ipv4);

struct PingReply {
    int32_t sequence = 0;
    std::optional<double> elapsed_ms;
    std::optional<int32_t> ttl;
    bool timeout = false;
};

struct Summary {
    int32_t transmitted = 0;
    int32_t received = 0;
    double loss_percent = 0.0;
    std::optional<double> min_ms;
    std::optional<double> avg_ms;
    std::optional<double> max_ms;
    std::optional<double> jitter_ms;
    std::vector<PingReply> replies;
};

std::optional<Summary> parse_summary(std::string_view output);

struct LatencyStats {
    std::optional<double> min_ms;
    std::optional<double> avg_ms;
    std::optional<double> max_ms;
    std::optional<double> jitter_ms;
    int64_t rounded_average_ms = 1;
};

LatencyStats latency_stats(const std::vector<double>& samples);

enum class HopKind { Reached, Answered, NetUnreachable, NoMatch, Unsupported };

struct Hop {
    HopKind kind = HopKind::NoMatch;
    std::optional<std::string> address;
    std::optional<double> elapsed_ms;
    bool unreachable = false;
};

Hop parse_hop(std::string_view text, std::string_view resolved);
bool is_response_line(std::string_view line);

std::string sanitize_host(std::string_view input);
bool is_ip_literal(std::string_view value);

std::optional<std::vector<uint8_t>> build_dns_query(const std::vector<uint8_t>& payload);
std::optional<std::vector<uint8_t>> parse_dns_server_reply(
    const std::vector<uint8_t>& payload);
std::optional<std::vector<uint8_t>> ping_summary(const std::vector<uint8_t>& payload);
std::optional<std::vector<uint8_t>> latency_stats_payload(const std::vector<uint8_t>& payload);
std::optional<std::vector<uint8_t>> trace_hop(const std::vector<uint8_t>& payload);

}  // namespace diting::probe
