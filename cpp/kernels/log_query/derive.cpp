#include "kernels/log_query/log_query.hpp"

#include <algorithm>
#include <cstdint>
#include <map>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/log_query/payload.hpp"
#include "kernels/log_query/util.hpp"

namespace diting::log_query {
namespace {

json::Value dns_feed_item(const json::Value& row, int64_t timestamp) {
    const int64_t query_type = util::i(row, "queryType");
    const std::string query_name = util::s(row, "queryName");
    const std::string result = util::s(row, "result");
    const std::optional<std::string> message = payload::text_in(row, "message");
    const bool connection = dns_is_connection(query_type, query_name, message);
    const bool blocked = dns_is_blocked(result, message);
    const bool rewritten = dns_is_rewritten(result, message);
    const DnsMessageFields fields = dns_message_fields(message);
    json::Value item = json::Value::object();
    item["key"] = "dns-" + std::to_string(util::i(row, "id"));
    item["timestamp"] = timestamp;
    item["source"] = "dns";
    item["status"] = std::string(dns_request_status(result, connection, blocked, rewritten));
    item["title"] = query_name;
    item["packageName"] = payload::nullable_member(row, "packageName");
    item["matchedRule"] = payload::optional_text(fields.blocked_by);
    item["message"] = payload::optional_text(message);
    item["cached"] = payload::integer_in(row, "cached") == std::optional<int64_t>(1);
    item["elapsedMs"] = payload::optional_integer(fields.elapsed_ms);
    item["blockSubscriptionId"] =
        payload::optional_integer(payload::integer_in(row, "blockSubscriptionId"));
    return item;
}

json::Value http_feed_item(const json::Value& row, int64_t timestamp) {
    const std::string outcome = util::s(row, "outcome");
    json::Value item = json::Value::object();
    item["key"] = "https-" + std::to_string(util::i(row, "id"));
    item["timestamp"] = timestamp;
    item["source"] = "https";
    item["status"] = std::string(http_request_status(outcome));
    item["title"] = payload::text_in(row, "authority").value_or(std::string());
    item["protocol"] = util::s(row, "protocol");
    item["packageName"] = util::s(row, "packageName");
    item["matchedRule"] = payload::nullable_member(row, "matchedRule");
    item["message"] = json::Value(nullptr);
    item["cached"] = false;
    item["elapsedMs"] = json::Value(nullptr);
    item["blockSubscriptionId"] =
        payload::optional_integer(payload::integer_in(row, "blockSubscriptionId"));
    return item;
}

std::optional<json::Value> feed(const json::Value& request) {
    int64_t limit = payload::integer_or(request, "limit", 0);
    if (limit < 0) {
        limit = 0;
    }
    const json::Value* dns = payload::list(request, "dns");
    const json::Value* http = payload::list(request, "http");
    const int64_t dns_count = dns == nullptr ? 0 : static_cast<int64_t>(dns->size());
    const int64_t http_count = http == nullptr ? 0 : static_cast<int64_t>(http->size());
    const bool has_more = dns_count >= limit || http_count >= limit;
    struct Entry {
        int64_t timestamp;
        bool is_dns;
        const json::Value* row;
    };
    std::vector<Entry> entries;
    entries.reserve(static_cast<size_t>(dns_count + http_count));
    if (dns != nullptr) {
        for (const auto& row : *dns) {
            entries.push_back(Entry{util::i(payload::object(row), "timestamp"), true, &row});
        }
    }
    if (http != nullptr) {
        for (const auto& row : *http) {
            entries.push_back(Entry{util::i(payload::object(row), "timestamp"), false, &row});
        }
    }
    std::stable_sort(entries.begin(), entries.end(),
                     [](const Entry& left, const Entry& right) {
                         return left.timestamp > right.timestamp;
                     });
    const size_t take = limit > static_cast<int64_t>(entries.size())
                            ? entries.size()
                            : static_cast<size_t>(limit);
    json::Value merged = json::Value::array();
    for (size_t index = 0; index < take; ++index) {
        const Entry& entry = entries[index];
        const json::Value& map = payload::object(*entry.row);
        if (entry.is_dns) {
            merged.push_back(dns_feed_item(map, entry.timestamp));
        } else {
            merged.push_back(http_feed_item(map, entry.timestamp));
        }
    }
    json::Value answer = json::Value::object();
    answer["items"] = std::move(merged);
    answer["hasMore"] = has_more;
    return answer;
}

std::optional<json::Value> app_counts(const json::Value& request) {
    std::map<std::string, int64_t> merged;
    const auto accumulate = [&](const json::Value* list) {
        if (list == nullptr) {
            return;
        }
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            const std::string name = util::s(row, "packageName");
            if (name.empty()) {
                continue;
            }
            merged[name] += util::i(row, "count");
        }
    };
    accumulate(payload::list(request, "dns"));
    accumulate(payload::list(request, "http"));
    std::vector<std::pair<std::string, int64_t>> rows(merged.begin(), merged.end());
    std::stable_sort(rows.begin(), rows.end(),
                     [](const auto& left, const auto& right) {
                         if (left.second != right.second) {
                             return left.second > right.second;
                         }
                         return unicode::compare_utf16(left.first, right.first) < 0;
                     });
    json::Value items = json::Value::array();
    for (const auto& [package_name, count] : rows) {
        json::Value item = json::Value::object();
        item["packageName"] = package_name;
        item["count"] = count;
        items.push_back(std::move(item));
    }
    json::Value answer = json::Value::object();
    answer["items"] = std::move(items);
    return answer;
}

std::optional<json::Value> race_board(const json::Value& request) {
    const json::Value& summary = util::child(request, "summary");
    json::Value entries = json::Value::array();
    const json::Value* ranking = payload::list(request, "ranking");
    if (ranking != nullptr) {
        for (const auto& item : *ranking) {
            const json::Value& row = payload::object(item);
            const std::string provider_id = util::s(row, "providerId");
            if (provider_id.empty()) {
                continue;
            }
            json::Value entry = json::Value::object();
            entry["provider"] = util::resolved_name(request, provider_id);
            entry["wins"] = util::i(row, "wins");
            entry["averageLatencyMs"] = util::i(row, "averageLatencyMs");
            entries.push_back(std::move(entry));
        }
    }
    json::Value summary_answer = json::Value::object();
    summary_answer["requests"] = util::i(summary, "requests");
    summary_answer["failures"] = util::i(summary, "failures");
    summary_answer["averageLatencyMs"] = util::i(summary, "averageLatencyMs");
    json::Value answer = json::Value::object();
    answer["summary"] = std::move(summary_answer);
    answer["entries"] = std::move(entries);
    return answer;
}

std::optional<json::Value> race_stats(const json::Value& request) {
    const json::Value& summary = util::child(request, "summary");
    json::Value entries = json::Value::array();
    if (const json::Value* ranking = payload::list(request, "ranking"); ranking != nullptr) {
        for (const auto& item : *ranking) {
            const json::Value& row = payload::object(item);
            const std::string provider_id = util::s(row, "providerId");
            if (provider_id.empty()) {
                continue;
            }
            json::Value entry = json::Value::object();
            entry["name"] = util::resolved_name(request, provider_id);
            entry["wins"] = util::i(row, "wins");
            entry["averageLatencyMs"] = util::i(row, "averageLatencyMs");
            entries.push_back(std::move(entry));
        }
    }
    json::Value strategies = json::Value::array();
    if (const json::Value* list = payload::list(request, "strategy"); list != nullptr) {
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            json::Value entry = json::Value::object();
            entry["strategy"] = util::s(row, "strategy");
            entry["requests"] = util::i(row, "requests");
            entry["successes"] = util::i(row, "successes");
            entry["failures"] = util::i(row, "failures");
            entry["averageElapsedMs"] = util::n(row, "averageElapsedMs");
            entry["fallbackUses"] = util::i(row, "fallbackUses");
            entry["fallbackSuccesses"] = util::i(row, "fallbackSuccesses");
            entry["primaryWins"] = util::i(row, "primaryWins");
            strategies.push_back(std::move(entry));
        }
    }
    json::Value smart = json::Value::array();
    if (const json::Value* list = payload::list(request, "smart"); list != nullptr) {
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            const std::string provider_id = util::s(row, "providerId");
            if (provider_id.empty()) {
                continue;
            }
            json::Value entry = json::Value::object();
            entry["name"] = util::resolved_name(request, provider_id);
            entry["selectedCount"] = util::i(row, "selectedCount");
            entry["selectedSuccesses"] = util::i(row, "selectedSuccesses");
            entry["averageElapsedMs"] = util::n(row, "averageElapsedMs");
            smart.push_back(std::move(entry));
        }
    }
    json::Value summary_answer = json::Value::object();
    summary_answer["requests"] = util::i(summary, "requests");
    summary_answer["successes"] = util::i(summary, "successes");
    summary_answer["failures"] = util::i(summary, "failures");
    summary_answer["averageLatencyMs"] = util::i(summary, "averageLatencyMs");
    json::Value answer = json::Value::object();
    answer["summary"] = std::move(summary_answer);
    answer["entries"] = std::move(entries);
    answer["strategyStats"] = std::move(strategies);
    answer["smartSelections"] = std::move(smart);
    return answer;
}

