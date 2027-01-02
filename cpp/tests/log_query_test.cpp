#include <doctest/doctest.h>

#include <cstddef>
#include <cstdint>
#include <cstring>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/log_query/log_query.hpp"

using diting::json::Value;
using namespace diting::log_query;

extern "C" uint32_t diting_log_query_core_abi_version();
extern "C" uint8_t* diting_log_query_core_alloc(size_t);
extern "C" void diting_log_query_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_log_query_core_call(const uint8_t*, size_t, size_t*);

namespace {

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

Value answer_of(const char* request) {
    auto answer = handle_operation(parse_or_fail(request));
    REQUIRE(answer.has_value());
    return *answer;
}

Value rows_one(const char* kind, const Value& row) {
    Value request = Value::object();
    request["kind"] = kind;
    request["rows"] = Value::array({row});
    request["nowMs"] = 1000;
    auto answer = rows(request);
    REQUIRE(answer.has_value());
    return (*answer)["items"][0];
}

Value derive_of(const char* request) {
    auto answer = derive(parse_or_fail(request));
    REQUIRE(answer.has_value());
    return *answer;
}

struct PlanResult {
    std::string sql;
    Value args;
};

PlanResult plan_of(const char* request) {
    auto answer = plan(parse_or_fail(request));
    REQUIRE(answer.has_value());
    return PlanResult{(*answer)["sql"].get<std::string>(), (*answer)["args"]};
}

std::optional<std::vector<uint8_t>> call_core(const std::vector<uint8_t>& payload) {
    size_t out_len = 0;
    uint8_t* input = nullptr;
    if (!payload.empty()) {
        input = diting_log_query_core_alloc(payload.size());
        REQUIRE(input != nullptr);
        std::memcpy(input, payload.data(), payload.size());
    }
    uint8_t* out = diting_log_query_core_call(input, payload.size(), &out_len);
    if (input != nullptr) {
        diting_log_query_core_free(input, payload.size());
    }
    if (out == nullptr || out_len == 0) {
        return std::nullopt;
    }
    std::vector<uint8_t> bytes(out, out + out_len);
    diting_log_query_core_free(out, out_len);
    return bytes;
}

std::optional<std::vector<uint8_t>> call_text(std::string_view text) {
    return call_core(std::vector<uint8_t>(text.begin(), text.end()));
}

}  // namespace

TEST_CASE("log query connection markers") {
    CHECK(dns_is_connection(0, "x", std::nullopt));
    CHECK(dns_is_connection(1, "TCP 1.1.1.1:443", std::nullopt));
    CHECK(dns_is_connection(1, "UDP 1.1.1.1:53", std::nullopt));
    CHECK(dns_is_connection(1, "x", std::optional<std::string>("blocked_by=connection")));
    CHECK(!dns_is_connection(1, "x", std::nullopt));
}

TEST_CASE("log query rewrite and block markers") {
    CHECK(dns_is_rewritten("REWRITTEN", std::nullopt));
    CHECK(dns_is_rewritten("PASSED", std::optional<std::string>("blocked_by=rewrite=a")));
    CHECK(dns_is_rewritten("PASSED", std::optional<std::string>("复写")));
    CHECK(dns_is_rewritten("PASSED", std::optional<std::string>("覆写")));
    CHECK(!dns_is_rewritten("PASSED", std::optional<std::string>("blocked_by=firewall:x")));
    CHECK(dns_is_blocked("PASSED", std::optional<std::string>("blocked_by=firewall:x")));
}

