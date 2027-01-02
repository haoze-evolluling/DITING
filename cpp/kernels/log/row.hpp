#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

namespace diting::log {

bool is_blank(std::string_view text) noexcept;
std::string lowercase(std::string_view text);

enum class LogMode : uint8_t {
    All = 0,
    BlockedAndErrors = 1,
    Off = 2,
};

std::optional<LogMode> mode_from_tag(int32_t tag) noexcept;
std::optional<LogMode> log_mode_from_tag(uint8_t tag) noexcept;

struct DnsInput {
    int64_t timestamp = 0;
    std::string domain;
    int32_t query_type = 0;
    bool blocked = false;
    std::string blocked_by;
    std::string error;
    bool cached = false;
    std::string app;
    std::string resolved;
    int64_t elapsed_ms = 0;
    int64_t ttl = 0;
    std::string client_ip;
    std::string client_name;
    std::string protocol;
    std::string upstream_provider;
    std::string rcode;
    std::string cache_hit;
};

enum class DnsResult : uint8_t {
    Error = 0,
    Rewritten = 1,
    Blocked = 2,
    Passed = 3,
};

std::string_view dns_result_str(DnsResult result) noexcept;
uint8_t dns_result_tag(DnsResult result) noexcept;
DnsResult classify_dns_result(bool blocked, std::string_view blocked_by,
                              std::string_view error) noexcept;
DnsResult dns_result(const DnsInput& input) noexcept;

struct DnsRow {
    int64_t timestamp = 0;
    std::string query_name;
    int32_t query_type = 0;
    DnsResult result = DnsResult::Passed;
    std::optional<std::string> message;
    bool cached = false;
    std::optional<int64_t> block_subscription_id;
    std::optional<std::string> package_name;
    std::string client_ip;
    std::string client_name;
    std::string protocol;
    std::string upstream_provider;
    std::string rcode;
    std::string cache_hit;
    int64_t duration_ms = 0;
    int64_t ttl = 0;
};

std::optional<DnsRow> build_dns_row(const DnsInput& input, LogMode mode, int64_t now_ms);
std::optional<DnsRow> dns_row(const DnsInput& input, LogMode mode, int64_t now_ms);
std::optional<int64_t> subscription_id(std::string_view blocked_by);

struct HttpInput {
    std::string package_name;
    std::string authority;
    std::string protocol;
    std::string outcome;
    std::string matched_rule;
};

struct HttpRow {
    int64_t timestamp = 0;
    std::string package_name;
    std::optional<std::string> authority;
    std::string protocol;
    std::string outcome;
    std::optional<std::string> matched_rule;
    std::optional<int64_t> block_subscription_id;
};

std::optional<HttpRow> build_http_row(const HttpInput& input, LogMode mode, int64_t now_ms);
std::optional<HttpRow> http_row(const HttpInput& input, LogMode mode, int64_t now_ms);
std::string normalized_outcome(std::string_view outcome);
bool is_pass_through(std::string_view outcome) noexcept;
std::optional<std::string> optional_text(std::string_view value);

struct RaceInput {
    std::string query_name;
    int32_t query_type = 0;
    std::string strategy;
    int32_t provider_count = 0;
    bool success = false;
    int64_t elapsed_ms = 0;
    std::string selected_provider_id;
    int64_t selected_elapsed_ms = 0;
    std::string winner_provider_id;
    int64_t winner_elapsed_ms = 0;
    bool fallback_used = false;
    bool fallback_success = false;
    std::string error_message;
};

struct RaceRow {
    int64_t timestamp = 0;
    std::string query_name;
    int32_t query_type = 0;
    std::string strategy;
    int32_t provider_count = 0;
    bool success = false;
    int64_t elapsed_ms = 0;
    std::optional<std::string> selected_provider_id;
    std::optional<int64_t> selected_elapsed_ms;
    std::optional<std::string> winner_provider_id;
    std::optional<int64_t> winner_elapsed_ms;
    bool fallback_used = false;
    bool fallback_success = false;
    std::optional<std::string> message;
};

std::optional<RaceRow> build_race_row(const RaceInput& input, int64_t now_ms);
std::optional<RaceRow> race_row(const RaceInput& input, int64_t now_ms);

struct BootstrapInput {
    std::string ip_id;
    std::string ip_name;
    std::string ip;
    std::string host;
    bool success = false;
    int64_t elapsed_ms = 0;
    bool fallback_used = false;
    std::string error_message;
};

struct BootstrapRow {
    int64_t timestamp = 0;
    std::string ip_id;
    std::string ip_name;
    std::string ip;
    std::string host;
    bool success = false;
    int64_t elapsed_ms = 0;
    bool fallback_used = false;
    std::optional<std::string> message;
};

std::optional<BootstrapRow> build_bootstrap_row(const BootstrapInput& input, int64_t now_ms);
std::optional<BootstrapRow> bootstrap_row(const BootstrapInput& input, int64_t now_ms);

}  // namespace diting::log
