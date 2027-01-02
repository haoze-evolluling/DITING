#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/json.hpp"

namespace diting::log_query {

struct DnsMessageFields {
    std::optional<std::string> app;
    std::optional<std::string> resolved;
    std::optional<std::string> blocked_by;
    std::optional<std::string> error;
    std::optional<int64_t> elapsed_ms;
};

bool dns_is_connection(int64_t query_type, std::string_view query_name,
                       const std::optional<std::string>& message);
bool dns_is_blocked(std::string_view result, const std::optional<std::string>& message);
bool dns_is_rewritten(std::string_view result, const std::optional<std::string>& message);
std::string_view dns_log_status(std::string_view result, bool is_connection, bool cached);
std::string_view dns_request_status(std::string_view result, bool is_connection, bool is_blocked,
                                    bool is_rewritten);
std::string_view http_request_status(std::string_view outcome);
std::string_view http_log_status(std::string_view outcome);
bool http_outcome_is_passed(std::string_view outcome);
DnsMessageFields dns_message_fields(const std::optional<std::string>& message);
json::Value dns_message(const std::optional<std::string>& message);
std::optional<int64_t> elapsed_ms(const std::optional<std::string>& message);

std::optional<json::Value> rows(const json::Value& request);
std::optional<json::Value> derive(const json::Value& request);
std::optional<json::Value> overview(const json::Value& request);
std::optional<json::Value> plan(const json::Value& request);
std::optional<json::Value> handle_operation(const json::Value& request);

json::Value bootstrap_summary(const json::Value* rows);
json::Value cache_hotspots(const json::Value* rows, int64_t limit);

}  // namespace diting::log_query