TEST_CASE("log query status buckets") {
    CHECK(dns_log_status("BLOCKED", false, false) == "filtered");
    CHECK(dns_log_status("ERROR", false, false) == "failed");
    CHECK(dns_log_status("PASSED", true, false) == "bypassed");
    CHECK(dns_log_status("PASSED", false, true) == "cached");
    CHECK(dns_request_status("PASSED", false, false, false) == "passed");
    CHECK(dns_request_status("PASSED", false, false, true) == "rewritten");
    CHECK(dns_request_status("PASSED", true, false, false) == "bypassed");
    CHECK(dns_request_status("PASSED", true, true, false) == "blocked");
    CHECK(http_request_status("rewritten") == "rewritten");
    CHECK(http_log_status("rewritten") == "passed");
    CHECK(http_request_status("invalid") == "blocked");
    CHECK(http_log_status("resource_bypass") == "bypassed");
    CHECK(http_request_status("whatever") == "error");
    CHECK(http_log_status("whatever") == "failed");
}

TEST_CASE("log query message tokens") {
    const Value message = dns_message(std::optional<std::string>(
        " app = com.x , resolved=1.2.3.4, blocked_by=rule, elapsed=28ms, elapsed=-3ms, unknown=x, empty="));
    CHECK(message["app"] == Value("com.x"));
    CHECK(message["resolved"] == Value("1.2.3.4"));
    CHECK(message["blockedBy"] == Value("rule"));
    CHECK(message["elapsedMs"] == Value(-3));
    CHECK(dns_message(std::nullopt)["app"] == Value(nullptr));
}

TEST_CASE("log query elapsed pattern") {
    CHECK(elapsed_ms(std::optional<std::string>("elapsed=123ms")) == std::optional<int64_t>(123));
    CHECK(elapsed_ms(std::optional<std::string>("a elapsed=0ms b elapsed=9ms")) ==
          std::optional<int64_t>(0));
    CHECK(!elapsed_ms(std::optional<std::string>("elapsed=ms")).has_value());
    CHECK(!elapsed_ms(std::optional<std::string>("elapsed=12")).has_value());
    CHECK(!elapsed_ms(std::optional<std::string>("elapsed=-3ms")).has_value());
    CHECK(!elapsed_ms(std::nullopt).has_value());
}

TEST_CASE("log query dns defaults and buckets") {
    const Value row = rows_one("dns.record", Value::object());
    CHECK(row["domain"] == Value(""));
    CHECK(row["queryType"] == Value(1));
    CHECK(row["result"] == Value("PASSED"));
    CHECK(row["cached"] == Value(false));
    CHECK(row["isConnection"] == Value(false));
    CHECK(row["logStatus"] == Value("passed"));

    const Value connection = rows_one(
        "dns.row",
        parse_or_fail(R"({"queryName":"TCP 1.1.1.1:443","queryType":1,"result":"PASSED"})"));
    CHECK(connection["isConnection"] == Value(true));
    CHECK(connection["status"] == Value("bypassed"));

    const Value rewritten = rows_one(
        "dns.row",
        parse_or_fail(
            R"({"queryName":"x","queryType":1,"result":"PASSED","message":"matched rewrite rule"})"));
    CHECK(rewritten["isRewritten"] == Value(true));
    CHECK(rewritten["status"] == Value("rewritten"));
    CHECK(rewritten["messageFields"]["elapsedMs"] == Value(nullptr));
}

TEST_CASE("log query dns daily separates bypassed connections from passed") {
    const Value daily = rows_one(
        "dns.daily",
        parse_or_fail(
            R"({"total":10,"blocked":2,"error":1,"bypassed":3,"cached":2,"samples":4,"elapsedTotal":40})"));
    CHECK(daily["passed"] == Value(4));
    CHECK(daily["bypassed"] == Value(3));
    CHECK(daily["cached"] == Value(2));
}

TEST_CASE("log query http and race rows") {
    const Value row = rows_one("http.row", parse_or_fail(R"({"outcome":"rewritten"})"));
    CHECK(row["status"] == Value("rewritten"));
    CHECK(row["logStatus"] == Value("passed"));
    const Value race = rows_one(
        "race.row",
        parse_or_fail(R"({"success":1,"winnerElapsedMs":5,"winnerProviderId":"a"})"));
    CHECK(race["success"] == Value(true));
    CHECK(race["winnerElapsedMs"] == Value(5));
}

