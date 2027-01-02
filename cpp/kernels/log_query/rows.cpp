#include "kernels/log_query/log_query.hpp"

#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/log_query/payload.hpp"
#include "kernels/log_query/util.hpp"

namespace diting::log_query {
namespace {

json::Value optional_value(const json::Value& map, std::string_view key) {
    return payload::nullable_member(map, key);
}

bool is_one(const json::Value& map, std::string_view key) {
    return payload::integer_in(map, key) == std::optional<int64_t>(1);
}

json::Value dns_record(const json::Value& map) {
    const std::string query_name = util::s(map, "queryName");
    const std::optional<std::string> result_text = payload::text_in(map, "result");
    const std::string result = result_text.value_or(std::string("PASSED"));
    const std::optional<std::string> message = payload::text_in(map, "message");
    const bool cached = is_one(map, "cached");
    const int64_t query_type = payload::integer_in(map, "queryType").value_or(1);
    const bool connection = dns_is_connection(query_type, query_name, message);
    json::Value row = json::Value::object();
    row["timestamp"] = util::i(map, "timestamp");
    row["domain"] = query_name;
    row["queryType"] = query_type;
    row["result"] = result;
    row["cached"] = cached;
    row["message"] = payload::optional_text(message);
    row["packageName"] = optional_value(map, "packageName");
    row["isConnection"] = connection;
    row["logStatus"] = std::string(dns_log_status(result, connection, cached));
    return row;
}

json::Value dns_row(const json::Value& map) {
    const std::string query_name = util::s(map, "queryName");
    const std::string result = util::s(map, "result");
    const std::optional<std::string> message = payload::text_in(map, "message");
    const int64_t query_type = util::i(map, "queryType");
    const bool connection = dns_is_connection(query_type, query_name, message);
    const bool blocked = dns_is_blocked(result, message);
    const bool rewritten = dns_is_rewritten(result, message);
    json::Value row = json::Value::object();
    row["id"] = util::i(map, "id");
    row["timestamp"] = util::i(map, "timestamp");
    row["queryName"] = query_name;
    row["queryType"] = query_type;
    row["result"] = result;
    row["cached"] = is_one(map, "cached");
    row["message"] = payload::optional_text(message);
    row["packageName"] = optional_value(map, "packageName");
    row["blockSubscriptionId"] = payload::optional_integer(payload::integer_in(map, "blockSubscriptionId"));
    row["isConnection"] = connection;
    row["isBlocked"] = blocked;
    row["isRewritten"] = rewritten;
    row["status"] = std::string(dns_request_status(result, connection, blocked, rewritten));
    row["messageFields"] = dns_message(message);
    return row;
}

json::Value http_row(const json::Value& map) {
    const std::string outcome = util::s(map, "outcome");
    json::Value row = json::Value::object();
    row["id"] = util::i(map, "id");
    row["timestamp"] = util::i(map, "timestamp");
    row["packageName"] = util::s(map, "packageName");
    row["protocol"] = util::s(map, "protocol");
    row["outcome"] = outcome;
    row["authority"] = optional_value(map, "authority");
    row["matchedRule"] = optional_value(map, "matchedRule");
    row["blockSubscriptionId"] = payload::optional_integer(payload::integer_in(map, "blockSubscriptionId"));
    row["status"] = std::string(http_request_status(outcome));
    row["logStatus"] = std::string(http_log_status(outcome));
    return row;
}

json::Value export_row(const json::Value& map) {
    if (util::s(map, "origin") == "https") {
        const std::string outcome = util::s(map, "outcome");
        json::Value row = json::Value::object();
        row["key"] = "https-" + std::to_string(util::i(map, "id"));
        row["timestamp"] = util::i(map, "timestamp");
        row["source"] = "https";
        row["status"] = std::string(http_request_status(outcome));
        row["title"] = util::s(map, "authority");
        row["protocol"] = util::s(map, "protocol");
        row["packageName"] = util::s(map, "packageName");
        row["matchedRule"] = optional_value(map, "matchedRule");
        row["blockSubscriptionId"] = payload::optional_integer(payload::integer_in(map, "blockSubscriptionId"));
        return row;
    }
    const std::string query_name = util::s(map, "queryName");
    const std::string result = util::s(map, "result");
    const std::optional<std::string> message = payload::text_in(map, "message");
    const int64_t query_type = util::i(map, "queryType");
    const bool cached = is_one(map, "cached");
    const bool connection = dns_is_connection(query_type, query_name, message);
    const bool blocked = dns_is_blocked(result, message);
    const bool rewritten = dns_is_rewritten(result, message);
    const DnsMessageFields fields = dns_message_fields(message);
    json::Value row = json::Value::object();
    row["key"] = "dns-" + std::to_string(util::i(map, "id"));
    row["timestamp"] = util::i(map, "timestamp");
    row["source"] = "dns";
    row["status"] = std::string(dns_request_status(result, connection, blocked, rewritten));
    row["title"] = query_name;
    row["packageName"] = optional_value(map, "packageName");
    row["matchedRule"] = payload::optional_text(fields.blocked_by);
    row["message"] = payload::optional_text(message);
    row["cached"] = cached;
    row["elapsedMs"] = payload::optional_integer(fields.elapsed_ms);
    row["blockSubscriptionId"] = payload::optional_integer(payload::integer_in(map, "blockSubscriptionId"));
    return row;
}

json::Value race_row(const json::Value& map) {
    json::Value row = json::Value::object();
    row["timestamp"] = util::i(map, "timestamp");
    row["queryName"] = util::s(map, "queryName");
    row["strategy"] = util::s(map, "strategy");
    row["providerCount"] = util::i(map, "providerCount");
    row["success"] = is_one(map, "success");
    row["elapsedMs"] = util::i(map, "elapsedMs");
    row["winnerProviderId"] = optional_value(map, "winnerProviderId");
    row["winnerElapsedMs"] = payload::optional_integer(payload::integer_in(map, "winnerElapsedMs"));
    row["message"] = optional_value(map, "message");
    return row;
}

json::Value race_ranking(const json::Value& map) {
    const double average = util::n(map, "avgElapsed");
    json::Value row = json::Value::object();
    row["providerId"] = util::s(map, "providerId");
    row["wins"] = util::i(map, "wins");
    row["averageLatencyMs"] = payload::round_to_i64(average);
    row["averageElapsed"] = average;
    return row;
}

json::Value race_summary(const json::Value& map) {
    const double average = util::n(map, "avgElapsed");
    json::Value row = json::Value::object();
    row["requests"] = util::i(map, "requests");
    row["successes"] = util::i(map, "successes");
    row["failures"] = util::i(map, "failures");
    row["averageLatencyMs"] = payload::round_to_i64(average);
    row["averageElapsed"] = average;
    return row;
}

json::Value race_strategy(const json::Value& map) {
    json::Value row = json::Value::object();
    row["strategy"] = util::s(map, "strategy");
    row["requests"] = util::i(map, "requests");
    row["successes"] = util::i(map, "successes");
    row["failures"] = util::i(map, "failures");
    row["averageElapsedMs"] = util::n(map, "avgElapsedMs");
    row["fallbackUses"] = util::i(map, "fallbackUses");
    row["fallbackSuccesses"] = util::i(map, "fallbackSuccesses");
    row["primaryWins"] = util::i(map, "primaryWins");
    return row;
}

json::Value race_smart(const json::Value& map) {
    json::Value row = json::Value::object();
    row["providerId"] = util::s(map, "providerId");
    row["selectedCount"] = util::i(map, "selectedCount");
    row["selectedSuccesses"] = util::i(map, "selectedSuccesses");
    row["averageElapsedMs"] = util::n(map, "avgSelectedElapsedMs");
    return row;
}

json::Value bootstrap_stat(const json::Value& map) {
    json::Value row = json::Value::object();
    row["id"] = util::s(map, "ipId");
    row["name"] = util::s(map, "ipName");
    row["ip"] = util::s(map, "ip");
    row["attempts"] = util::i(map, "attempts");
    row["successes"] = util::i(map, "successes");
    row["failures"] = util::i(map, "failures");
    row["averageElapsedMs"] = optional_value(map, "avgElapsedMs");
    return row;
}

json::Value cache_entry(const json::Value& map, int64_t now) {
    const int64_t expires_at = util::i(map, "expiresAt");
    const int64_t remaining = expires_at - now;
    json::Value row = json::Value::object();
    row["domain"] = util::s(map, "queryName");
    row["queryType"] = payload::integer_in(map, "queryType").value_or(1);
    row["expiresAt"] = expires_at;
    row["hitCount"] = util::i(map, "hitCount");
    row["originalTtlSeconds"] = util::i(map, "originalTtlSeconds");
    row["responseSize"] = util::i(map, "responseSize");
    row["remainingTtlSeconds"] = remaining <= 0 ? 0 : remaining / 1000;
    return row;
}

json::Value traffic_row(const json::Value& map) {
    json::Value row = json::Value::object();
    row["date"] = util::s(map, "date");
    row["packageName"] = util::s(map, "package_name");
    row["appName"] = util::s(map, "app_name");
    row["txBytes"] = util::i(map, "tx_bytes");
    row["rxBytes"] = util::i(map, "rx_bytes");
    row["updatedAt"] = util::i(map, "updated_at");
    return row;
}

json::Value traffic_series(const json::Value& map) {
    json::Value row = json::Value::object();
    row["date"] = util::s(map, "date");
    row["hour"] = payload::optional_integer(payload::integer_in(map, "hour"));
    row["txBytes"] = util::i(map, "tx_bytes");
    row["rxBytes"] = util::i(map, "rx_bytes");
    return row;
}

json::Value subscription_row(const json::Value& map) {
    json::Value row = json::Value::object();
    row["id"] = util::i(map, "id");
    row["name"] = util::s(map, "name");
    row["enabled"] = is_one(map, "enabled");
    return row;
}

json::Value dns_daily(const json::Value* row) {
    const auto read = [&](std::string_view key) { return row == nullptr ? int64_t(0) : util::i(*row, key); };
    const int64_t total = read("total");
    const int64_t blocked = read("blocked");
    const int64_t error = read("error");
    const int64_t bypassed = read("bypassed");
    const int64_t cached = read("cached");
    const int64_t samples = read("samples");
    const int64_t elapsed_total = read("elapsedTotal");
    int64_t passed = total - blocked - error - bypassed;
    if (passed < 0) {
        passed = 0;
    }
    const int64_t lookups = passed + error;
    json::Value answer = json::Value::object();
    answer["total"] = total;
    answer["passed"] = passed;
    answer["blocked"] = blocked;
    answer["error"] = error;
    answer["bypassed"] = bypassed;
    answer["cached"] = cached;
    answer["averageLatencyMs"] = samples == 0 ? int64_t(0) : elapsed_total / samples;
    answer["latencySamples"] = samples;
    answer["cacheHitRate"] = lookups == 0 ? 0.0
                                          : static_cast<double>(cached) / static_cast<double>(lookups);
    return answer;
}

json::Value http_daily(const json::Value* rows) {
    json::Value by_outcome = json::Value::object();
    int64_t total = 0;
    if (rows != nullptr) {
        for (const auto& item : *rows) {
            const json::Value& map = payload::object(item);
            const int64_t count = util::i(map, "count");
            by_outcome[util::s(map, "outcome")] = count;
            total += count;
        }
    }
    json::Value answer = json::Value::object();
    answer["total"] = total;
    answer["byOutcome"] = by_outcome;
    return answer;
}

}  // namespace

std::optional<json::Value> rows(const json::Value& request) {
    const auto kind_value = json::as_str(json::member(request, "kind"));
    if (!kind_value.has_value()) {
        return std::nullopt;
    }
    const std::string_view kind = *kind_value;
    const int64_t now = payload::integer_or(request, "nowMs", 0);
    if (kind == "dns.daily") {
        const json::Value* list = payload::list(request, "rows");
        const json::Value* first = list != nullptr && !list->empty() ? &(*list)[0] : nullptr;
        json::Value items = json::Value::array();
        if (first != nullptr) {
            items.push_back(dns_daily(&payload::object(*first)));
        } else {
            items.push_back(dns_daily(nullptr));
        }
        json::Value answer = json::Value::object();
        answer["items"] = std::move(items);
        return answer;
    }
    if (kind == "http.daily") {
        json::Value items = json::Value::array();
        items.push_back(http_daily(payload::list(request, "rows")));
        json::Value answer = json::Value::object();
        answer["items"] = std::move(items);
        return answer;
    }
    json::Value items = json::Value::array();
    const json::Value* list = payload::list(request, "rows");
    if (list != nullptr) {
        for (const auto& item : *list) {
            const json::Value& map = payload::object(item);
            std::optional<json::Value> parsed;
            if (kind == "dns.record") {
                parsed = dns_record(map);
            } else if (kind == "dns.row") {
                parsed = dns_row(map);
            } else if (kind == "http.row") {
                parsed = http_row(map);
            } else if (kind == "export.row") {
                parsed = export_row(map);
            } else if (kind == "race.row") {
                parsed = race_row(map);
            } else if (kind == "race.ranking") {
                parsed = race_ranking(map);
            } else if (kind == "race.summary") {
                parsed = race_summary(map);
            } else if (kind == "race.strategy") {
                parsed = race_strategy(map);
            } else if (kind == "race.smart") {
                parsed = race_smart(map);
            } else if (kind == "bootstrap.stat") {
                parsed = bootstrap_stat(map);
            } else if (kind == "cache.entry") {
                parsed = cache_entry(map, now);
            } else if (kind == "traffic.row") {
                parsed = traffic_row(map);
            } else if (kind == "traffic.series") {
                parsed = traffic_series(map);
            } else if (kind == "subscription.row") {
                parsed = subscription_row(map);
            } else if (kind == "subscriptionHit") {
                json::Value row = json::Value::object();
                row["id"] = payload::optional_integer(payload::integer_in(map, "id"));
                row["hits"] = util::i(map, "hits");
                parsed = std::move(row);
            } else if (kind == "packageCount") {
                json::Value row = json::Value::object();
                row["packageName"] = util::s(map, "packageName");
                row["count"] = util::i(map, "count");
                parsed = std::move(row);
            } else if (kind == "cacheLastHit") {
                json::Value row = json::Value::object();
                row["queryName"] = util::s(map, "queryName");
                row["queryType"] = payload::integer_in(map, "queryType").value_or(1);
                row["lastHitAt"] = payload::optional_integer(payload::integer_in(map, "lastHitAt"));
                parsed = std::move(row);
            } else if (kind == "count") {
                json::Value row = json::Value::object();
                row["n"] = util::i(map, "n");
                parsed = std::move(row);
            } else {
                return std::nullopt;
            }
            items.push_back(std::move(*parsed));
        }
    }
    json::Value answer = json::Value::object();
    answer["items"] = std::move(items);
    return answer;
}

}  // namespace diting::log_query
