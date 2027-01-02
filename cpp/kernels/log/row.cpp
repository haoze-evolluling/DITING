#include "kernels/log/row.hpp"

#include <limits>

#include "common/unicode.hpp"

namespace diting::log {
namespace {

std::optional<int64_t> parse_sub_id(std::string_view token) {
    constexpr std::string_view kPrefix = "sub_";
    if (!token.starts_with(kPrefix)) {
        return std::nullopt;
    }
    const std::string_view rest = token.substr(kPrefix.size());
    if (rest.empty()) {
        return std::nullopt;
    }
    size_t index = 0;
    bool negative = false;
    if (rest[0] == '+' || rest[0] == '-') {
        negative = rest[0] == '-';
        index = 1;
    }
    if (index == rest.size()) {
        return std::nullopt;
    }
    const uint64_t limit = negative ? (uint64_t{1} << 63)
                                    : static_cast<uint64_t>(std::numeric_limits<int64_t>::max());
    uint64_t value = 0;
    for (; index < rest.size(); ++index) {
        const char ch = rest[index];
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
        const uint64_t digit = static_cast<uint64_t>(ch - '0');
        if (value > (limit - digit) / 10) {
            return std::nullopt;
        }
        value = value * 10 + digit;
    }
    if (negative) {
        if (value == (uint64_t{1} << 63)) {
            return std::numeric_limits<int64_t>::min();
        }
        return -static_cast<int64_t>(value);
    }
    return static_cast<int64_t>(value);
}

std::string_view trim_view(std::string_view text) noexcept { return unicode::trim(text); }

std::optional<std::string> dns_message(const DnsInput& input) {
    const std::pair<std::string_view, std::string_view> fields[] = {
        {"app=", input.app},
        {"resolved=", input.resolved},
        {"blocked_by=", input.blocked_by},
        {"error=", input.error},
    };
    std::string message;
    for (const auto& [prefix, value] : fields) {
        if (is_blank(value)) {
            continue;
        }
        if (!message.empty()) {
            message.append(", ");
        }
        message.append(prefix);
        message.append(value);
    }
    if (input.elapsed_ms > 0) {
        if (!message.empty()) {
            message.append(", ");
        }
        message.append("elapsed=");
        message.append(std::to_string(input.elapsed_ms));
        message.append("ms");
    }
    if (message.empty()) {
        return std::nullopt;
    }
    return message;
}

std::string outcome_text(std::string_view outcome) {
    if (is_blank(outcome)) {
        return "error";
    }
    return std::string(outcome);
}

}  // namespace

bool is_blank(std::string_view text) noexcept { return unicode::trim(text).empty(); }

std::string lowercase(std::string_view text) { return unicode::to_lower(text); }

std::optional<LogMode> log_mode_from_tag(uint8_t tag) noexcept {
    switch (tag) {
        case 0:
            return LogMode::All;
        case 1:
            return LogMode::BlockedAndErrors;
        case 2:
            return LogMode::Off;
        default:
            return std::nullopt;
    }
}

std::optional<LogMode> mode_from_tag(int32_t tag) noexcept {
    if (tag < 0 || tag > 255) {
        return std::nullopt;
    }
    return log_mode_from_tag(static_cast<uint8_t>(tag));
}

std::string_view dns_result_str(DnsResult result) noexcept {
    switch (result) {
        case DnsResult::Error:
            return "ERROR";
        case DnsResult::Rewritten:
            return "REWRITTEN";
        case DnsResult::Blocked:
            return "BLOCKED";
        case DnsResult::Passed:
            return "PASSED";
    }
    return "PASSED";
}

uint8_t dns_result_tag(DnsResult result) noexcept { return static_cast<uint8_t>(result); }

DnsResult classify_dns_result(bool blocked, std::string_view blocked_by,
                              std::string_view error) noexcept {
    if (!is_blank(error)) {
        return DnsResult::Error;
    }
    if (blocked_by.starts_with("rewrite=")) {
        return DnsResult::Rewritten;
    }
    if (blocked) {
        return DnsResult::Blocked;
    }
    return DnsResult::Passed;
}

DnsResult dns_result(const DnsInput& input) noexcept {
    return classify_dns_result(input.blocked, input.blocked_by, input.error);
}

std::optional<DnsRow> build_dns_row(const DnsInput& input, LogMode mode, int64_t now_ms) {
    if (is_blank(input.domain)) {
        return std::nullopt;
    }
    const DnsResult result = classify_dns_result(input.blocked, input.blocked_by, input.error);
    if (mode == LogMode::BlockedAndErrors && result == DnsResult::Passed) {
        return std::nullopt;
    }
    DnsRow row;
    row.timestamp = input.timestamp > 0 ? input.timestamp : now_ms;
    row.query_name = lowercase(input.domain);
    row.query_type = input.query_type;
    row.result = result;
    row.message = dns_message(input);
    row.cached = input.cached;
    row.block_subscription_id = subscription_id(input.blocked_by);
    if (!is_blank(input.app)) {
        row.package_name = input.app;
    }
    row.client_ip = input.client_ip;
    row.client_name = input.client_name;
    row.protocol = input.protocol;
    row.upstream_provider = input.upstream_provider;
    row.rcode = input.rcode;
    row.cache_hit = input.cache_hit;
    row.duration_ms = input.elapsed_ms > 0 ? input.elapsed_ms : 0;
    row.ttl = input.ttl > 0 ? input.ttl : 0;
    return row;
}

std::optional<DnsRow> dns_row(const DnsInput& input, LogMode mode, int64_t now_ms) {
    return build_dns_row(input, mode, now_ms);
}

std::optional<int64_t> subscription_id(std::string_view blocked_by) {
    size_t start = 0;
    while (start <= blocked_by.size()) {
        const size_t comma = blocked_by.find(',', start);
        const std::string_view raw =
            comma == std::string_view::npos ? blocked_by.substr(start)
                                            : blocked_by.substr(start, comma - start);
        const std::string_view token = trim_view(raw);
        if (const auto direct = parse_sub_id(token); direct.has_value()) {
            return direct;
        }
        const size_t colon = token.rfind(':');
        if (colon != std::string_view::npos) {
            const std::string_view tail = trim_view(token.substr(colon + 1));
            if (const auto parsed = parse_sub_id(tail); parsed.has_value()) {
                return parsed;
            }
        }
        if (comma == std::string_view::npos) {
            break;
        }
        start = comma + 1;
    }
    return std::nullopt;
}

std::optional<HttpRow> build_http_row(const HttpInput& input, LogMode mode, int64_t now_ms) {
    if (mode == LogMode::Off) {
        return std::nullopt;
    }
    if (mode == LogMode::BlockedAndErrors && is_pass_through(input.outcome)) {
        return std::nullopt;
    }
    HttpRow row;
    row.timestamp = now_ms;
    row.package_name = is_blank(input.package_name) ? std::string("unknown") : input.package_name;
    if (!is_blank(input.authority)) {
        row.authority = input.authority;
    }
    row.protocol = input.protocol;
    row.outcome = outcome_text(input.outcome);
    if (!is_blank(input.matched_rule)) {
        row.matched_rule = input.matched_rule;
    }
    row.block_subscription_id = subscription_id(input.matched_rule);
    return row;
}

std::optional<HttpRow> http_row(const HttpInput& input, LogMode mode, int64_t now_ms) {
    return build_http_row(input, mode, now_ms);
}

std::string normalized_outcome(std::string_view outcome) { return outcome_text(outcome); }

bool is_pass_through(std::string_view outcome) noexcept {
    return outcome == "allowed" || outcome == "passthrough";
}

std::optional<std::string> optional_text(std::string_view value) {
    if (is_blank(value)) {
        return std::nullopt;
    }
    return std::string(value);
}

std::optional<RaceRow> build_race_row(const RaceInput& input, int64_t now_ms) {
    if (is_blank(input.query_name)) {
        return std::nullopt;
    }
    RaceRow row;
    row.timestamp = now_ms;
    row.query_name = lowercase(input.query_name);
    row.query_type = input.query_type;
    row.strategy = input.strategy;
    row.provider_count = input.provider_count;
    row.success = input.success;
    row.elapsed_ms = input.elapsed_ms;
    row.selected_provider_id = optional_text(input.selected_provider_id);
    if (input.selected_elapsed_ms > 0) {
        row.selected_elapsed_ms = input.selected_elapsed_ms;
    }
    row.winner_provider_id = optional_text(input.winner_provider_id);
    if (input.winner_elapsed_ms > 0) {
        row.winner_elapsed_ms = input.winner_elapsed_ms;
    }
    row.fallback_used = input.fallback_used;
    row.fallback_success = input.fallback_success;
    row.message = optional_text(input.error_message);
    return row;
}

std::optional<RaceRow> race_row(const RaceInput& input, int64_t now_ms) {
    return build_race_row(input, now_ms);
}

std::optional<BootstrapRow> build_bootstrap_row(const BootstrapInput& input, int64_t now_ms) {
    if (is_blank(input.host)) {
        return std::nullopt;
    }
    BootstrapRow row;
    row.timestamp = now_ms;
    row.ip_id = is_blank(input.ip_id) ? std::string("unknown") : input.ip_id;
    row.ip_name = is_blank(input.ip_name) ? input.ip_id : input.ip_name;
    row.ip = input.ip;
    row.host = lowercase(input.host);
    row.success = input.success;
    row.elapsed_ms = input.elapsed_ms;
    row.fallback_used = input.fallback_used;
    row.message = optional_text(input.error_message);
    return row;
}

std::optional<BootstrapRow> bootstrap_row(const BootstrapInput& input, int64_t now_ms) {
    return build_bootstrap_row(input, now_ms);
}

}  // namespace diting::log
