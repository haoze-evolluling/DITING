#include "kernels/log_query/log_query.hpp"

#include <limits>
#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"
#include "kernels/log_query/payload.hpp"

namespace diting::log_query {
namespace {

bool contains(const std::optional<std::string>& message, std::string_view needle) {
    return message.has_value() && message->find(needle) != std::string::npos;
}

bool starts_with(std::string_view text, std::string_view prefix) {
    return text.size() >= prefix.size() && text.substr(0, prefix.size()) == prefix;
}

std::optional<int64_t> try_parse_int(std::string_view value) {
    const bool has_sign = !value.empty() && (value.front() == '+' || value.front() == '-');
    const int64_t sign = (!value.empty() && value.front() == '-') ? -1 : 1;
    std::string_view digits = has_sign ? value.substr(1) : value;
    if (digits.empty()) {
        return std::nullopt;
    }
    for (const char ch : digits) {
        if (ch < '0' || ch > '9') {
            return std::nullopt;
        }
    }
    int64_t number = 0;
    for (const char ch : digits) {
        const int64_t digit = ch - '0';
        if (number > (std::numeric_limits<int64_t>::max() - digit) / 10) {
            return std::nullopt;
        }
        number = number * 10 + digit;
    }
    return sign * number;
}

}  // namespace

bool dns_is_connection(int64_t query_type, std::string_view query_name,
                       const std::optional<std::string>& message) {
    return query_type == 0 || starts_with(query_name, "TCP ") || starts_with(query_name, "UDP ") ||
           contains(message, "blocked_by=connection");
}

bool dns_is_blocked(std::string_view result, const std::optional<std::string>& message) {
    return result == "BLOCKED" || contains(message, "blocked_by=firewall:");
}

bool dns_is_rewritten(std::string_view result, const std::optional<std::string>& message) {
    return result == "REWRITTEN" || contains(message, "blocked_by=rewrite=") ||
           contains(message, "matched rewrite rule") || contains(message, "复写") ||
           contains(message, "覆写");
}

std::string_view dns_log_status(std::string_view result, bool is_connection, bool cached) {
    if (result == "BLOCKED") {
        return "filtered";
    }
    if (result == "ERROR") {
        return "failed";
    }
    if (is_connection) {
        return "bypassed";
    }
    if (cached) {
        return "cached";
    }
    return "passed";
}

std::string_view dns_request_status(std::string_view result, bool is_connection, bool is_blocked,
                                    bool is_rewritten) {
    if (is_connection) {
        return is_blocked ? "blocked" : "bypassed";
    }
    if (is_rewritten) {
        return "rewritten";
    }
    if (result == "PASSED") {
        return "passed";
    }
    if (result == "BLOCKED") {
        return "blocked";
    }
    return "error";
}

std::string_view http_request_status(std::string_view outcome) {
    if (outcome == "allowed") {
        return "passed";
    }
    if (outcome == "rewritten") {
        return "rewritten";
    }
    if (outcome == "blocked" || outcome == "invalid") {
        return "blocked";
    }
    if (outcome == "passthrough" || outcome == "bypassed" || outcome == "unsupported_protocol" ||
        outcome == "resource_bypass") {
        return "bypassed";
    }
    return "error";
}

std::string_view http_log_status(std::string_view outcome) {
    if (outcome == "allowed" || outcome == "rewritten") {
        return "passed";
    }
    if (outcome == "blocked" || outcome == "invalid") {
        return "filtered";
    }
    if (outcome == "passthrough" || outcome == "bypassed" || outcome == "unsupported_protocol" ||
        outcome == "resource_bypass") {
        return "bypassed";
    }
    return "failed";
}

bool http_outcome_is_passed(std::string_view outcome) {
    return http_log_status(outcome) == "passed";
}

DnsMessageFields dns_message_fields(const std::optional<std::string>& message) {
    DnsMessageFields fields;
    if (!message.has_value() || message->empty()) {
        return fields;
    }
    const std::string_view text(*message);
    size_t start = 0;
    while (start <= text.size()) {
        const size_t comma = text.find(',', start);
        const size_t end = comma == std::string_view::npos ? text.size() : comma;
        const std::string_view raw = text.substr(start, end - start);
        const std::string_view token = unicode::trim(raw);
        const size_t separator = token.find('=');
        if (separator != std::string_view::npos && separator != 0) {
            const std::string_view key = unicode::trim(token.substr(0, separator));
            const std::string_view value = unicode::trim(token.substr(separator + 1));
            if (!value.empty()) {
                if (key == "app") {
                    fields.app = std::string(value);
                } else if (key == "resolved") {
                    fields.resolved = std::string(value);
                } else if (key == "blocked_by") {
                    fields.blocked_by = std::string(value);
                } else if (key == "error") {
                    fields.error = std::string(value);
                } else if (key == "elapsed") {
                    std::string_view digits = value;
                    if (digits.size() >= 2 && digits.substr(digits.size() - 2) == "ms") {
                        digits = digits.substr(0, digits.size() - 2);
                    }
                    fields.elapsed_ms = try_parse_int(digits);
                }
            }
        }
        if (comma == std::string_view::npos) {
            break;
        }
        start = comma + 1;
    }
    return fields;
}

json::Value dns_message(const std::optional<std::string>& message) {
    const DnsMessageFields fields = dns_message_fields(message);
    json::Value answer = json::Value::object();
    answer["app"] = payload::optional_text(fields.app);
    answer["resolved"] = payload::optional_text(fields.resolved);
    answer["blockedBy"] = payload::optional_text(fields.blocked_by);
    answer["error"] = payload::optional_text(fields.error);
    answer["elapsedMs"] = payload::optional_integer(fields.elapsed_ms);
    return answer;
}

std::optional<int64_t> elapsed_ms(const std::optional<std::string>& message) {
    if (!message.has_value() || message->empty()) {
        return std::nullopt;
    }
    const std::string_view text(*message);
    size_t start = 0;
    while (start <= text.size()) {
        const size_t found = text.find("elapsed=", start);
        if (found == std::string_view::npos) {
            return std::nullopt;
        }
        const std::string_view after = text.substr(found + 8);
        size_t digits = 0;
        while (digits < after.size() && after[digits] >= '0' && after[digits] <= '9') {
            ++digits;
        }
        if (digits > 0 && after.substr(digits).size() >= 2 &&
            after.substr(digits, 2) == "ms") {
            return try_parse_int(after.substr(0, digits));
        }
        start = found + 1;
    }
    return std::nullopt;
}

}  // namespace diting::log_query