TEST_CASE("log query export rows flatten dns and https requests") {
    const Value dns = rows_one(
        "export.row",
        parse_or_fail(
            R"({"origin":"dns","id":7,"timestamp":500,"queryName":"ads.example","queryType":1,"result":"BLOCKED","cached":1,"message":"blocked_by=adblock, elapsed=12ms","packageName":"com.a","blockSubscriptionId":3})"));
    CHECK(dns["key"] == Value("dns-7"));
    CHECK(dns["source"] == Value("dns"));
    CHECK(dns["status"] == Value("blocked"));
    CHECK(dns["title"] == Value("ads.example"));
    CHECK(dns["matchedRule"] == Value("adblock"));
    CHECK(dns["elapsedMs"] == Value(12));
    CHECK(dns["cached"] == Value(true));
    CHECK(dns["blockSubscriptionId"] == Value(3));

    const Value https = rows_one(
        "export.row",
        parse_or_fail(
            R"({"origin":"https","id":9,"timestamp":600,"packageName":"com.b","authority":"api.example","protocol":"h2","outcome":"allowed"})"));
    CHECK(https["key"] == Value("https-9"));
    CHECK(https["source"] == Value("https"));
    CHECK(https["status"] == Value("passed"));
    CHECK(https["title"] == Value("api.example"));
    CHECK(https["protocol"] == Value("h2"));
    CHECK(https["matchedRule"] == Value(nullptr));
}

TEST_CASE("log query cache ttl uses the injected clock") {
    const Value row =
        rows_one("cache.entry", parse_or_fail(R"({"expiresAt":5500,"queryType":null})"));
    CHECK(row["remainingTtlSeconds"] == Value(4));
    CHECK(row["queryType"] == Value(1));
    const Value expired = rows_one("cache.entry", parse_or_fail(R"({"expiresAt":500})"));
    CHECK(expired["remainingTtlSeconds"] == Value(0));
}

TEST_CASE("log query traffic and subscription rows") {
    const Value row = rows_one(
        "traffic.row", parse_or_fail(R"({"package_name":"p","tx_bytes":2,"rx_bytes":3})"));
    CHECK(row["packageName"] == Value("p"));
    CHECK(row["txBytes"] == Value(2));
    const Value hourly = rows_one(
        "traffic.series",
        parse_or_fail(R"({"date":"2026-12-13","hour":9,"tx_bytes":2,"rx_bytes":3})"));
    CHECK(hourly["hour"] == Value(9));
    CHECK(hourly["rxBytes"] == Value(3));
    const Value daily = rows_one(
        "traffic.series", parse_or_fail(R"({"date":"2026-12-13","tx_bytes":2,"rx_bytes":3})"));
    CHECK(daily["hour"] == Value(nullptr));
    const Value sub = rows_one("subscription.row", parse_or_fail(R"({"id":3,"enabled":1})"));
    CHECK(sub["enabled"] == Value(true));
}

TEST_CASE("log query cache hotspots keep row order and entry point defaults") {
    const char* rows = R"([null,{"domain":"second","hitCount":7},{"domain":"third"}])";
    const Value standalone = derive_of(
        R"({"name":"cache.hotspots","rows":[null,{"domain":"second","hitCount":7},{"domain":"third"}]})");
    CHECK(standalone["items"] == Value::array());
    const Value overview_answer = derive_of(
        R"({"name":"overview","cacheRows":[null,{"domain":"second","hitCount":7},{"domain":"third"}]})");
    CHECK(overview_answer["cacheHotspots"].size() == 3);
    const Value limited = derive_of(
        R"({"name":"cache.hotspots","rows":[null,{"domain":"second","hitCount":7},{"domain":"third"}],"limit":2})");
    CHECK(limited["items"][0]["queryName"] == Value(""));
    CHECK(limited["items"][1]["hitCount"] == Value(7));
    const Value overview_limited = derive_of(
        R"({"name":"overview","cacheRows":[null,{"domain":"second","hitCount":7},{"domain":"third"}],"recentCacheLimit":2})");
    CHECK(overview_limited["cacheHotspots"] == limited["items"]);
    (void)rows;
}

