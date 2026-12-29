use serde_json::{json, Map, Value};

use crate::classify;
use crate::payload;
use crate::util;

fn optional(map: &Map<String, Value>, key: &str) -> Value {
    payload::nullable_text(map.get(key))
}

fn is_one(map: &Map<String, Value>, key: &str) -> bool {
    payload::integer_in(map, key) == Some(1)
}

fn dns_record(map: &Map<String, Value>) -> Value {
    let query_name = util::s(map, "queryName");
    let result = payload::text_in(map, "result").unwrap_or_else(|| "PASSED".to_owned());
    let message = payload::text_in(map, "message");
    let cached = is_one(map, "cached");
    let query_type = payload::integer_in(map, "queryType").unwrap_or(1);
    let connection = classify::dns_is_connection(query_type, &query_name, message.as_deref());
    json!({
        "timestamp": util::i(map, "timestamp"),
        "domain": query_name,
        "queryType": query_type,
        "result": result,
        "cached": cached,
        "message": message,
        "packageName": optional(map, "packageName"),
        "isConnection": connection,
        "logStatus": classify::dns_log_status(&result, connection, cached),
    })
}

fn dns_row(map: &Map<String, Value>) -> Value {
    let query_name = util::s(map, "queryName");
    let result = util::s(map, "result");
    let message = payload::text_in(map, "message");
    let query_type = util::i(map, "queryType");
    let connection = classify::dns_is_connection(query_type, &query_name, message.as_deref());
    let blocked = classify::dns_is_blocked(&result, message.as_deref());
    let rewritten = classify::dns_is_rewritten(&result, message.as_deref());
    json!({
        "id": util::i(map, "id"),
        "timestamp": util::i(map, "timestamp"),
        "queryName": query_name,
        "queryType": query_type,
        "result": result,
        "cached": is_one(map, "cached"),
        "message": message,
        "packageName": optional(map, "packageName"),
        "blockSubscriptionId": payload::integer_in(map, "blockSubscriptionId"),
        "isConnection": connection,
        "isBlocked": blocked,
        "isRewritten": rewritten,
        "status": classify::dns_request_status(&result, connection, blocked, rewritten),
        "messageFields": classify::dns_message(message.as_deref()),
    })
}

fn http_row(map: &Map<String, Value>) -> Value {
    let outcome = util::s(map, "outcome");
    json!({
        "id": util::i(map, "id"),
        "timestamp": util::i(map, "timestamp"),
        "packageName": util::s(map, "packageName"),
        "protocol": util::s(map, "protocol"),
        "outcome": outcome,
        "authority": optional(map, "authority"),
        "matchedRule": optional(map, "matchedRule"),
        "blockSubscriptionId": payload::integer_in(map, "blockSubscriptionId"),
        "status": classify::http_request_status(&outcome),
        "logStatus": classify::http_log_status(&outcome),
    })
}

fn export_row(map: &Map<String, Value>) -> Value {
    if util::s(map, "origin") == "https" {
        let outcome = util::s(map, "outcome");
        return json!({
            "key": format!("https-{}", util::i(map, "id")),
            "timestamp": util::i(map, "timestamp"),
            "source": "https",
            "status": classify::http_request_status(&outcome),
            "title": util::s(map, "authority"),
            "protocol": util::s(map, "protocol"),
            "packageName": util::s(map, "packageName"),
            "matchedRule": payload::nullable_text(map.get("matchedRule")),
            "blockSubscriptionId": payload::integer_in(map, "blockSubscriptionId"),
        });
    }
    let query_name = util::s(map, "queryName");
    let result = util::s(map, "result");
    let message = payload::text_in(map, "message");
    let query_type = util::i(map, "queryType");
    let cached = is_one(map, "cached");
    let connection = classify::dns_is_connection(query_type, &query_name, message.as_deref());
    let blocked = classify::dns_is_blocked(&result, message.as_deref());
    let rewritten = classify::dns_is_rewritten(&result, message.as_deref());
    let fields = classify::dns_message_fields(message.as_deref());
    json!({
        "key": format!("dns-{}", util::i(map, "id")),
        "timestamp": util::i(map, "timestamp"),
        "source": "dns",
        "status": classify::dns_request_status(&result, connection, blocked, rewritten),
        "title": query_name,
        "packageName": payload::nullable_text(map.get("packageName")),
        "matchedRule": fields.blocked_by,
        "message": message,
        "cached": cached,
        "elapsedMs": fields.elapsed_ms,
        "blockSubscriptionId": payload::integer_in(map, "blockSubscriptionId"),
    })
}

