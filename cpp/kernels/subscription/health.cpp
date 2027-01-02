#include "kernels/subscription/health.hpp"

#include "common/json.hpp"

namespace diting::subscription {

const char* health_classify(std::string_view import_state, int64_t rule_count,
                            int64_t last_updated,
                            std::optional<std::string_view> last_result) noexcept {
    const char* cached = rule_count > 0 ? "cached" : "failed";
    if (last_result.has_value()) {
        if (*last_result == "unchanged") {
            return "unchanged";
        }
        if (*last_result == "ok") {
            return "ok";
        }
        if (*last_result == "failed") {
            return cached;
        }
    }
    if (import_state == "failed" || last_updated <= 0) {
        return cached;
    }
    return "ok";
}

json::Value health_classify_request(const json::Value& request) {
    const std::string_view state =
        json::as_str(json::member(request, "importState")).value_or("ready");
    const int64_t rule_count = json::as_i64(json::member(request, "ruleCount")).value_or(0);
    const int64_t last_updated = json::as_i64(json::member(request, "lastUpdated")).value_or(0);
    const auto last_result = json::as_str(json::member(request, "lastResult"));
    json::Value answer = json::Value::object();
    answer["status"] = health_classify(state, rule_count, last_updated, last_result);
    return answer;
}

json::Value health_summary_request(const json::Value& request) {
    int64_t ok = 0;
    int64_t unchanged = 0;
    int64_t cached = 0;
    int64_t failed = 0;
    const json::Value* rows = json::member(request, "rows");
    if (rows != nullptr && rows->is_array()) {
        for (const auto& row : *rows) {
            const std::string_view state =
                json::as_str(json::member(row, "importState")).value_or("ready");
            const int64_t rule_count = json::as_i64(json::member(row, "ruleCount")).value_or(0);
            const int64_t last_updated =
                json::as_i64(json::member(row, "lastUpdated")).value_or(0);
            const char* status = health_classify(state, rule_count, last_updated, std::nullopt);
            if (std::string_view(status) == "ok") {
                ok += 1;
            } else if (std::string_view(status) == "unchanged") {
                unchanged += 1;
            } else if (std::string_view(status) == "cached") {
                cached += 1;
            } else {
                failed += 1;
            }
        }
    }
    json::Value answer = json::Value::object();
    answer["ok"] = ok;
    answer["unchanged"] = unchanged;
    answer["cached"] = cached;
    answer["failed"] = failed;
    answer["total"] = ok + unchanged + cached + failed;
    return answer;
}

}  // namespace diting::subscription