TEST_CASE("log query feed merges and takes") {
    const Value answer = derive_of(
        R"({"name":"feed","limit":2,"dns":[{"id":1,"timestamp":10,"queryType":1,"queryName":"a","result":"PASSED"},{"id":2,"timestamp":30,"queryType":1,"queryName":"b","result":"BLOCKED","message":"elapsed=7ms"}],"http":[{"id":3,"timestamp":20,"authority":"h","outcome":"rewritten"}]})");
    CHECK(answer["hasMore"] == Value(true));
    CHECK(answer["items"].size() == 2);
    CHECK(answer["items"][0]["key"] == Value("dns-2"));
    CHECK(answer["items"][1]["key"] == Value("https-3"));
}

TEST_CASE("log query feed retains source order on a tied page boundary") {
    const Value answer = derive_of(
        R"({"name":"feed","limit":3,"dns":[{"id":1,"timestamp":1},{"id":3,"timestamp":2},{"id":2,"timestamp":2}],"http":[{"id":4,"timestamp":2},{"id":5,"timestamp":3}]})");
    std::vector<std::string> keys;
    for (const auto& row : answer["items"]) {
        keys.push_back(row["key"].get<std::string>());
    }
    CHECK(keys == std::vector<std::string>({"https-5", "dns-3", "dns-2"}));
    CHECK(answer["hasMore"] == Value(true));
}

TEST_CASE("log query app counts merge and sort") {
    const Value answer = derive_of(
        R"({"name":"appCounts","dns":[{"packageName":"b","count":2},{"packageName":"a","count":2}],"http":[{"packageName":"b","count":1},{"packageName":"","count":9}]})");
    CHECK(answer["items"] ==
          parse_or_fail(R"([{"packageName":"b","count":3},{"packageName":"a","count":2}])"));
}

TEST_CASE("log query race board resolves names") {
    const Value answer = derive_of(
        R"({"name":"race.board","summary":{"requests":3,"failures":1,"averageLatencyMs":5},"ranking":[{"providerId":"a","wins":2,"averageLatencyMs":4},{"providerId":"","wins":9,"averageLatencyMs":1}],"names":{"a":"Alpha"}})");
    CHECK(answer["summary"]["requests"] == Value(3));
    CHECK(answer["entries"][0]["provider"] == Value("Alpha"));
    CHECK(answer["entries"].size() == 1);
}

TEST_CASE("log query bootstrap weighting") {
    const Value answer = derive_of(
        R"({"name":"bootstrap.stats","rows":[{"name":"a","ip":"1","attempts":1,"successes":1,"failures":0,"averageElapsedMs":10},{"name":"b","ip":"2","attempts":3,"successes":2,"failures":1,"averageElapsedMs":20}]})");
    CHECK(answer["attempts"] == Value(4));
    CHECK(answer["averageElapsedMs"] == Value(17.5));
    CHECK(answer["ips"][1]["attempts"] == Value(3));
}

TEST_CASE("log query subscription rates") {
    const Value answer = derive_of(
        R"({"name":"subscription.stats","total":10,"hits":[{"id":1,"hits":4},{"id":2,"hits":6}],"subscriptions":[{"id":1,"name":"A","enabled":true}],"sortByName":true})");
    CHECK(answer["items"][0]["id"] == Value(2));
    CHECK(answer["items"][0]["deleted"] == Value(true));
    CHECK(answer["items"][1]["rate"] == Value(0.4));
    CHECK(answer["items"][1]["enabled"] == Value(true));
}