std::optional<json::Value> bootstrap_stats(const json::Value& request) {
    const json::Value* rows = payload::list(request, "rows");
    json::Value answer = bootstrap_summary(rows);
    json::Value ips = json::Value::array();
    if (rows != nullptr) {
        for (const auto& item : *rows) {
            const json::Value& row = payload::object(item);
            json::Value entry = json::Value::object();
            entry["name"] = util::s(row, "name");
            entry["ip"] = util::s(row, "ip");
            entry["attempts"] = util::i(row, "attempts");
            entry["successes"] = util::i(row, "successes");
            entry["averageElapsedMs"] = util::n(row, "averageElapsedMs");
            ips.push_back(std::move(entry));
        }
    }
    answer["ips"] = std::move(ips);
    return answer;
}

std::optional<json::Value> subscription_stats(const json::Value& request) {
    const int64_t total = payload::integer_or(request, "total", 0);
    std::map<int64_t, const json::Value*> subscriptions;
    if (const json::Value* list = payload::list(request, "subscriptions"); list != nullptr) {
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            subscriptions[util::i(row, "id")] = &row;
        }
    }
    std::map<int64_t, int64_t> hits;
    if (const json::Value* list = payload::list(request, "hits"); list != nullptr) {
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            const auto id = payload::integer_in(row, "id");
            if (id.has_value()) {
                hits[*id] += util::i(row, "hits");
            }
        }
    }
    const bool sort_by_name = payload::flag_or(request, "sortByName", false);
    std::vector<int64_t> ids;
    ids.reserve(subscriptions.size() + hits.size());
    for (const auto& [id, row] : subscriptions) {
        (void)row;
        ids.push_back(id);
    }
    for (const auto& [id, count] : hits) {
        (void)count;
        ids.push_back(id);
    }
    std::sort(ids.begin(), ids.end());
    ids.erase(std::unique(ids.begin(), ids.end()), ids.end());
    struct OutputRow {
        int64_t id;
        std::optional<std::string> name;
        bool enabled;
        bool deleted;
        int64_t hits;
        double rate;
    };
    std::vector<OutputRow> output;
    output.reserve(ids.size());
    for (const int64_t id : ids) {
        const auto subscription = subscriptions.find(id);
        const auto hit = hits.find(id);
        const int64_t count = hit == hits.end() ? 0 : hit->second;
        OutputRow row;
        row.id = id;
        if (subscription != subscriptions.end()) {
            row.name = util::s(*subscription->second, "name");
            row.enabled = util::b(*subscription->second, "enabled");
            row.deleted = false;
        } else {
            row.enabled = false;
            row.deleted = true;
        }
        row.hits = count;
        row.rate = util::percent(count, total);
        output.push_back(std::move(row));
    }
    std::stable_sort(output.begin(), output.end(), [&](const OutputRow& left, const OutputRow& right) {
        if (left.hits != right.hits) {
            return left.hits > right.hits;
        }
        if (!sort_by_name) {
            return false;
        }
        const int by_name = unicode::compare_utf16(left.name.value_or(std::string()),
                                                   right.name.value_or(std::string()));
        if (by_name != 0) {
            return by_name < 0;
        }
        return left.id < right.id;
    });
    json::Value items = json::Value::array();
    for (const auto& row : output) {
        json::Value item = json::Value::object();
        item["id"] = row.id;
        item["name"] = payload::optional_text(row.name);
        item["enabled"] = row.enabled;
        item["deleted"] = row.deleted;
        item["hits"] = row.hits;
        item["rate"] = row.rate;
        items.push_back(std::move(item));
    }
    json::Value answer = json::Value::object();
    answer["totalRequests"] = total;
    answer["items"] = std::move(items);
    return answer;
}

