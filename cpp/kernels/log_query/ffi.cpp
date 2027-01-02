#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/export.hpp"
#include "common/ffi_abi.hpp"
#include "common/json.hpp"
#include "kernels/log_query/log_query.hpp"
#include "kernels/log_query/payload.hpp"

namespace diting::log_query {

constexpr uint32_t kAbiVersion = 1;
constexpr char kMagic[4] = {'D', 'L', 'Q', '1'};

namespace {

std::optional<json::Value> classify_op(const json::Value& request) {
    const auto op_value = json::as_str(json::member(request, "op"));
    if (!op_value.has_value()) {
        return std::nullopt;
    }
    const std::string_view op = *op_value;
    const int64_t query_type = payload::integer_or(request, "queryType", 0);
    const std::string query_name = payload::text_or_empty(request, "queryName");
    const std::optional<std::string> message = payload::text(request, "message");
    const std::string result = payload::text_or_empty(request, "result");
    const std::string outcome = payload::text_or_empty(request, "outcome");
    const bool connection = dns_is_connection(query_type, query_name, message);
    const bool blocked = dns_is_blocked(result, message);
    const bool rewritten = dns_is_rewritten(result, message);
    json::Value answer = json::Value::object();
    if (op == "classify.dnsConnection") {
        answer["value"] = connection;
        return answer;
    }
    if (op == "classify.dnsLogStatus") {
        answer["status"] = std::string(dns_log_status(
            result, payload::flag_or(request, "isConnection", false),
            payload::flag_or(request, "cached", false)));
        return answer;
    }
    if (op == "classify.dnsRow") {
        answer["isConnection"] = connection;
        answer["isBlocked"] = blocked;
        answer["isRewritten"] = rewritten;
        answer["status"] = std::string(dns_request_status(result, connection, blocked, rewritten));
        answer["messageFields"] = dns_message(message);
        return answer;
    }
    if (op == "classify.httpRequestStatus") {
        answer["status"] = std::string(http_request_status(outcome));
        return answer;
    }
    if (op == "classify.httpLogStatus") {
        answer["status"] = std::string(http_log_status(outcome));
        return answer;
    }
    if (op == "classify.httpPassed") {
        answer["value"] = http_outcome_is_passed(outcome);
        return answer;
    }
    if (op == "classify.dnsMessage") {
        return dns_message(message);
    }
    if (op == "classify.dnsElapsed") {
        answer["value"] = payload::optional_integer(elapsed_ms(message));
        return answer;
    }
    return std::nullopt;
}

}  // namespace

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op_value = json::as_str(json::member(request, "op"));
    if (!op_value.has_value()) {
        return std::nullopt;
    }
    const std::string_view op = *op_value;
    if (op == "plan") {
        return plan(request);
    }
    if (op == "rows") {
        return rows(request);
    }
    if (op == "derive") {
        return derive(request);
    }
    if (op.size() >= 9 && op.substr(0, 9) == "classify.") {
        return classify_op(request);
    }
    return std::nullopt;
}

}  // namespace diting::log_query

extern "C" {

DITING_EXPORT uint32_t diting_log_query_core_abi_version() {
    return diting::log_query::kAbiVersion;
}

DITING_EXPORT uint8_t* diting_log_query_core_alloc(size_t size) {
    return diting::ffi::alloc_bytes(size);
}

DITING_EXPORT void diting_log_query_core_free(uint8_t* pointer, size_t size) {
    diting::ffi::free_bytes(pointer, size);
}

DITING_EXPORT uint8_t* diting_log_query_core_call(const uint8_t* text, size_t len,
                                                  size_t* out_len) noexcept {
    try {
        const auto request = diting::ffi::parse_request(text, len);
        std::optional<std::string> payload;
        if (request.has_value()) {
            const auto answer = diting::log_query::handle_operation(*request);
            if (answer.has_value()) {
                payload = diting::ffi::make_payload(diting::log_query::kMagic,
                                                    diting::log_query::kAbiVersion, *answer);
            }
        }
        return diting::ffi::respond(std::move(payload), out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

}  // extern "C"
