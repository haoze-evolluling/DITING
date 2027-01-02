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
#include "kernels/log_query/payload.hpp"
#include "kernels/log_query/util.hpp"

namespace diting::log_query {
namespace {

struct RecentEntry {
    int64_t timestamp;
    json::Value value;
};

struct BlockEntry {
    int64_t id;
    std::optional<std::string> name;
    bool enabled;
    bool deleted;
    int64_t hits;
    double rate;
};

}  // namespace

std::optional<json::Value> overview(const json::Value& request) {
    const bool filtered = payload::flag_or(request, "filteredMode", false);
    const bool off = payload::flag_or(request, "off", false);
    const json::Value& dns = util::child(request, "dnsDaily");
    const json::Value& http = util::child(request, "httpDaily");
    int64_t http_passed = 0;
    int64_t http_blocked = 0;
    int64_t http_error = 0;
    int64_t http_bypassed = 0;
    const json::Value& by_outcome = payload::child_in(http, "byOutcome");
    if (by_outcome.is_object()) {
        for (const auto& [outcome, value] : by_outcome.items()) {
            const int64_t count = json::as_i64(value).value_or(0);
            if (filtered && http_outcome_is_passed(outcome)) {
                continue;
            }
            const std::string_view status = http_log_status(outcome);
            if (status == "passed") {
                http_passed += count;
            } else if (status == "filtered") {
                http_blocked += count;
            } else if (status == "bypassed") {
                http_bypassed += count;
            } else {
                http_error += count;
            }
        }
    }
    const int64_t dns_passed = filtered ? 0 : util::i(dns, "passed");
    const int64_t dns_bypassed = util::i(dns, "bypassed");
    const int64_t dns_cached = filtered ? 0 : util::i(dns, "cached");
    const int64_t passed = dns_passed + http_passed;
    const int64_t blocked = util::i(dns, "blocked") + http_blocked;
    const int64_t error = util::i(dns, "error") + http_error;
    const int64_t bypassed = dns_bypassed + http_bypassed;

    const json::Value* bootstrap_rows = payload::list(request, "bootstrapRows");
    const json::Value bootstrap = bootstrap_summary(bootstrap_rows);
    const json::Value& race_summary = util::child(request, "race");
    const int64_t total_requests = payload::integer_or(request, "dnsTotal", 0) +
                                   payload::integer_or(request, "httpTotal", 0);
    std::vector<const json::Value*> subscription_rows;
    if (const json::Value* list = payload::list(request, "subscriptions"); list != nullptr) {
        subscription_rows.reserve(list->size());
        for (const auto& item : *list) {
            subscription_rows.push_back(&payload::object(item));
        }
    }
    std::map<int64_t, int64_t> hits;
    const auto collect_hits = [&](const json::Value* list) {
        if (list == nullptr) {
            return;
        }
        for (const auto& item : *list) {
            const json::Value& row = payload::object(item);
            const auto id = payload::integer_in(row, "id");
            if (id.has_value()) {
                hits[*id] += util::i(row, "hits");
            }
        }
    };
    collect_hits(payload::list(request, "dnsHits"));
    collect_hits(payload::list(request, "httpHits"));
    std::vector<BlockEntry> blocks;
    blocks.reserve(hits.size());
    for (const auto& [id, count] : hits) {
        const json::Value* subscription = nullptr;
        for (const json::Value* row : subscription_rows) {
            if (util::i(*row, "id") == id) {
                subscription = row;
                break;
            }
        }
        BlockEntry entry;
        entry.id = id;
        if (subscription != nullptr) {
            entry.name = util::s(*subscription, "name");
            entry.enabled = util::b(*subscription, "enabled");
            entry.deleted = false;
        } else {
            entry.enabled = false;
            entry.deleted = true;
        }
        entry.hits = count;
        entry.rate = util::percent(count, total_requests);
        blocks.push_back(std::move(entry));
    }
    std::stable_sort(blocks.begin(), blocks.end(),
                     [](const BlockEntry& left, const BlockEntry& right) {
                         return left.hits > right.hits;
                     });
    const int64_t subscription_limit = payload::integer_or(request, "subscriptionLimit", 5);
    const size_t block_take =
        subscription_limit <= 0 ? 0
                                : (static_cast<uint64_t>(subscription_limit) > blocks.size()
                                       ? blocks.size()
                                       : static_cast<size_t>(subscription_limit));
    blocks.resize(block_take);

    int64_t recent_limit = payload::integer_or(request, "recentLimit", 5);
    if (recent_limit < 0) {
        recent_limit = 0;
    }
    std::vector<RecentEntry> recent;
    if (!off) {
        const size_t limit_size = static_cast<uint64_t>(recent_limit) > SIZE_MAX
                                      ? SIZE_MAX
                                      : static_cast<size_t>(recent_limit);
        if (const json::Value* list = payload::list(request, "recentDns"); list != nullptr) {
            const size_t take = list->size() < limit_size ? list->size() : limit_size;
            for (size_t index = 0; index < take; ++index) {
                const json::Value& row = payload::object((*list)[index]);
                json::Value entry = json::Value::object();
                entry["source"] = "dns";
                entry["timestamp"] = util::i(row, "timestamp");
                entry["logStatus"] = util::s(row, "logStatus");
                entry["isConnection"] = util::b(row, "isConnection");
                entry["domain"] = util::s(row, "domain");
                entry["queryType"] = util::i(row, "queryType");
                entry["result"] = util::s(row, "result");
                entry["cached"] = util::b(row, "cached");
                entry["message"] = payload::optional_text(payload::text_in(row, "message"));
                entry["packageName"] = payload::nullable_member(row, "packageName");
                recent.push_back(RecentEntry{util::i(row, "timestamp"), std::move(entry)});
            }
        }
        if (const json::Value* list = payload::list(request, "recentHttp"); list != nullptr) {
            for (const auto& item : *list) {
                const json::Value& row = payload::object(item);
                if (filtered && http_outcome_is_passed(util::s(row, "outcome"))) {
                    continue;
                }
                json::Value entry = json::Value::object();
                entry["source"] = "https";
                entry["timestamp"] = util::i(row, "timestamp");
                entry["logStatus"] = util::s(row, "logStatus");
                entry["authority"] = payload::text_in(row, "authority").value_or(std::string());
                entry["protocol"] = util::s(row, "protocol");
                entry["packageName"] = util::s(row, "packageName");
                entry["matchedRule"] = payload::nullable_member(row, "matchedRule");
                entry["outcome"] = util::s(row, "outcome");
                recent.push_back(RecentEntry{util::i(row, "timestamp"), std::move(entry)});
            }
        }
        std::stable_sort(recent.begin(), recent.end(),
                         [](const RecentEntry& left, const RecentEntry& right) {
                             return left.timestamp > right.timestamp;
                         });
        if (recent.size() > limit_size) {
            recent.resize(limit_size);
        }
    }

    int64_t top_limit = payload::integer_or(request, "topLimit", 8);
    if (top_limit < 0) {
        top_limit = 0;
    }
    const size_t top_take = static_cast<uint64_t>(top_limit) > static_cast<uint64_t>(SIZE_MAX)
                                ? SIZE_MAX
                                : static_cast<size_t>(top_limit);
    json::Value winners = json::Value::array();
    if (const json::Value* list = payload::list(request, "raceRanking"); list != nullptr) {
        size_t taken = 0;
        for (const auto& item : *list) {
            if (taken >= top_take) {
                break;
            }
            const json::Value& row = payload::object(item);
            const std::string provider_id = util::s(row, "providerId");
            if (provider_id.empty()) {
                continue;
            }
            json::Value entry = json::Value::object();
            entry["name"] = util::resolved_name(request, provider_id);
            entry["wins"] = util::i(row, "wins");
            entry["averageElapsedMs"] = util::n(row, "averageElapsed");
            winners.push_back(std::move(entry));
            ++taken;
        }
    }
    json::Value bootstrap_ips = json::Value::array();
    if (bootstrap_rows != nullptr) {
        size_t taken = 0;
        for (const auto& item : *bootstrap_rows) {
            if (taken >= top_take) {
                break;
            }
            const json::Value& row = payload::object(item);
            json::Value entry = json::Value::object();
            entry["name"] = util::s(row, "name");
            entry["ip"] = util::s(row, "ip");
            entry["attempts"] = util::i(row, "attempts");
            entry["successes"] = util::i(row, "successes");
            entry["averageElapsedMs"] = util::n(row, "averageElapsedMs");
            bootstrap_ips.push_back(std::move(entry));
            ++taken;
        }
    }

    json::Value breakdown = json::Value::object();
    breakdown["total"] = passed + blocked + error + bypassed;
    breakdown["passed"] = passed;
    breakdown["blocked"] = blocked;
    breakdown["error"] = error;
    breakdown["bypassed"] = bypassed;
    breakdown["cached"] = dns_cached;
    json::Value quality = json::Value::object();
    quality["averageLatencyMs"] =
        util::i(dns, "latencySamples") == 0
            ? json::Value(nullptr)
            : json::Value(util::n(dns, "averageLatencyMs"));
    quality["latencySamples"] = util::i(dns, "latencySamples");
    quality["cacheHitRate"] = filtered ? 0.0 : util::n(dns, "cacheHitRate");
    json::Value race = json::Value::object();
    race["requests"] = util::i(race_summary, "requests");
    race["successes"] = util::i(race_summary, "successes");
    race["averageElapsedMs"] = util::n(race_summary, "averageElapsed");
    json::Value off_mode = json::Value::object();
    off_mode["cacheEntries"] = payload::integer_or(request, "cacheEntries", 0);
    off_mode["cacheHits"] = payload::integer_or(request, "cacheHits", 0);
    off_mode["raceRequests"] = util::i(race_summary, "requests");
    off_mode["bootstrapAttempts"] = json::as_i64(json::member(bootstrap, "attempts")).value_or(0);
    json::Value recent_values = json::Value::array();
    for (auto& entry : recent) {
        recent_values.push_back(std::move(entry.value));
    }
    json::Value block_values = json::Value::array();
    for (const auto& entry : blocks) {
        json::Value item = json::Value::object();
        item["id"] = entry.id;
        item["name"] = payload::optional_text(entry.name);
        item["enabled"] = entry.enabled;
        item["deleted"] = entry.deleted;
        item["hits"] = entry.hits;
        item["rate"] = entry.rate;
        block_values.push_back(std::move(item));
    }

    json::Value answer = json::Value::object();
    answer["breakdown"] = std::move(breakdown);
    answer["quality"] = std::move(quality);
    answer["race"] = std::move(race);
    answer["bootstrap"] = bootstrap;
    answer["offMode"] = std::move(off_mode);
    answer["recent"] = std::move(recent_values);
    answer["cacheHotspots"] = cache_hotspots(payload::list(request, "cacheRows"),
                                             payload::integer_or(request, "recentCacheLimit", 5));
    answer["raceWinners"] = std::move(winners);
    answer["bootstrapIps"] = std::move(bootstrap_ips);
    answer["subscriptionBlocks"] = std::move(block_values);
    return answer;
}

}  // namespace diting::log_query