TEST_CASE("log query stats requests adds blocked outcomes") {
    const Value answer = derive_of(
        R"({"name":"stats.requests","dns":{"total":5,"blocked":2,"cached":1},"http":{"total":3,"byOutcome":{"blocked":1,"invalid":1,"allowed":1}}})");
    CHECK(answer == parse_or_fail(R"({"total":8,"blocked":4,"cached":1})"));
}

TEST_CASE("log query stats data rounds saved bytes") {
    const Value answer = derive_of(
        R"({"name":"stats.data","cached":3,"avgResponseSize":2.5,"txBytes":4,"rxBytes":5})");
    CHECK(answer["saved"] == Value(8));
}

TEST_CASE("log query hit ranking plans group blocked rows") {
    const PlanResult domains =
        plan_of(R"({"name":"dns.topDomains","since":5,"limit":10})");
    CHECK(domains.sql.find("result = 'BLOCKED'") != std::string::npos);
    CHECK(domains.sql.find("GROUP BY queryName") != std::string::npos);
    CHECK(domains.sql.ends_with("LIMIT ?"));
    CHECK(domains.args == parse_or_fail("[5,10]"));

    const PlanResult reasons = plan_of(R"({"name":"dns.topReasons","limit":20})");
    CHECK(reasons.sql.find("instr(message, 'blocked_by=')") != std::string::npos);
    CHECK(reasons.sql.find("GROUP BY reason") != std::string::npos);
    CHECK(reasons.args[0] == Value(0));

    const PlanResult total = plan_of(R"({"name":"dns.blockedCount","since":7})");
    CHECK(total.sql.find("COUNT(*) AS n") != std::string::npos);
    CHECK(total.args == parse_or_fail("[7]"));
}

TEST_CASE("log query dns filters keep their order") {
    const PlanResult plan = plan_of(
        R"({"name":"dns.query.recent","limit":50,"status":"blocked","query":" Ads ","packageName":"com.x"})");
    CHECK(plan.sql.starts_with(
        "SELECT * FROM dns_log WHERE 1=1 AND packageName = ? AND (queryName LIKE ?"));
    CHECK(plan.sql.find(" AND (result = 'BLOCKED' OR message LIKE") != std::string::npos);
    CHECK(plan.sql.ends_with("ORDER BY timestamp DESC, id DESC LIMIT 50"));
    CHECK(plan.args[0] == Value("com.x"));
    CHECK(plan.args[1] == Value("%ads%"));
    CHECK(plan.args.size() == 4);
}

TEST_CASE("log query before cursor is the last bound argument") {
    const PlanResult plan = plan_of(
        R"({"name":"dns.query.recent","limit":50,"packageName":"com.x","before":1700000000000})");
    CHECK(plan.sql.ends_with("AND timestamp <= ? ORDER BY timestamp DESC, id DESC LIMIT 50"));
    CHECK(plan.args == parse_or_fail(R"(["com.x",1700000000000])"));
}

TEST_CASE("log query https cursor keeps the filter args in front") {
    const PlanResult plan = plan_of(
        R"({"name":"http.query.recent","limit":50,"query":"Example","status":"blocked","before":42})");
    CHECK(plan.sql.ends_with("AND timestamp <= ? ORDER BY timestamp DESC, id DESC LIMIT 50"));
    CHECK(plan.args.size() == 4);
    CHECK(plan.args[3] == Value(42));
}

TEST_CASE("log query recent plans accept a since window") {
    const PlanResult dns = plan_of(
        R"({"name":"dns.query.recent","limit":50,"query":"ads","before":200,"since":100})");
    CHECK(dns.sql.ends_with(
        "AND timestamp <= ? AND timestamp >= ? ORDER BY timestamp DESC, id DESC LIMIT 50"));
    CHECK(dns.args == parse_or_fail(R"(["%ads%","%ads%","%ads%",200,100])"));

    const PlanResult http = plan_of(
        R"({"name":"http.query.recent","limit":50,"status":"blocked","since":100})");
    CHECK(http.sql.ends_with("AND timestamp >= ? ORDER BY timestamp DESC, id DESC LIMIT 50"));
    CHECK(http.args == parse_or_fail("[100]"));
}