std::optional<json::Value> stats_requests(const json::Value& request) {
    const json::Value& dns = util::child(request, "dns");
    const json::Value& http = util::child(request, "http");
    int64_t blocked = util::i(dns, "blocked");
    const json::Value& by_outcome = payload::child_in(http, "byOutcome");
    if (by_outcome.is_object()) {
        for (const auto& [outcome, value] : by_outcome.items()) {
            if (http_request_status(outcome) == "blocked") {
                blocked += json::as_i64(value).value_or(0);
            }
        }
    }
    json::Value answer = json::Value::object();
    answer["total"] = util::i(dns, "total") + util::i(http, "total");
    answer["blocked"] = blocked;
    answer["cached"] = util::i(dns, "cached");
    return answer;
}

std::optional<json::Value> stats_data(const json::Value& request) {
    const int64_t cached = payload::integer_or(request, "cached", 0);
    const double average = payload::number(request, "avgResponseSize").value_or(0.0);
    const int64_t saved =
        payload::round_to_i64(static_cast<double>(cached) * average);
    json::Value answer = json::Value::object();
    answer["saved"] = saved;
    answer["uploaded"] = payload::integer_or(request, "txBytes", 0);
    answer["downloaded"] = payload::integer_or(request, "rxBytes", 0);
    return answer;
}