fn race_row(map: &Map<String, Value>) -> Value {
    json!({
        "timestamp": util::i(map, "timestamp"),
        "queryName": util::s(map, "queryName"),
        "strategy": util::s(map, "strategy"),
        "providerCount": util::i(map, "providerCount"),
        "success": is_one(map, "success"),
        "elapsedMs": util::i(map, "elapsedMs"),
        "winnerProviderId": optional(map, "winnerProviderId"),
        "winnerElapsedMs": payload::integer_in(map, "winnerElapsedMs"),
        "message": optional(map, "message"),
    })
}

fn race_ranking(map: &Map<String, Value>) -> Value {
    let average = util::n(map, "avgElapsed");
    json!({
        "providerId": util::s(map, "providerId"),
        "wins": util::i(map, "wins"),
        "averageLatencyMs": average.round() as i64,
        "averageElapsed": average,
    })
}

fn race_summary(map: &Map<String, Value>) -> Value {
    let average = util::n(map, "avgElapsed");
    json!({
        "requests": util::i(map, "requests"),
        "successes": util::i(map, "successes"),
        "failures": util::i(map, "failures"),
        "averageLatencyMs": average.round() as i64,
        "averageElapsed": average,
    })
}

fn race_strategy(map: &Map<String, Value>) -> Value {
    json!({
        "strategy": util::s(map, "strategy"),
        "requests": util::i(map, "requests"),
        "successes": util::i(map, "successes"),
        "failures": util::i(map, "failures"),
        "averageElapsedMs": util::n(map, "avgElapsedMs"),
        "fallbackUses": util::i(map, "fallbackUses"),
        "fallbackSuccesses": util::i(map, "fallbackSuccesses"),
        "primaryWins": util::i(map, "primaryWins"),
    })
}

fn race_smart(map: &Map<String, Value>) -> Value {
    json!({
        "providerId": util::s(map, "providerId"),
        "selectedCount": util::i(map, "selectedCount"),
        "selectedSuccesses": util::i(map, "selectedSuccesses"),
        "averageElapsedMs": util::n(map, "avgSelectedElapsedMs"),
    })
}

fn bootstrap_stat(map: &Map<String, Value>) -> Value {
    json!({
        "id": util::s(map, "ipId"),
        "name": util::s(map, "ipName"),
        "ip": util::s(map, "ip"),
        "attempts": util::i(map, "attempts"),
        "successes": util::i(map, "successes"),
        "failures": util::i(map, "failures"),
        "averageElapsedMs": payload::nullable_text(map.get("avgElapsedMs")),
    })
}

fn cache_entry(map: &Map<String, Value>, now: i64) -> Value {
    let expires_at = util::i(map, "expiresAt");
    let remaining = expires_at - now;
    json!({
        "domain": util::s(map, "queryName"),
        "queryType": payload::integer_in(map, "queryType").unwrap_or(1),
        "expiresAt": expires_at,
        "hitCount": util::i(map, "hitCount"),
        "originalTtlSeconds": util::i(map, "originalTtlSeconds"),
        "responseSize": util::i(map, "responseSize"),
        "remainingTtlSeconds": if remaining <= 0 { 0 } else { remaining / 1000 },
    })
}

fn traffic_row(map: &Map<String, Value>) -> Value {
    json!({
        "date": util::s(map, "date"),
        "packageName": util::s(map, "package_name"),
        "appName": util::s(map, "app_name"),
        "txBytes": util::i(map, "tx_bytes"),
        "rxBytes": util::i(map, "rx_bytes"),
        "updatedAt": util::i(map, "updated_at"),
    })
}

fn traffic_series(map: &Map<String, Value>) -> Value {
    json!({
        "date": util::s(map, "date"),
        "hour": payload::integer_in(map, "hour"),
        "txBytes": util::i(map, "tx_bytes"),
        "rxBytes": util::i(map, "rx_bytes"),
    })
}

fn subscription_row(map: &Map<String, Value>) -> Value {
    json!({
        "id": util::i(map, "id"),
        "name": util::s(map, "name"),
        "enabled": is_one(map, "enabled"),
    })
}

