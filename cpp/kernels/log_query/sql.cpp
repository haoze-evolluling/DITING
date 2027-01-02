#include "kernels/log_query/log_query.hpp"

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/log_query/payload.hpp"

namespace diting::log_query {
namespace {

struct Plan {
    std::string sql;
    std::vector<json::Value> args;

    explicit Plan(std::string text) : sql(std::move(text)) {}

    Plan& arg(json::Value value) {
        args.push_back(std::move(value));
        return *this;
    }

    json::Value answer() {
        json::Value result = json::Value::object();
        result["sql"] = sql;
        result["args"] = json::Value::array();
        for (auto& value : args) {
            result["args"].push_back(std::move(value));
        }
        return result;
    }
};

int64_t limit_of(const json::Value& request, int64_t fallback) {
    const int64_t limit = payload::integer_or(request, "limit", fallback);
    return limit < 0 ? 0 : limit;
}

std::optional<int64_t> since_arg(const json::Value& request) {
    return payload::integer(request, "since");
}

std::optional<int64_t> before_arg(const json::Value& request) {
    return payload::integer(request, "before");
}

std::optional<int64_t> until_arg(const json::Value& request) {
    return payload::integer(request, "until");
}

std::string like_pattern(std::string_view query) {
    return "%" + unicode::to_lower(unicode::trim(query)) + "%";
}

std::optional<std::string_view> dns_status_clause(std::string_view status) {
    if (status == "passed") {
        return " AND result = 'PASSED' AND queryType > 0 AND queryName NOT LIKE 'TCP %' "
               "AND queryName NOT LIKE 'UDP %' AND (message IS NULL OR (message NOT "
               "LIKE '%blocked_by=connection%' AND message NOT LIKE "
               "'%blocked_by=rewrite=%' AND message NOT LIKE '%matched rewrite "
               "rule%' AND message NOT LIKE '%复写%' AND message NOT LIKE '%覆写%'))";
    }
    if (status == "rewritten") {
        return " AND (result = 'REWRITTEN' OR message LIKE '%blocked_by=rewrite=%' OR "
               "message LIKE '%matched rewrite rule%' OR message LIKE '%复写%' OR "
               "message LIKE '%覆写%') AND queryType > 0 AND queryName NOT LIKE "
               "'TCP %' AND queryName NOT LIKE 'UDP %' AND (message IS NULL OR "
               "message NOT LIKE '%blocked_by=connection%')";
    }
    if (status == "blocked") {
        return " AND (result = 'BLOCKED' OR message LIKE '%blocked_by=firewall:%') "
               "AND (message IS NULL OR (message NOT LIKE '%blocked_by=rewrite=%' "
               "AND message NOT LIKE '%matched rewrite rule%' AND message NOT LIKE "
               "'%复写%' AND message NOT LIKE '%覆写%'))";
    }
    if (status == "error") {
        return " AND result = 'ERROR' AND queryType > 0 AND queryName NOT LIKE 'TCP %' "
               "AND queryName NOT LIKE 'UDP %' AND (message IS NULL OR (message NOT "
               "LIKE '%blocked_by=connection%' AND message NOT LIKE "
               "'%blocked_by=rewrite=%' AND message NOT LIKE '%matched rewrite "
               "rule%' AND message NOT LIKE '%复写%' AND message NOT LIKE '%覆写%'))";
    }
    if (status == "bypassed") {
        return " AND (queryType = 0 OR queryName LIKE 'TCP %' OR queryName LIKE "
               "'UDP %' OR message LIKE '%blocked_by=connection%') AND (message IS "
               "NULL OR message NOT LIKE '%blocked_by=firewall:%')";
    }
    return std::nullopt;
}

std::optional<std::string_view> http_status_clause(std::string_view status) {
    if (status == "passed") {
        return " AND outcome = 'allowed'";
    }
    if (status == "rewritten") {
        return " AND outcome = 'rewritten'";
    }
    if (status == "blocked") {
        return " AND outcome IN ('blocked', 'invalid')";
    }
    if (status == "error") {
        return " AND outcome NOT IN ('allowed', 'rewritten', 'blocked', 'invalid', "
               "'passthrough', 'bypassed', 'unsupported_protocol', "
               "'resource_bypass')";
    }
    if (status == "bypassed") {
        return " AND outcome IN ('passthrough', 'bypassed', 'unsupported_protocol', "
               "'resource_bypass')";
    }
    return std::nullopt;
}

std::string_view table_of(const json::Value& request) {
    const auto table = json::as_str(json::member(request, "table"));
    if (table.has_value() && *table == "http") {
        return "http_request_log";
    }
    return "dns_log";
}

std::vector<std::string> packages_of(const json::Value& request) {
    std::vector<std::string> packages;
    const json::Value* list = payload::list(request, "packages");
    if (list == nullptr) {
        return packages;
    }
    for (const auto& item : *list) {
        const auto text = json::as_str(&item);
        if (!text.has_value() || text->empty()) {
            continue;
        }
        packages.emplace_back(*text);
    }
    return packages;
}

void append_package_filter(Plan& plan, const std::vector<std::string>& packages) {
    if (packages.empty()) {
        return;
    }
    std::string placeholders;
    for (size_t index = 0; index < packages.size(); ++index) {
        if (index > 0) {
            placeholders.append(", ");
        }
        placeholders.push_back('?');
    }
    plan.sql.append(" AND packageName IN (");
    plan.sql.append(placeholders);
    plan.sql.push_back(')');
    for (const auto& package : packages) {
        plan.arg(json::Value(package));
    }
}

Plan request_export_branch(bool is_http, const json::Value& request) {
    const char* table = is_http ? "http_request_log" : "dns_log";
    const char* columns =
        is_http
            ? "id, timestamp, NULL AS queryName, NULL AS queryType, NULL AS result, "
              "NULL AS cached, NULL AS message, packageName, blockSubscriptionId, authority, protocol, "
              "outcome, matchedRule, 'https-' || id AS sortKey"
            : "id, timestamp, queryName, queryType, result, cached, message, packageName, "
              "blockSubscriptionId, NULL AS authority, NULL AS protocol, NULL AS outcome, "
              "NULL AS matchedRule, 'dns-' || id AS sortKey";
    const char* origin = is_http ? "https" : "dns";
    Plan plan(std::string("SELECT '") + origin + "' AS origin, " + columns + " FROM " + table +
              " WHERE 1=1");
    append_package_filter(plan, packages_of(request));
    const std::string status = payload::text_or_empty(request, "status");
    const auto clause = is_http ? http_status_clause(status) : dns_status_clause(status);
    if (clause.has_value()) {
        plan.sql.append(*clause);
    }
    if (const auto since = since_arg(request); since.has_value()) {
        plan.arg(json::Value(*since));
        plan.sql.append(" AND timestamp >= ?");
    }
    if (const auto until = until_arg(request); until.has_value()) {
        plan.arg(json::Value(*until));
        plan.sql.append(" AND timestamp <= ?");
    }
    return plan;
}

}  // namespace

std::optional<json::Value> plan(const json::Value& request) {
    const auto query_value = json::as_str(json::member(request, "name"));
    if (!query_value.has_value()) {
        return std::nullopt;
    }
    const std::string_view query = *query_value;
    if (query == "dns.recent") {
        return Plan("SELECT * FROM dns_log ORDER BY timestamp DESC, id DESC LIMIT " +
                    std::to_string(limit_of(request, 200)))
            .answer();
    }
    if (query == "dns.query.countByPackage") {
        return Plan("SELECT packageName, COUNT(*) AS count FROM dns_log "
                    "WHERE packageName IS NOT NULL AND packageName != '' "
                    "GROUP BY packageName")
            .answer();
    }
    if (query == "dns.query.recent") {
        Plan plan("SELECT * FROM dns_log WHERE 1=1");
        if (const auto package = payload::text(request, "packageName"); package.has_value()) {
            plan.arg(json::Value(*package));
            plan.sql.append(" AND packageName = ?");
        }
        const std::string query_text = payload::text_or_empty(request, "query");
        if (!unicode::trim(query_text).empty()) {
            const json::Value pattern(like_pattern(query_text));
            plan.arg(pattern).arg(pattern).arg(pattern);
            plan.sql.append(" AND (queryName LIKE ? OR packageName LIKE ? "
                            "OR message LIKE ?)");
        }
        const std::string status = payload::text_or_empty(request, "status");
        if (const auto clause = dns_status_clause(status); clause.has_value()) {
            plan.sql.append(*clause);
        }
        if (const auto before = before_arg(request); before.has_value()) {
            plan.arg(json::Value(*before));
            plan.sql.append(" AND timestamp <= ?");
        }
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        plan.sql.append(" ORDER BY timestamp DESC, id DESC LIMIT " +
                        std::to_string(limit_of(request, 200)));
        return std::move(plan).answer();
    }
    if (query == "dns.daily") {
        return Plan("SELECT COUNT(*) AS total, "
                    "COALESCE(SUM(result = 'BLOCKED'), 0) AS blocked, "
                    "COALESCE(SUM(result = 'ERROR'), 0) AS error, "
                    "COALESCE(SUM(result NOT IN ('BLOCKED', 'ERROR') AND isConn = 1), 0) AS bypassed, "
                    "COALESCE(SUM(result NOT IN ('BLOCKED', 'ERROR') AND cached = 1 AND isConn = 0), 0) AS cached, "
                    "COALESCE(SUM(e IS NOT NULL), 0) AS samples, "
                    "COALESCE(SUM(e), 0) AS elapsedTotal "
                    "FROM (SELECT result, cached, "
                    "CASE WHEN queryType = 0 OR substr(queryName, 1, 4) IN ('TCP ', 'UDP ') OR "
                    "instr(COALESCE(message, ''), 'blocked_by=connection') > 0 THEN 1 ELSE 0 END AS isConn, "
                    "CASE WHEN p > 0 AND substr(message, p + 8, 1) BETWEEN '0' AND '9' "
                    "THEN CAST(substr(message, p + 8) AS INTEGER) END AS e "
                    "FROM (SELECT result, cached, queryType, queryName, message, "
                    "instr(message, 'elapsed=') AS p "
                    "FROM dns_log WHERE timestamp >= ?))")
            .arg(json::Value(since_arg(request).value_or(0)))
            .answer();
    }
    if (query == "dns.blockedErrors.recent") {
        return Plan("SELECT * FROM dns_log WHERE result IN ('BLOCKED', 'ERROR') "
                    "ORDER BY timestamp DESC, id DESC LIMIT " +
                    std::to_string(limit_of(request, 5)))
            .answer();
    }
    if (query == "dns.topDomains") {
        return Plan("SELECT queryName AS domain, COUNT(*) AS count FROM dns_log "
                    "WHERE result = 'BLOCKED' AND timestamp >= ? "
                    "GROUP BY queryName ORDER BY count DESC, domain ASC LIMIT ?")
            .arg(json::Value(since_arg(request).value_or(0)))
            .arg(json::Value(limit_of(request, 20)))
            .answer();
    }
    if (query == "dns.topReasons") {
        return Plan("SELECT reason, COUNT(*) AS count FROM (SELECT CASE "
                    "WHEN instr(message, 'blocked_by=') > 0 THEN CASE "
                    "WHEN instr(substr(message, instr(message, 'blocked_by=') + 11), ' ') > 0 THEN "
                    "substr(message, instr(message, 'blocked_by=') + 11, "
                    "instr(substr(message, instr(message, 'blocked_by=') + 11), ' ') - 1) "
                    "ELSE substr(message, instr(message, 'blocked_by=') + 11) END "
                    "ELSE 'unknown' END AS reason "
                    "FROM dns_log WHERE result = 'BLOCKED' AND timestamp >= ?) "
                    "WHERE reason != '' GROUP BY reason ORDER BY count DESC, reason ASC LIMIT ?")
            .arg(json::Value(since_arg(request).value_or(0)))
            .arg(json::Value(limit_of(request, 20)))
            .answer();
    }
    if (query == "dns.blockedCount") {
        return Plan("SELECT COUNT(*) AS n FROM dns_log WHERE result = 'BLOCKED' AND timestamp >= ?")
            .arg(json::Value(since_arg(request).value_or(0)))
            .answer();
    }
    if (query == "http.query.countByPackage") {
        return Plan("SELECT packageName, COUNT(*) AS count FROM http_request_log "
                    "WHERE packageName != '' GROUP BY packageName")
            .answer();
    }
    if (query == "http.query.recent") {
        Plan plan("SELECT * FROM http_request_log WHERE 1=1");
        if (const auto package = payload::text(request, "packageName"); package.has_value()) {
            plan.arg(json::Value(*package));
            plan.sql.append(" AND packageName = ?");
        }
        const std::string query_text = payload::text_or_empty(request, "query");
        if (!unicode::trim(query_text).empty()) {
            const json::Value pattern(like_pattern(query_text));
            plan.arg(pattern).arg(pattern).arg(pattern);
            plan.sql.append(" AND (authority LIKE ? OR packageName LIKE ? "
                            "OR matchedRule LIKE ?)");
        }
        const std::string status = payload::text_or_empty(request, "status");
        if (const auto clause = http_status_clause(status); clause.has_value()) {
            plan.sql.append(*clause);
        }
        if (const auto before = before_arg(request); before.has_value()) {
            plan.arg(json::Value(*before));
            plan.sql.append(" AND timestamp <= ?");
        }
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        plan.sql.append(" ORDER BY timestamp DESC, id DESC LIMIT " +
                        std::to_string(limit_of(request, 200)));
        return std::move(plan).answer();
    }
    if (query == "dns.query.export" || query == "http.query.export") {
        const bool is_http = query == "http.query.export";
        const char* table = is_http ? "http_request_log" : "dns_log";
        Plan plan(std::string("SELECT * FROM ") + table + " WHERE 1=1");
        append_package_filter(plan, packages_of(request));
        const std::string status = payload::text_or_empty(request, "status");
        const auto clause = is_http ? http_status_clause(status) : dns_status_clause(status);
        if (clause.has_value()) {
            plan.sql.append(*clause);
        }
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        if (const auto until = until_arg(request); until.has_value()) {
            plan.arg(json::Value(*until));
            plan.sql.append(" AND timestamp <= ?");
        }
        plan.sql.append(" ORDER BY timestamp DESC, id DESC LIMIT " +
                        std::to_string(limit_of(request, 1000)));
        return std::move(plan).answer();
    }
    if (query == "requests.export") {
        const bool include_dns = payload::flag_or(request, "includeDns", true);
        const bool include_https = payload::flag_or(request, "includeHttps", true);
        std::vector<Plan> branches;
        if (include_dns) {
            branches.push_back(request_export_branch(false, request));
        }
        if (include_https) {
            branches.push_back(request_export_branch(true, request));
        }
        if (branches.empty()) {
            json::Value answer = json::Value::object();
            answer["sql"] = "SELECT NULL WHERE 0";
            answer["args"] = json::Value::array();
            return answer;
        }
        Plan combined("SELECT * FROM (");
        for (size_t index = 0; index < branches.size(); ++index) {
            if (index > 0) {
                combined.sql.append(" UNION ALL ");
            }
            combined.sql.append(branches[index].sql);
            for (auto& value : branches[index].args) {
                combined.arg(std::move(value));
            }
        }
        combined.sql.append(") ORDER BY timestamp DESC, sortKey DESC LIMIT ?");
        combined.arg(json::Value(limit_of(request, 1000)));
        return std::move(combined).answer();
    }
    if (query == "http.daily") {
        return Plan("SELECT outcome, COUNT(*) AS count FROM http_request_log "
                    "WHERE timestamp >= ? GROUP BY outcome")
            .arg(json::Value(since_arg(request).value_or(0)))
            .answer();
    }
    if (query == "race.recent") {
        return Plan("SELECT * FROM dns_race_log ORDER BY timestamp DESC, id DESC LIMIT " +
                    std::to_string(limit_of(request, 100)))
            .answer();
    }
    if (query == "race.ranking") {
        Plan plan("SELECT winnerProviderId AS providerId, "
                  "COUNT(*) AS wins, "
                  "AVG(CASE WHEN winnerElapsedMs IS NOT NULL THEN winnerElapsedMs END) "
                  "AS avgElapsed FROM dns_race_log "
                  "WHERE success = 1 AND winnerProviderId IS NOT NULL");
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        plan.sql.append(" GROUP BY winnerProviderId ORDER BY wins DESC, avgElapsed ASC LIMIT ?");
        plan.arg(json::Value(limit_of(request, 20)));
        return std::move(plan).answer();
    }
    if (query == "race.summary") {
        Plan plan("SELECT COUNT(*) AS requests, "
                  "SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) AS successes, "
                  "SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END) AS failures, "
                  "AVG(elapsedMs) AS avgElapsed FROM dns_race_log");
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" WHERE timestamp >= ?");
        }
        return std::move(plan).answer();
    }
    if (query == "race.strategy") {
        Plan plan("SELECT strategy, COUNT(*) AS requests, "
                  "SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END) AS successes, "
                  "SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END) AS failures, "
                  "AVG(elapsedMs) AS avgElapsedMs, "
                  "SUM(CASE WHEN fallbackUsed = 1 THEN 1 ELSE 0 END) AS fallbackUses, "
                  "SUM(CASE WHEN fallbackSuccess = 1 THEN 1 ELSE 0 END) AS fallbackSuccesses, "
                  "SUM(CASE WHEN selectedProviderId IS NOT NULL "
                  "AND winnerProviderId = selectedProviderId AND success = 1 "
                  "THEN 1 ELSE 0 END) AS primaryWins FROM dns_race_log");
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" WHERE timestamp >= ?");
        }
        plan.sql.append(" GROUP BY strategy ORDER BY strategy");
        return std::move(plan).answer();
    }
    if (query == "race.smart") {
        std::string strategy = payload::text_or_empty(request, "strategy");
        if (strategy.empty()) {
            strategy = "smart_prediction";
        }
        Plan plan("SELECT selectedProviderId AS providerId, "
                  "COUNT(*) AS selectedCount, "
                  "SUM(CASE WHEN fallbackUsed = 0 AND winnerProviderId = selectedProviderId "
                  "AND success = 1 THEN 1 ELSE 0 END) AS selectedSuccesses, "
                  "AVG(selectedElapsedMs) AS avgSelectedElapsedMs FROM dns_race_log "
                  "WHERE selectedProviderId IS NOT NULL AND strategy = ?");
        plan.arg(json::Value(strategy));
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        plan.sql.append(" GROUP BY selectedProviderId ORDER BY selectedCount DESC");
        return std::move(plan).answer();
    }
    if (query == "bootstrap.recent") {
        return Plan("SELECT ipId, MAX(ipName) AS ipName, MAX(ip) AS ip, COUNT(*) AS attempts, "
                    "COALESCE(SUM(CASE WHEN success = 1 THEN 1 ELSE 0 END), 0) AS successes, "
                    "COALESCE(SUM(CASE WHEN success = 0 THEN 1 ELSE 0 END), 0) AS failures, "
                    "AVG(elapsedMs) AS avgElapsedMs FROM bootstrap_log WHERE timestamp >= ? "
                    "GROUP BY ipId ORDER BY attempts DESC")
            .arg(json::Value(since_arg(request).value_or(0)))
            .answer();
    }
    if (query == "cache.entries") {
        return Plan("SELECT queryName, queryType, expiresAt, hitCount, originalTtlSeconds, "
                    "responseSize FROM dns_cache WHERE expiresAt > ? "
                    "ORDER BY hitCount DESC, expiresAt DESC LIMIT ?")
            .arg(json::Value(payload::integer_or(request, "now", 0)))
            .arg(json::Value(limit_of(request, 200)))
            .answer();
    }
    if (query == "cache.count") {
        return Plan("SELECT COUNT(*) AS n FROM dns_cache WHERE expiresAt > ?")
            .arg(json::Value(payload::integer_or(request, "now", 0)))
            .answer();
    }
    if (query == "cache.hits") {
        return Plan("SELECT COALESCE(SUM(hitCount), 0) AS n FROM dns_cache").answer();
    }
    if (query == "cache.lastHit") {
        return Plan("SELECT queryName, queryType, lastHitAt FROM dns_cache WHERE expiresAt > ? "
                    "ORDER BY hitCount DESC, expiresAt DESC LIMIT ?")
            .arg(json::Value(payload::integer_or(request, "now", 0)))
            .arg(json::Value(limit_of(request, 200)))
            .answer();
    }
    if (query == "cache.avgSize") {
        return Plan("SELECT AVG(responseSize) AS n FROM dns_cache").answer();
    }
    if (query == "traffic.byDate") {
        return Plan("SELECT * FROM app_traffic_daily WHERE date = ? "
                    "ORDER BY (tx_bytes + rx_bytes) DESC")
            .arg(json::Value(payload::text_or_empty(request, "date")))
            .answer();
    }
    if (query == "traffic.hours") {
        return Plan("SELECT hour, sum(tx_bytes) AS tx_bytes, sum(rx_bytes) AS rx_bytes "
                    "FROM app_traffic_hourly WHERE date = ? GROUP BY hour ORDER BY hour")
            .arg(json::Value(payload::text_or_empty(request, "date")))
            .answer();
    }
    if (query == "traffic.days") {
        return Plan("SELECT date, sum(tx_bytes) AS tx_bytes, sum(rx_bytes) AS rx_bytes "
                    "FROM app_traffic_daily WHERE date >= ? AND date <= ? "
                    "GROUP BY date ORDER BY date")
            .arg(json::Value(payload::text_or_empty(request, "startDate")))
            .arg(json::Value(payload::text_or_empty(request, "endDate")))
            .answer();
    }
    if (query == "traffic.dateRange") {
        return Plan("SELECT min(date) as date, package_name, max(app_name) as app_name, "
                    "sum(tx_bytes) as tx_bytes, sum(rx_bytes) as rx_bytes, "
                    "max(updated_at) as updated_at FROM app_traffic_daily "
                    "WHERE date >= ? AND date <= ? GROUP BY package_name "
                    "ORDER BY (sum(tx_bytes) + sum(rx_bytes)) DESC")
            .arg(json::Value(payload::text_or_empty(request, "startDate")))
            .arg(json::Value(payload::text_or_empty(request, "endDate")))
            .answer();
    }
    if (query == "traffic.all") {
        return Plan("SELECT min(date) as date, package_name, max(app_name) as app_name, "
                    "sum(tx_bytes) as tx_bytes, sum(rx_bytes) as rx_bytes, "
                    "max(updated_at) as updated_at FROM app_traffic_daily "
                    "GROUP BY package_name ORDER BY (sum(tx_bytes) + sum(rx_bytes)) DESC")
            .answer();
    }
    if (query == "subscription.total") {
        const std::string_view table = table_of(request);
        Plan plan("SELECT COUNT(*) AS n FROM " + std::string(table));
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" WHERE timestamp >= ?");
        }
        return std::move(plan).answer();
    }
    if (query == "subscription.hits") {
        const std::string_view table = table_of(request);
        Plan plan(table == "http_request_log"
                      ? "SELECT blockSubscriptionId AS id, COUNT(*) AS hits "
                        "FROM http_request_log WHERE outcome IN ('blocked', 'invalid') "
                        "AND blockSubscriptionId IS NOT NULL"
                      : "SELECT blockSubscriptionId AS id, COUNT(*) AS hits FROM dns_log "
                        "WHERE result = 'BLOCKED' AND blockSubscriptionId IS NOT NULL");
        if (const auto since = since_arg(request); since.has_value()) {
            plan.arg(json::Value(*since));
            plan.sql.append(" AND timestamp >= ?");
        }
        plan.sql.append(" GROUP BY blockSubscriptionId");
        return std::move(plan).answer();
    }
    if (query == "subscription.rows") {
        return Plan("SELECT id, name, enabled FROM subscription").answer();
    }
    return std::nullopt;
}

}  // namespace diting::log_query