std::optional<json::Value> traffic_snapshot(const json::Value& request) {
    const json::Value* rows = payload::list(request, "rows");
    int64_t tx = 0;
    int64_t rx = 0;
    if (rows != nullptr) {
        for (const auto& item : *rows) {
            const json::Value& row = payload::object(item);
            tx += util::i(row, "txBytes");
            rx += util::i(row, "rxBytes");
        }
    }
    json::Value answer = json::Value::object();
    answer["rows"] = rows == nullptr ? json::Value::array() : *rows;
    answer["txBytes"] = tx;
    answer["rxBytes"] = rx;
    answer["totalBytes"] = tx + rx;
    answer["startDate"] = payload::text_or_empty(request, "startDate");
    answer["endDate"] = payload::text_or_empty(request, "endDate");
    return answer;
}

}  // namespace

json::Value bootstrap_summary(const json::Value* rows) {
    int64_t attempts = 0;
    int64_t successes = 0;
    int64_t failures = 0;
    double weighted = 0.0;
    if (rows != nullptr) {
        for (const auto& item : *rows) {
            const json::Value& row = payload::object(item);
            const int64_t row_attempts = util::i(row, "attempts");
            attempts += row_attempts;
            successes += util::i(row, "successes");
            failures += util::i(row, "failures");
            weighted += util::n(row, "averageElapsedMs") * static_cast<double>(row_attempts);
        }
    }
    json::Value answer = json::Value::object();
    answer["attempts"] = attempts;
    answer["successes"] = successes;
    answer["failures"] = failures;
    answer["averageElapsedMs"] =
        attempts == 0 ? 0.0 : weighted / static_cast<double>(attempts);
    return answer;
}

json::Value cache_hotspots(const json::Value* rows, int64_t limit) {
    json::Value items = json::Value::array();
    if (rows != nullptr && limit > 0) {
        const size_t take = static_cast<uint64_t>(limit) > rows->size()
                                ? rows->size()
                                : static_cast<size_t>(limit);
        for (size_t index = 0; index < take; ++index) {
            const json::Value& row = payload::object((*rows)[index]);
            json::Value item = json::Value::object();
            item["queryName"] = util::s(row, "domain");
            item["queryType"] = util::i(row, "queryType");
            item["remainingSeconds"] = util::i(row, "remainingTtlSeconds");
            item["responseSize"] = util::i(row, "responseSize");
            item["hitCount"] = util::i(row, "hitCount");
            items.push_back(std::move(item));
        }
    }
    return items;
}

std::optional<json::Value> derive(const json::Value& request) {
    const auto name = json::as_str(json::member(request, "name"));
    if (!name.has_value()) {
        return std::nullopt;
    }
    const std::string_view kind = *name;
    if (kind == "feed") {
        return feed(request);
    }
    if (kind == "appCounts") {
        return app_counts(request);
    }
    if (kind == "race.board") {
        return race_board(request);
    }
    if (kind == "race.stats") {
        return race_stats(request);
    }
    if (kind == "bootstrap.stats") {
        return bootstrap_stats(request);
    }
    if (kind == "subscription.stats") {
        return subscription_stats(request);
    }
    if (kind == "stats.requests") {
        return stats_requests(request);
    }
    if (kind == "stats.data") {
        return stats_data(request);
    }
    if (kind == "traffic.snapshot") {
        return traffic_snapshot(request);
    }
    if (kind == "cache.hotspots") {
        json::Value answer = json::Value::object();
        answer["items"] = cache_hotspots(payload::list(request, "rows"),
                                         payload::integer_or(request, "limit", 0));
        return answer;
    }
    if (kind == "overview") {
        return overview(request);
    }
    return std::nullopt;
}

}  // namespace diting::log_query