TEST_CASE("log query no cursor leaves the statement unchanged") {
    const PlanResult plan = plan_of(R"({"name":"dns.query.recent","limit":50})");
    CHECK(plan.sql.find("timestamp <=") == std::string::npos);
    CHECK(plan.args.empty());
    CHECK(plan.sql.ends_with("ORDER BY timestamp DESC, id DESC LIMIT 50"));
}

TEST_CASE("log query negative limits become zero") {
    const PlanResult plan = plan_of(R"({"name":"dns.recent","limit":-1})");
    CHECK(plan.sql.ends_with("LIMIT 0"));
}

TEST_CASE("log query optional since changes the args") {
    const PlanResult without = plan_of(R"({"name":"race.summary"})");
    CHECK(without.sql.find("timestamp") == std::string::npos);
    CHECK(without.args.empty());
    const PlanResult with = plan_of(R"({"name":"race.summary","since":7})");
    CHECK(with.sql.ends_with("WHERE timestamp >= ?"));
    CHECK(with.args == parse_or_fail("[7]"));
}

TEST_CASE("log query traffic series plans aggregate by bucket") {
    const PlanResult hours = plan_of(R"({"name":"traffic.hours","date":"2026-12-13"})");
    CHECK(hours.sql.find("FROM app_traffic_hourly") != std::string::npos);
    CHECK(hours.sql.find("GROUP BY hour ORDER BY hour") != std::string::npos);
    CHECK(hours.args == parse_or_fail(R"(["2026-12-13"])"));

    const PlanResult days = plan_of(
        R"({"name":"traffic.days","startDate":"2026-12-07","endDate":"2026-12-13"})");
    CHECK(days.sql.find("FROM app_traffic_daily") != std::string::npos);
    CHECK(days.sql.find("GROUP BY date ORDER BY date") != std::string::npos);
    CHECK(days.args == parse_or_fail(R"(["2026-12-07","2026-12-13"])"));
}

TEST_CASE("log query http tables are chosen by a whitelist") {
    const PlanResult dns = plan_of(R"({"name":"subscription.hits","table":"http"})");
    CHECK(dns.sql.find("http_request_log") != std::string::npos);
    CHECK(dns.sql.find("outcome IN ('blocked', 'invalid')") != std::string::npos);
    const PlanResult fallback = plan_of(R"({"name":"subscription.hits"})");
    CHECK(fallback.sql.find("FROM dns_log") != std::string::npos);
}

TEST_CASE("log query export plans carry every filter in order") {
    const PlanResult plan = plan_of(
        R"({"name":"dns.query.export","limit":500,"status":"blocked","packages":["com.a","com.b"],"since":100,"until":200})");
    CHECK(plan.sql.starts_with("SELECT * FROM dns_log WHERE 1=1 AND packageName IN (?, ?)"));
    CHECK(plan.sql.find("result = 'BLOCKED'") != std::string::npos);
    CHECK(plan.sql.ends_with(
        "AND timestamp >= ? AND timestamp <= ? ORDER BY timestamp DESC, id DESC LIMIT 500"));
    CHECK(plan.args == parse_or_fail(R"(["com.a","com.b",100,200])"));
}

TEST_CASE("log query export plan without packages or status only bounds time") {
    const PlanResult plan =
        plan_of(R"({"name":"http.query.export","limit":10,"since":5})");
    CHECK(plan.sql.starts_with(
        "SELECT * FROM http_request_log WHERE 1=1 AND timestamp >= ?"));
    CHECK(plan.sql.find("packageName IN") == std::string::npos);
    CHECK(plan.args == parse_or_fail("[5]"));
}