fn dns_daily(row: Option<&Map<String, Value>>) -> Value {
    let total = row.map_or(0, |map| util::i(map, "total"));
    let blocked = row.map_or(0, |map| util::i(map, "blocked"));
    let error = row.map_or(0, |map| util::i(map, "error"));
    let bypassed = row.map_or(0, |map| util::i(map, "bypassed"));
    let cached = row.map_or(0, |map| util::i(map, "cached"));
    let samples = row.map_or(0, |map| util::i(map, "samples"));
    let elapsed_total = row.map_or(0, |map| util::i(map, "elapsedTotal"));
    let passed = (total - blocked - error - bypassed).max(0);
    let lookups = passed + error;
    json!({
        "total": total,
        "passed": passed,
        "blocked": blocked,
        "error": error,
        "bypassed": bypassed,
        "cached": cached,
        "averageLatencyMs": if samples == 0 { 0 } else { elapsed_total / samples },
        "latencySamples": samples,
        "cacheHitRate": if lookups == 0 { 0.0 } else { cached as f64 / lookups as f64 },
    })
}

fn http_daily(rows: &[Value]) -> Value {
    let mut by_outcome = serde_json::Map::new();
    let mut total = 0i64;
    for row in rows {
        let map = payload::object(row);
        let count = util::i(map, "count");
        by_outcome.insert(util::s(map, "outcome"), Value::from(count));
        total += count;
    }
    json!({ "total": total, "byOutcome": by_outcome })
}