TEST_CASE("log query requests export merges both tables with filters and tail limit") {
    const PlanResult plan = plan_of(
        R"({"name":"requests.export","limit":500,"status":"blocked","packages":["com.a","com.b"],"since":100,"until":200})");
    CHECK(plan.sql.starts_with("SELECT * FROM (SELECT 'dns' AS origin, "));
    CHECK(plan.sql.find(" UNION ALL SELECT 'https' AS origin, ") != std::string::npos);
    CHECK(plan.sql.find("'dns-' || id AS sortKey") != std::string::npos);
    CHECK(plan.sql.find("'https-' || id AS sortKey") != std::string::npos);
    CHECK(plan.sql.ends_with(") ORDER BY timestamp DESC, sortKey DESC LIMIT ?"));
    CHECK(plan.args == parse_or_fail(
                           R"(["com.a","com.b",100,200,"com.a","com.b",100,200,500])"));
}

TEST_CASE("log query requests export honours source flags") {
    const PlanResult dns_only = plan_of(
        R"({"name":"requests.export","includeHttps":false,"limit":10})");
    CHECK(dns_only.sql.find("FROM dns_log") != std::string::npos);
    CHECK(dns_only.sql.find("http_request_log") == std::string::npos);
    CHECK(dns_only.sql.find("UNION ALL") == std::string::npos);
    CHECK(dns_only.args == parse_or_fail("[10]"));

    const PlanResult https_only = plan_of(
        R"({"name":"requests.export","includeDns":false,"limit":10})");
    CHECK(https_only.sql.find("FROM http_request_log") != std::string::npos);
    CHECK(https_only.sql.find("dns_log") == std::string::npos);
    CHECK(https_only.args == parse_or_fail("[10]"));

    const PlanResult none = plan_of(
        R"({"name":"requests.export","includeDns":false,"includeHttps":false})");
    CHECK(none.sql == "SELECT NULL WHERE 0");
    CHECK(none.args.empty());
}

TEST_CASE("log query unknown queries are rejected") {
    CHECK(!plan(parse_or_fail(R"({"name":"nope"})")).has_value());
    CHECK(!plan(parse_or_fail("{}")).has_value());
}

TEST_CASE("log query unknown ops are rejected") {
    CHECK(!handle_operation(parse_or_fail(R"({"op":"nope"})")).has_value());
    CHECK(!handle_operation(parse_or_fail(R"({"op":"plan","name":"nope"})")).has_value());
}

TEST_CASE("log query classify ops") {
    const Value answer = answer_of(
        R"({"op":"classify.dnsRow","queryType":1,"queryName":"x","result":"PASSED","message":"elapsed=5ms"})");
    CHECK(answer["status"] == Value("passed"));
    CHECK(answer["messageFields"]["elapsedMs"] == Value(5));
}

TEST_CASE("log query overview merges daily, race and recent data") {
    const Value answer = derive_of(
        R"({"name":"overview","filteredMode":false,"off":false,"dnsDaily":{"passed":4,"blocked":2,"error":1,"bypassed":3,"cached":2,"latencySamples":4,"averageLatencyMs":12.5,"cacheHitRate":0.4},"httpDaily":{"byOutcome":{"allowed":5,"blocked":1,"passthrough":3}},"bootstrapRows":[{"name":"a","ip":"1","attempts":1,"averageElapsedMs":10},{"name":"b","ip":"2","attempts":3,"averageElapsedMs":20}],"race":{"requests":3,"successes":2,"averageElapsed":9.5},"dnsTotal":10,"httpTotal":5,"subscriptions":[{"id":1,"name":"A","enabled":1}],"dnsHits":[{"id":1,"hits":4}],"httpHits":[{"id":2,"hits":1}],"recentDns":[{"timestamp":10,"domain":"a"}],"recentHttp":[{"timestamp":20,"outcome":"allowed"}],"cacheRows":[{"domain":"x","hitCount":2}],"raceRanking":[{"providerId":"a","wins":2,"averageElapsed":4.5}],"names":{"a":"Alpha"}})");
    CHECK(answer["breakdown"]["total"] == Value(19));
    CHECK(answer["breakdown"]["passed"] == Value(9));
    CHECK(answer["quality"]["averageLatencyMs"] == Value(12.5));
    CHECK(answer["race"]["averageElapsedMs"] == Value(9.5));
    CHECK(answer["bootstrap"]["attempts"] == Value(4));
    CHECK(answer["bootstrap"]["averageElapsedMs"] == Value(17.5));
    CHECK(answer["offMode"]["bootstrapAttempts"] == Value(4));
    CHECK(answer["recent"].size() == 2);
    CHECK(answer["recent"][0]["source"] == Value("https"));
    CHECK(answer["cacheHotspots"][0]["queryName"] == Value("x"));
    CHECK(answer["raceWinners"][0]["name"] == Value("Alpha"));
    CHECK(answer["bootstrapIps"].size() == 2);
    CHECK(answer["subscriptionBlocks"].size() == 2);
}