pub fn rows(request: &Value) -> Option<Value> {
    let kind = request.get("kind")?.as_str()?;
    let now = payload::integer_or(request, "nowMs", 0);
    if kind == "dns.daily" {
        let first = payload::list(request, "rows").first().map(payload::object);
        return Some(json!({ "items": [dns_daily(first)] }));
    }
    if kind == "http.daily" {
        return Some(json!({ "items": [http_daily(payload::list(request, "rows"))] }));
    }
    let mut items = Vec::new();
    for row in payload::list(request, "rows") {
        let map = payload::object(row);
        let parsed = match kind {
            "dns.record" => dns_record(map),
            "dns.row" => dns_row(map),
            "http.row" => http_row(map),
            "export.row" => export_row(map),
            "race.row" => race_row(map),
            "race.ranking" => race_ranking(map),
            "race.summary" => race_summary(map),
            "race.strategy" => race_strategy(map),
            "race.smart" => race_smart(map),
            "bootstrap.stat" => bootstrap_stat(map),
            "cache.entry" => cache_entry(map, now),
            "traffic.row" => traffic_row(map),
            "traffic.series" => traffic_series(map),
            "subscription.row" => subscription_row(map),
            "subscriptionHit" => json!({
                "id": payload::integer_in(map, "id"),
                "hits": util::i(map, "hits"),
            }),
            "packageCount" => json!({
                "packageName": util::s(map, "packageName"),
                "count": util::i(map, "count"),
            }),
            "cacheLastHit" => json!({
                "queryName": util::s(map, "queryName"),
                "queryType": payload::integer_in(map, "queryType").unwrap_or(1),
                "lastHitAt": payload::integer_in(map, "lastHitAt"),
            }),
            "count" => json!({ "n": util::i(map, "n") }),
            _ => return None,
        };
        items.push(parsed);
    }
    Some(Value::from_iter([("items", Value::Array(items))]))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn parse_one(kind: &str, row: Value) -> Value {
        let request = json!({ "kind": kind, "rows": [row], "nowMs": 1_000 });
        let answer = rows(&request);
        assert!(answer.is_some(), "kind {kind} request {request}");
        answer.unwrap()["items"][0].clone()
    }

    #[test]
    fn dns_defaults_and_buckets() {
        let row = parse_one("dns.record", json!({}));
        assert_eq!(row["domain"], json!(""));
        assert_eq!(row["queryType"], json!(1));
        assert_eq!(row["result"], json!("PASSED"));
        assert_eq!(row["cached"], json!(false));
        assert_eq!(row["isConnection"], json!(false));
        assert_eq!(row["logStatus"], json!("passed"));

        let connection = parse_one(
            "dns.row",
            json!({ "queryName": "TCP 1.1.1.1:443", "queryType": 1, "result": "PASSED" }),
        );
        assert_eq!(connection["isConnection"], json!(true));
        assert_eq!(connection["status"], json!("bypassed"));

        let rewritten = parse_one(
            "dns.row",
            json!({ "queryName": "x", "queryType": 1, "result": "PASSED", "message": "matched rewrite rule" }),
        );
        assert_eq!(rewritten["isRewritten"], json!(true));
        assert_eq!(rewritten["status"], json!("rewritten"));
        assert_eq!(rewritten["messageFields"]["elapsedMs"], Value::Null);
    }

    #[test]
    fn dns_daily_separates_bypassed_connections_from_passed() {
        let daily = parse_one(
            "dns.daily",
            json!({
                "total": 10,
                "blocked": 2,
                "error": 1,
                "bypassed": 3,
                "cached": 2,
                "samples": 4,
                "elapsedTotal": 40,
            }),
        );
        assert_eq!(daily["passed"], json!(4));
        assert_eq!(daily["bypassed"], json!(3));
        assert_eq!(daily["cached"], json!(2));
    }

    #[test]
    fn http_and_race_flags() {
        let row = parse_one("http.row", json!({ "outcome": "rewritten" }));
        assert_eq!(row["status"], json!("rewritten"));
        assert_eq!(row["logStatus"], json!("passed"));
        let race = parse_one(
            "race.row",
            json!({ "success": 1, "winnerElapsedMs": 5, "winnerProviderId": "a" }),
        );
        assert_eq!(race["success"], json!(true));
        assert_eq!(race["winnerElapsedMs"], json!(5));
    }

    #[test]
    fn export_rows_flatten_dns_and_https_requests() {
        let dns = parse_one(
            "export.row",
            json!({
                "origin": "dns",
                "id": 7,
                "timestamp": 500,
                "queryName": "ads.example",
                "queryType": 1,
                "result": "BLOCKED",
                "cached": 1,
                "message": "blocked_by=adblock, elapsed=12ms",
                "packageName": "com.a",
                "blockSubscriptionId": 3,
            }),
        );
        assert_eq!(dns["key"], json!("dns-7"));
        assert_eq!(dns["source"], json!("dns"));
        assert_eq!(dns["status"], json!("blocked"));
        assert_eq!(dns["title"], json!("ads.example"));
        assert_eq!(dns["matchedRule"], json!("adblock"));
        assert_eq!(dns["elapsedMs"], json!(12));
        assert_eq!(dns["cached"], json!(true));
        assert_eq!(dns["blockSubscriptionId"], json!(3));

        let https = parse_one(
            "export.row",
            json!({
                "origin": "https",
                "id": 9,
                "timestamp": 600,
                "packageName": "com.b",
                "authority": "api.example",
                "protocol": "h2",
                "outcome": "allowed",
            }),
        );
        assert_eq!(https["key"], json!("https-9"));
        assert_eq!(https["source"], json!("https"));
        assert_eq!(https["status"], json!("passed"));
        assert_eq!(https["title"], json!("api.example"));
        assert_eq!(https["protocol"], json!("h2"));
        assert_eq!(https["matchedRule"], Value::Null);
    }

    #[test]
    fn cache_ttl_uses_the_injected_clock() {
        let row = parse_one(
            "cache.entry",
            json!({ "expiresAt": 5_500, "queryType": null }),
        );
        assert_eq!(row["remainingTtlSeconds"], json!(4));
        assert_eq!(row["queryType"], json!(1));
        let expired = parse_one("cache.entry", json!({ "expiresAt": 500 }));
        assert_eq!(expired["remainingTtlSeconds"], json!(0));
    }

    #[test]
    fn traffic_and_subscription_rows() {
        let row = parse_one(
            "traffic.row",
            json!({ "package_name": "p", "tx_bytes": 2, "rx_bytes": 3 }),
        );
        assert_eq!(row["packageName"], json!("p"));
        assert_eq!(row["txBytes"], json!(2));
        let hourly = parse_one(
            "traffic.series",
            json!({ "date": "2026-12-13", "hour": 9, "tx_bytes": 2, "rx_bytes": 3 }),
        );
        assert_eq!(hourly["hour"], json!(9));
        assert_eq!(hourly["rxBytes"], json!(3));
        let daily = parse_one(
            "traffic.series",
            json!({ "date": "2026-12-13", "tx_bytes": 2, "rx_bytes": 3 }),
        );
        assert_eq!(daily["hour"], Value::Null);
        let sub = parse_one("subscription.row", json!({ "id": 3, "enabled": 1 }));
        assert_eq!(sub["enabled"], json!(true));
    }
}