TEST_CASE("log query overview filtered and off modes") {
    const Value answer = derive_of(
        R"({"name":"overview","filteredMode":true,"off":true,"dnsDaily":{"passed":4,"blocked":2,"cached":2,"latencySamples":0,"cacheHitRate":0.4},"httpDaily":{"byOutcome":{"allowed":5,"blocked":1}},"recentDns":[{"timestamp":10}],"recentHttp":[{"timestamp":20,"outcome":"allowed"}]})");
    CHECK(answer["breakdown"]["passed"] == Value(0));
    CHECK(answer["breakdown"]["blocked"] == Value(3));
    CHECK(answer["breakdown"]["cached"] == Value(0));
    CHECK(answer["quality"]["averageLatencyMs"] == Value(nullptr));
    CHECK(answer["quality"]["cacheHitRate"] == Value(0.0));
    CHECK(answer["recent"].size() == 0);
}

TEST_CASE("log query ffi reports abi and handles alloc zero") {
    CHECK(diting_log_query_core_abi_version() == 1);
    CHECK(diting_log_query_core_alloc(0) == nullptr);
    diting_log_query_core_free(nullptr, 0);
}

TEST_CASE("log query ffi wraps answers with magic and abi") {
    const auto bytes = call_text(R"({"op":"classify.dnsElapsed","message":"elapsed=12ms"})");
    REQUIRE(bytes.has_value());
    REQUIRE(bytes->size() > 8);
    CHECK(std::string(bytes->begin(), bytes->begin() + 4) == "DLQ1");
    CHECK((*bytes)[4] == 1);
    CHECK((*bytes)[5] == 0);
    CHECK((*bytes)[6] == 0);
    CHECK((*bytes)[7] == 0);
    const std::string body(bytes->begin() + 8, bytes->end());
    CHECK(body == R"({"value":12})");

    const auto plan_bytes = call_text(R"({"op":"plan","name":"cache.hits"})");
    REQUIRE(plan_bytes.has_value());
    const std::string plan_body(plan_bytes->begin() + 8, plan_bytes->end());
    CHECK(plan_body ==
          R"({"args":[],"sql":"SELECT COALESCE(SUM(hitCount), 0) AS n FROM dns_cache"})");
}

TEST_CASE("log query ffi rejects malformed payloads") {
    CHECK(!call_text("").has_value());
    CHECK(!call_text("not json").has_value());
    CHECK(!call_text(R"({"op":"nope"})").has_value());
    CHECK(!call_text(R"({"op":"plan","name":"nope"})").has_value());
    CHECK(!call_text(R"({"op":"plan"})").has_value());
    size_t out_len = 123;
    CHECK(diting_log_query_core_call(nullptr, 0, &out_len) == nullptr);
    CHECK(out_len == 0);
    CHECK(diting_log_query_core_call(nullptr, 0, nullptr) == nullptr);
}
