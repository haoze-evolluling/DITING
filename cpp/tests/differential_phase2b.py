#!/usr/bin/env python3
"""Differential harness for diting-log-query-core and diting-agent-core (phase 2b).

The Rust reference cdylibs are built from the pre-migration workspace:

    cargo build -p diting-log-query-core -p diting-agent-core

The C++ host libraries are built with:

    cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=OFF
    cmake --build cpp/build-host
"""

from __future__ import annotations

import ctypes
import json
import math
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"


class Library:
    def __init__(self, path: Path, prefix: str, entries: tuple[str, ...]) -> None:
        self.lib = ctypes.CDLL(str(path))
        self.prefix = prefix
        abi = getattr(self.lib, prefix + "_abi_version")
        abi.restype = ctypes.c_uint32
        abi.argtypes = []
        self.abi_version = abi()
        alloc = getattr(self.lib, prefix + "_alloc")
        alloc.restype = ctypes.c_void_p
        alloc.argtypes = [ctypes.c_size_t]
        free = getattr(self.lib, prefix + "_free")
        free.restype = None
        free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        self.alloc = alloc
        self.free = free
        self.entries: dict[str, object] = {}
        for entry in entries:
            fn = getattr(self.lib, f"{prefix}_{entry}")
            fn.restype = ctypes.c_void_p
            fn.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.c_void_p]
            self.entries[entry] = fn

    def invoke(self, entry: str, payload: bytes | None) -> bytes | None:
        data = payload or b""
        if data:
            inp = self.alloc(len(data))
            if not inp:
                raise MemoryError("alloc failed")
            ctypes.memmove(inp, data, len(data))
        else:
            inp = None
        out_len = self.alloc(8)
        ctypes.c_size_t.from_address(out_len).value = 0xDEADBEEF
        out = self.entries[entry](inp, len(data), out_len)
        length = ctypes.c_size_t.from_address(out_len).value
        if not out or length == 0:
            result = None
        else:
            result = ctypes.string_at(out, length)
            self.free(out, length)
        self.free(out_len, 8)
        if data:
            self.free(inp, len(data))
        return result


class Pair:
    def __init__(self, name: str, entries: tuple[str, ...]) -> None:
        rust_path = RUST_DIR / f"{name}.dll"
        cpp_path = CPP_DIR / f"{name}.dll"
        if not rust_path.exists():
            raise SystemExit(f"missing Rust reference library: {rust_path}")
        if not cpp_path.exists():
            raise SystemExit(f"missing C++ library: {cpp_path}")
        self.name = name
        self.rust = Library(rust_path, name, entries)
        self.cpp = Library(cpp_path, name, entries)
        if self.rust.abi_version != self.cpp.abi_version:
            raise SystemExit(
                f"ABI mismatch for {name}: {self.rust.abi_version} vs {self.cpp.abi_version}"
            )
        self.failures: list[str] = []
        self.total = 0

    def compare(self, entry: str, payload: bytes | None, label: str = "") -> None:
        self.total += 1
        rust = self.rust.invoke(entry, payload)
        cpp = self.cpp.invoke(entry, payload)
        if rust == cpp:
            return
        self.failures.append(
            f"[{self.name}:{entry}] {label}\n  rust: {self._text(rust)}\n  cpp : {self._text(cpp)}"
        )

    def compare_request(self, request: object, label: str = "") -> None:
        payload = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.compare("call", payload, label or repr(request)[:160])

    @staticmethod
    def _text(value: bytes | None) -> str:
        if value is None:
            return "<null>"
        try:
            if len(value) >= 8 and value[:4] in (b"DLQ1", b"DAG1"):
                return repr(value[:8]) + value[8:].decode("utf-8")[:600]
            return repr(value[:240])
        except Exception:
            return repr(value[:240])


def log_query_cases(pair: Pair) -> None:
    for payload in (
        b"",
        b"null",
        b"[]",
        b"not json",
        b"{}",
        b'{"op":"nope"}',
        b'{"op":1}',
        b'{"op":null}',
        b'{"op":"plan"}',
        b'{"op":"rows"}',
        b'{"op":"derive"}',
        b'{"op":"classify."}',
        b'{"op":"classify.nope"}',
        b'{"op":"classify.dnsMessage"}',
        b'{"op":"plan","name":"dns.recent"}x',
        b'{"op":"plan","name":"dns.recent"}   ',
        b'{"op":"\\u0070lan","name":"dns.recent"}',
        b'{"op":"\xff"}',
        b'  {"op":"plan","name":"dns.recent"}  ',
        b'{"op":"plan","name":"dns.recent","name":"cache.hits"}',
        b'{"op":"plan","name":"dns.recent","limit":1e999}',
    ):
        pair.compare("call", payload, repr(payload)[:120])

    query_names = [
        "dns.recent",
        "dns.query.countByPackage",
        "dns.query.recent",
        "dns.daily",
        "dns.blockedErrors.recent",
        "dns.topDomains",
        "dns.topReasons",
        "dns.blockedCount",
        "http.query.countByPackage",
        "http.query.recent",
        "dns.query.export",
        "http.query.export",
        "requests.export",
        "http.daily",
        "race.recent",
        "race.ranking",
        "race.summary",
        "race.strategy",
        "race.smart",
        "bootstrap.recent",
        "cache.entries",
        "cache.count",
        "cache.hits",
        "cache.lastHit",
        "cache.avgSize",
        "traffic.byDate",
        "traffic.hours",
        "traffic.days",
        "traffic.dateRange",
        "traffic.all",
        "subscription.total",
        "subscription.hits",
        "subscription.rows",
        "nope",
    ]
    for name in query_names:
        pair.compare_request({"op": "plan", "name": name})
    statuses = ["passed", "rewritten", "blocked", "error", "bypassed", "unknown", "", 5]
    for status in statuses:
        for name in ("dns.query.recent", "http.query.recent", "dns.query.export", "http.query.export", "requests.export"):
            pair.compare_request(
                {
                    "op": "plan",
                    "name": name,
                    "status": status,
                    "packages": ["com.a", "", 7, None, "com.b"],
                    "query": "  Example  ",
                    "packageName": "com.x",
                    "since": 100,
                    "until": 200,
                    "before": 150,
                    "limit": 50,
                }
            )
    for table in ("dns", "http", "other", None, 3):
        for name in ("subscription.total", "subscription.hits"):
            pair.compare_request({"op": "plan", "name": name, "table": table, "since": 5})
    for request in (
        {"op": "plan", "name": "dns.query.recent", "query": "  Ads\tΣ  "},
        {"op": "plan", "name": "dns.query.recent", "query": "   ", "packageName": ""},
        {"op": "plan", "name": "dns.query.recent", "packageName": 9},
        {"op": "plan", "name": "dns.query.recent", "limit": -1},
        {"op": "plan", "name": "dns.query.recent", "limit": 1.9},
        {"op": "plan", "name": "dns.query.recent", "limit": None},
        {"op": "plan", "name": "dns.query.recent", "since": 1.5, "before": -2.5},
        {"op": "plan", "name": "dns.query.recent", "since": None, "before": None, "until": None},
        {"op": "plan", "name": "dns.query.export", "packages": "com.a"},
        {"op": "plan", "name": "dns.query.export", "packages": ["com.a", "com.b", "com.c"]},
        {"op": "plan", "name": "http.query.export", "status": "error", "until": 3},
        {"op": "plan", "name": "requests.export", "includeDns": False, "includeHttps": True},
        {"op": "plan", "name": "requests.export", "includeDns": True, "includeHttps": False},
        {"op": "plan", "name": "requests.export", "includeDns": False, "includeHttps": False},
        {"op": "plan", "name": "requests.export", "includeDns": 0, "includeHttps": 1},
        {"op": "plan", "name": "requests.export", "includeDns": "false", "includeHttps": None},
        {"op": "plan", "name": "race.smart", "strategy": ""},
        {"op": "plan", "name": "race.smart", "strategy": "parallel_race", "since": 9},
        {"op": "plan", "name": "race.smart", "strategy": 4},
        {"op": "plan", "name": "race.ranking", "since": 9, "limit": 4},
        {"op": "plan", "name": "race.summary", "since": 0},
        {"op": "plan", "name": "race.strategy", "since": 1.2},
        {"op": "plan", "name": "traffic.byDate", "date": 9},
        {"op": "plan", "name": "traffic.hours", "date": "2026-12-13"},
        {"op": "plan", "name": "traffic.days", "startDate": "a", "endDate": "b"},
        {"op": "plan", "name": "traffic.dateRange", "startDate": "a", "endDate": None},
        {"op": "plan", "name": "cache.entries", "now": 123, "limit": 7},
        {"op": "plan", "name": "cache.lastHit", "now": 9, "limit": -2},
        {"op": "plan", "name": "subscription.hits", "table": "http", "since": 11},
        {"op": "plan", "name": "dns.topReasons", "since": 3, "limit": 4},
        {"op": "plan", "name": "bootstrap.recent", "since": None},
    ):
        pair.compare_request(request)

    rows_cases = [
        {"kind": "dns.record", "rows": [{}]},
        {
            "kind": "dns.record",
            "rows": [
                {"queryName": "TCP 1.1.1.1:443", "queryType": 1, "result": "PASSED"},
                {"queryName": "x", "queryType": 0, "result": "BLOCKED", "cached": 1, "message": "blocked_by=firewall:rule"},
                {"queryName": "y", "result": None, "packageName": 7, "cached": 1.0, "queryType": 1.9},
            ],
        },
        {
            "kind": "dns.row",
            "rows": [
                {},
                {"queryName": "TCP 1.1.1.1:443", "queryType": 1, "result": "PASSED"},
                {"queryName": "x", "queryType": 1, "result": "PASSED", "message": "matched rewrite rule"},
                {"queryName": "x", "result": "REWRITTEN", "message": " app = com.x , elapsed=12ms, blocked_by=rule"},
                {"queryName": "x", "result": "PASSED", "message": "blocked_by=firewall:ad, elapsed=-3ms", "blockSubscriptionId": 3.9, "packageName": None, "cached": "1"},
            ],
        },
        {
            "kind": "http.row",
            "rows": [
                {},
                {"outcome": "rewritten", "authority": None, "matchedRule": {"x": 1}, "blockSubscriptionId": 4},
                {"outcome": "resource_bypass", "protocol": "h2", "packageName": 2},
            ],
        },
        {
            "kind": "export.row",
            "rows": [
                {
                    "origin": "dns", "id": 7, "timestamp": 500, "queryName": "ads.example",
                    "queryType": 1, "result": "BLOCKED", "cached": 1,
                    "message": "blocked_by=adblock, elapsed=12ms", "packageName": "com.a",
                    "blockSubscriptionId": 3,
                },
                {
                    "origin": "https", "id": 9, "timestamp": 600, "packageName": "com.b",
                    "authority": "api.example", "protocol": "h2", "outcome": "allowed",
                    "matchedRule": None,
                },
                {"origin": 7, "id": 2, "message": 5},
                {},
            ],
        },
        {
            "kind": "race.row",
            "rows": [
                {"success": 1, "winnerElapsedMs": 5, "winnerProviderId": "a", "message": 7},
                {"success": 1.0, "winnerElapsedMs": None, "message": None, "providerCount": 2.8},
            ],
        },
        {
            "kind": "race.ranking",
            "rows": [
                {"providerId": "a", "wins": 2, "avgElapsed": 4.5},
                {"providerId": "b", "avgElapsed": 2.5},
                {"providerId": "c", "avgElapsed": -2.5},
                {"providerId": "d", "avgElapsed": None},
            ],
        },
        {"kind": "race.summary", "rows": [{"requests": 3, "successes": 2, "failures": 1, "avgElapsed": 5.5}]},
        {
            "kind": "race.strategy",
            "rows": [{"strategy": "smart_prediction", "requests": 2, "avgElapsedMs": 10.5, "primaryWins": 1}],
        },
        {
            "kind": "race.smart",
            "rows": [{"providerId": "p", "selectedCount": 2, "selectedSuccesses": 1, "avgSelectedElapsedMs": 8.25}],
        },
        {
            "kind": "bootstrap.stat",
            "rows": [{"ipId": "id", "ipName": "n", "ip": "1.1.1.1", "attempts": 3, "successes": 2, "failures": 1, "avgElapsedMs": 17.5}, {}],
        },
        {
            "kind": "cache.entry",
            "rows": [
                {"expiresAt": 5500, "queryType": None},
                {"expiresAt": 500},
                {"expiresAt": 1999, "queryType": 1.9},
            ],
            "nowMs": 1000,
        },
        {"kind": "traffic.row", "rows": [{"package_name": "p", "tx_bytes": 2, "rx_bytes": 3}, {}]},
        {
            "kind": "traffic.series",
            "rows": [
                {"date": "2026-12-13", "hour": 9, "tx_bytes": 2, "rx_bytes": 3},
                {"date": "2026-12-13", "tx_bytes": 2, "rx_bytes": 3},
                {"hour": 1.5},
            ],
        },
        {"kind": "subscription.row", "rows": [{"id": 3, "enabled": 1}, {"enabled": True}, {"id": 2.9}]},
        {"kind": "subscriptionHit", "rows": [{"id": 3, "hits": 4}, {"id": None, "hits": 2}, {}]},
        {"kind": "packageCount", "rows": [{"packageName": "a", "count": 2}, {}]},
        {"kind": "cacheLastHit", "rows": [{"queryName": "a", "queryType": None, "lastHitAt": 5}, {}]},
        {"kind": "count", "rows": [{"n": 7}, {}]},
        {
            "kind": "dns.daily",
            "rows": [
                {"total": 10, "blocked": 2, "error": 1, "bypassed": 3, "cached": 2, "samples": 4, "elapsedTotal": 40},
                {"total": 2, "blocked": 5, "error": 0, "bypassed": 0},
            ],
            "nowMs": 1,
        },
        {"kind": "dns.daily", "rows": []},
        {"kind": "dns.daily", "rows": [None]},
        {
            "kind": "http.daily",
            "rows": [
                {"outcome": "allowed", "count": 2},
                {"outcome": "blocked", "count": 3},
                {"outcome": "allowed", "count": 5},
                {"outcome": 7, "count": 1},
                None,
            ],
        },
        {"kind": "http.daily", "rows": []},
        {"kind": "unknown", "rows": []},
        {"kind": "unknown", "rows": [{}]},
        {"kind": 7, "rows": [{}]},
        {"rows": [{}]},
        {"kind": "dns.record", "rows": None},
        {"kind": "dns.record", "rows": "nope"},
        {"kind": "dns.record", "rows": [None, 1, [], "x", {"queryName": "a"}]},
    ]
    for request in rows_cases:
        pair.compare_request({"op": "rows", **request})

    classify_base = [
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "elapsed=5ms"},
        {"queryType": 0, "queryName": "x", "result": "PASSED"},
        {"queryType": 1, "queryName": "TCP 1.1.1.1:443", "result": "PASSED"},
        {"queryType": 1, "queryName": "UDP 1.1.1.1:53", "result": "BLOCKED"},
        {"queryType": 1, "queryName": "x", "result": "ERROR", "message": "blocked_by=connection"},
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "blocked_by=firewall:ad"},
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "blocked_by=rewrite=a"},
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "matched rewrite rule"},
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "复写"},
        {"queryType": 1, "queryName": "x", "result": "PASSED", "message": "覆写"},
        {"queryType": 1.9, "queryName": "x", "result": "REWRITTEN", "cached": True, "isConnection": 1},
        {"queryType": "1", "queryName": 7, "result": None, "message": 9, "outcome": "blocked"},
        {"queryName": "x", "result": "PASSED", "message": " app = com.x , resolved=1.2.3.4, blocked_by=rule, elapsed=28ms, elapsed=-3ms, unknown=x, empty="},
        {"queryName": "x", "result": "PASSED", "message": "app=a,elapsed=123ms,elapsed=bad"},
        {"queryName": "x", "result": "PASSED", "message": "elapsed=12, elapsed=ms, elapsed=0ms"},
        {"queryName": "x", "result": "PASSED", "message": "a elapsed=0ms b elapsed=9ms"},
        {"queryName": "x", "result": "PASSED", "message": "elapsed=99999999999999999999ms"},
        {"queryName": "x", "result": "PASSED", "message": "xelapsed=4ms"},
        {"queryName": "x", "result": "PASSED", "message": "elapsed=4mselapsed=8ms"},
        {"queryName": "x", "result": "PASSED", "message": "=x,app=,elapsed=ms"},
    ]
    for op in (
        "classify.dnsConnection",
        "classify.dnsLogStatus",
        "classify.dnsRow",
        "classify.httpRequestStatus",
        "classify.httpLogStatus",
        "classify.httpPassed",
        "classify.dnsMessage",
        "classify.dnsElapsed",
    ):
        for base in classify_base:
            pair.compare_request({"op": op, **base})
        for outcome in (
            "allowed", "rewritten", "blocked", "invalid", "passthrough", "bypassed",
            "unsupported_protocol", "resource_bypass", "whatever", "", None, 3,
        ):
            pair.compare_request({"op": op, "outcome": outcome})
        pair.compare_request({"op": op})

    derive_cases = [
        {
            "name": "feed", "limit": 2,
            "dns": [
                {"id": 1, "timestamp": 10, "queryType": 1, "queryName": "a", "result": "PASSED"},
                {"id": 2, "timestamp": 30, "queryType": 1, "queryName": "b", "result": "BLOCKED", "message": "elapsed=7ms"},
            ],
            "http": [{"id": 3, "timestamp": 20, "authority": "h", "outcome": "rewritten"}],
        },
        {
            "name": "feed", "limit": 3,
            "dns": [{"id": 1, "timestamp": 1}, {"id": 3, "timestamp": 2}, {"id": 2, "timestamp": 2}],
            "http": [{"id": 4, "timestamp": 2}, {"id": 5, "timestamp": 3}],
        },
        {"name": "feed"},
        {"name": "feed", "limit": 0, "dns": [{"id": 1}], "http": []},
        {"name": "feed", "limit": -3, "dns": [], "http": []},
        {"name": "feed", "limit": 1.9, "dns": [None, 7, {"id": 2.8, "queryType": "1", "packageName": 9, "cached": 1.0}], "http": [{"id": 9, "authority": 4, "matchedRule": [1], "blockedSubscriptionId": 3}]},
        {
            "name": "appCounts",
            "dns": [{"packageName": "b", "count": 2}, {"packageName": "a", "count": 2}],
            "http": [{"packageName": "b", "count": 1}, {"packageName": "", "count": 9}, {"packageName": 7, "count": 2}],
        },
        {
            "name": "appCounts",
            "dns": [{"packageName": "\U0001F600", "count": 1}, {"packageName": "\uFFFF", "count": 1}, {"packageName": "a", "count": 1.9}],
        },
        {
            "name": "race.board",
            "summary": {"requests": 3, "failures": 1, "averageLatencyMs": 5},
            "ranking": [{"providerId": "a", "wins": 2, "averageLatencyMs": 4}, {"providerId": "", "wins": 9, "averageLatencyMs": 1}],
            "names": {"a": "Alpha"},
        },
        {
            "name": "race.stats",
            "summary": {"requests": 3, "successes": 2, "failures": 1, "averageLatencyMs": 5},
            "ranking": [{"providerId": "a", "wins": 2, "averageLatencyMs": 4}],
            "strategy": [{"strategy": "s", "requests": 3, "successes": 2, "failures": 1, "averageElapsedMs": 10.5, "fallbackUses": 1, "fallbackSuccesses": 1, "primaryWins": 2}],
            "smart": [{"providerId": "a", "selectedCount": 2, "selectedSuccesses": 1, "averageElapsedMs": 8.5}, {"providerId": ""}],
            "names": {"a": "Alpha"},
        },
        {
            "name": "bootstrap.stats",
            "rows": [
                {"name": "a", "ip": "1", "attempts": 1, "successes": 1, "failures": 0, "averageElapsedMs": 10},
                {"name": "b", "ip": "2", "attempts": 3, "successes": 2, "failures": 1, "averageElapsedMs": 20},
            ],
        },
        {
            "name": "bootstrap.stats",
            "rows": [{"attempts": 0, "averageElapsedMs": 5}, {"attempts": 2.9, "averageElapsedMs": 1e20}],
        },
        {"name": "bootstrap.stats", "rows": []},
        {
            "name": "subscription.stats", "total": 10,
            "hits": [{"id": 1, "hits": 4}, {"id": 2, "hits": 6}],
            "subscriptions": [{"id": 1, "name": "A", "enabled": True}],
            "sortByName": True,
        },
        {
            "name": "subscription.stats", "total": 0,
            "hits": [{"id": 3, "hits": 2}, {"id": 1, "hits": 2}, {"id": 1, "hits": 3}, {"id": "x", "hits": 9}],
            "subscriptions": [{"id": 1, "name": "B", "enabled": 1}, {"id": 1, "name": "C", "enabled": 0}, {"id": 2, "name": None}, {"id": 4, "name": "A"}],
        },
        {
            "name": "subscription.stats", "total": 3, "sortByName": True,
            "hits": [{"id": 3, "hits": 2}, {"id": 1, "hits": 2}, {"id": 2, "hits": 2}],
            "subscriptions": [{"id": 1, "name": "b"}, {"id": 2, "name": "a"}, {"id": 3, "name": None}],
        },
        {"name": "subscription.stats", "total": -2, "hits": [{"id": 1, "hits": 1.5}], "subscriptions": []},
        {
            "name": "stats.requests",
            "dns": {"total": 5, "blocked": 2, "cached": 1},
            "http": {"total": 3, "byOutcome": {"blocked": 1, "invalid": 1, "allowed": 1, "x": 5}},
        },
        {"name": "stats.requests", "dns": {"total": 1}, "http": {"byOutcome": {"blocked": 2.5, "invalid": 3.0, "allowed": "x"}}},
        {"name": "stats.requests", "dns": [], "http": {"byOutcome": []}},
        {"name": "stats.data", "cached": 3, "avgResponseSize": 2.5, "txBytes": 4, "rxBytes": 5},
        {"name": "stats.data", "cached": 3, "avgResponseSize": 2.5},
        {"name": "stats.data", "cached": -3, "avgResponseSize": 2.5},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 0.5},
        {"name": "stats.data", "cached": 1, "avgResponseSize": -0.5},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 1e20},
        {"name": "stats.data", "cached": 3, "avgResponseSize": 1e-7},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 1e-6},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 1e-5},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 1e15},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 1e16},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 0.30000000000000004},
        {"name": "stats.data", "cached": 1, "avgResponseSize": 5e-324},
        {
            "name": "traffic.snapshot",
            "rows": [{"packageName": "a", "txBytes": 2, "rxBytes": 3}, None, {"txBytes": 4.9, "rxBytes": -1}],
            "startDate": "2026-12-07", "endDate": "2026-12-13",
        },
        {"name": "traffic.snapshot", "rows": "nope", "startDate": 5},
        {
            "name": "cache.hotspots",
            "rows": [None, {"domain": "second", "hitCount": 7}, {"domain": "third"}],
        },
        {
            "name": "cache.hotspots", "limit": 2,
            "rows": [None, {"domain": "second", "hitCount": 7}, {"domain": "third"}],
        },
        {"name": "cache.hotspots", "limit": -1, "rows": [{}]},
        {
            "name": "overview",
            "filteredMode": False, "off": False,
            "dnsDaily": {"passed": 4, "blocked": 2, "error": 1, "bypassed": 3, "cached": 2, "latencySamples": 4, "averageLatencyMs": 12.5, "cacheHitRate": 0.4},
            "httpDaily": {"byOutcome": {"allowed": 5, "rewritten": 2, "blocked": 1, "invalid": 1, "passthrough": 3, "other": 4}},
            "bootstrapRows": [{"name": "a", "ip": "1", "attempts": 1, "successes": 1, "failures": 0, "averageElapsedMs": 10}, {"name": "b", "ip": "2", "attempts": 3, "successes": 2, "failures": 1, "averageElapsedMs": 20}],
            "race": {"requests": 3, "successes": 2, "averageElapsed": 9.5},
            "dnsTotal": 10, "httpTotal": 5,
            "subscriptions": [{"id": 1, "name": "A", "enabled": 1}, {"id": 2, "name": "B", "enabled": 0}],
            "dnsHits": [{"id": 1, "hits": 4}, {"id": 3, "hits": 2}],
            "httpHits": [{"id": 2, "hits": 1}],
            "subscriptionLimit": 5,
            "recentLimit": 5,
            "recentDns": [{"timestamp": 10, "logStatus": "passed", "isConnection": False, "domain": "a", "queryType": 1, "result": "PASSED", "cached": False, "message": "m", "packageName": "com.a"}, {"timestamp": 30, "domain": "b"}],
            "recentHttp": [{"timestamp": 20, "logStatus": "passed", "authority": "h", "protocol": "h2", "packageName": "com.b", "matchedRule": None, "outcome": "allowed"}, {"timestamp": 20, "authority": None, "outcome": "blocked"}],
            "cacheRows": [None, {"domain": "second", "hitCount": 7}, {"domain": "third"}],
            "recentCacheLimit": 2,
            "raceRanking": [{"providerId": "a", "wins": 2, "averageElapsed": 4.5}, {"providerId": "", "wins": 9}, {"providerId": "b", "wins": 1, "averageElapsed": 2}],
            "topLimit": 8,
            "names": {"a": "Alpha"},
            "cacheEntries": 3, "cacheHits": 7,
        },
        {
            "name": "overview",
            "filteredMode": True, "off": True,
            "dnsDaily": {"passed": 4, "blocked": 2, "error": 1, "bypassed": 3, "cached": 2, "latencySamples": 0, "averageLatencyMs": 12.5, "cacheHitRate": 0.4},
            "httpDaily": {"byOutcome": {"allowed": 5, "rewritten": 2, "blocked": 1, "invalid": 1, "passthrough": 3, "other": 4}},
            "recentDns": [{"timestamp": 10}], "recentHttp": [{"timestamp": 20, "outcome": "allowed"}],
            "subscriptions": [], "dnsHits": [], "httpHits": [],
            "topLimit": 1, "subscriptionLimit": 0, "recentLimit": 0, "recentCacheLimit": 0,
        },
        {
            "name": "overview", "recentLimit": -2, "subscriptionLimit": -1, "topLimit": -1,
            "recentDns": [{"timestamp": 1}], "cacheRows": [{"domain": "x"}],
            "dnsHits": [{"id": 1, "hits": 1}], "subscriptions": [{"id": 1, "name": "A"}],
        },
        {"name": "overview", "bootstrapRows": [], "dnsDaily": {}, "httpDaily": {}},
        {"name": "unknown"},
        {"name": 7},
    ]
    for request in derive_cases:
        pair.compare_request({"op": "derive", **request})


def u8(value: int) -> bytes:
    return struct.pack("<B", value)


def u32(value: int) -> bytes:
    return struct.pack("<I", value & 0xFFFFFFFF)


def f64(value: float) -> bytes:
    return struct.pack("<d", value)


def string(value: str) -> bytes:
    raw = value.encode("utf-8")
    return u32(len(raw)) + raw


def opt_string(value: str | None) -> bytes:
    return u32(0xFFFFFFFF) if value is None else string(value)


def summary_payload(summary: dict) -> bytes:
    out = b""
    for key in ("dnsSamples", "blockedDns", "rewrittenDns", "cachedDns", "httpSamples", "blockedHttp", "bypassedHttp"):
        out += u32(summary.get(key, 0))
    out += opt_string(summary.get("unavailableReason"))
    domains = summary.get("topDomains", [])
    out += u32(len(domains))
    for domain, count in domains:
        out += string(domain) + u32(count)
    return out


def agent_cases(pair: Pair) -> None:
    paste_cases = [
        "",
        "   \n ",
        '{"apiKey":"sk-abcdefghijklmnop","baseUrl":"https://api.test/v1","model":"m1"}',
        '{"api_key":"sk-1","url":"https://x.test"}',
        '{"key":" k ","base_url":" u ","model":" m "}',
        '{"apiKey":"   ","baseUrl":5,"url":"https://x.test","model":null}',
        "{}",
        '{"a":1}',
        '{"apiKey":"sk-1"',
        "{not json}",
        "https://api.test/v1, sk-abcdefghijklmnop",
        "https://api.test/v1\nBearer sk-abcdefghijklmnop",
        "https://api.deepseek.com/v1/",
        "https://api.deepseek.com///",
        "  sk-abcdefghijklmnop\n ",
        "https://a.test\nx\n y",
        "https://api.test/v1; sk-abcdefghijklmnop",
        "https://api.test/v1, Bearer   abcdefghijklmnopqrstuvwxyz123456",
        "https://api.test/v1, abcdefghijklmnopqrstuvwxyz12345",
        "https://api.test/v1, abcdefghijklmnopqrstuvwxyz123456",
        "Bearer   abcdefghijklmnopqrstuvwxyz123456",
        "Bearer abcdefghijklmnopqrstuvwxyz123456",
        "Bearer sk-abcdefghijklmnop",
        "Bearer sk-abcdefghijklmnopqrstuvwxyz123456",
        "sk-abcdefghijklmno",
        "sk-abcdefghijklmnop",
        "sk-abcdefghijklmnopqrstuvwxyz123456",
        "xsk-abcdefghijklmnop",
        "sk-abcdefghijklmnop!",
        "sk-abcdefghijklmnop_extra-tail",
        "prefix abcdefghijklmnopqrstuvwxyz123456 suffix",
        "prefix abcdefghijklmnopqrstuvwxyz12345 suffix",
        "http://a.test/x(y) z",
        'http://a.test/x"y\'z',
        "http://a.test/\u3000x",
        "http://",
        "http:// https://b.test/v1",
        "https://a.test\nx\n y",
        "https://a.test\nsk-abcdefghijklmnop",
        "http://a.test/v1\r\nBearer\tabcdefghijklmnopqrstuvwxyz123456",
        "https://api.test/v1\t sk-abcdefghijklmnop",
        "sk-密钥-abcdefghijklmnop",
        "Bearer\u00a0abcdefghijklmnopqrstuvwxyz123456",
        "https://api.test/v1, https://b.test/v2, sk-abcdefghijklmnop",
        "https://api.test/v1, sk-abcdefghijklmnop, extra",
        "not a key at all",
        "Bearer ",
        "Bearer",
        "sk-",
    ]
    for text in paste_cases:
        pair.compare("paste", text.encode("utf-8"), repr(text))
    for raw in (b"\xff", b"abc\xffdef", b"http://a.test/\xff"):
        pair.compare("paste", raw, repr(raw))

    secret_payloads = [
        b"",
        u8(0),
        u8(0) + string(""),
        u8(0) + string("   "),
        u8(0) + string("sk-abc"),
        u8(0) + string("sk-密钥-🔑"),
        u8(1) + string(""),
        u8(1) + string("   "),
        u8(1) + string("!!!not-base64!!!"),
        u8(1) + string("YWJj"),
        u8(1) + string("YWJjZA"),
        u8(1) + string("YWJjZA==="),
        u8(1) + string("YWJjZA=="),
        u8(1) + string("YWJjZA="),
        u8(1) + string("YWJjZA==\n"),
        u8(1) + string("YWJjZA== "),
        u8(1) + string("YWJjZA==\u3000"),
        u8(1) + string("++++"),
        u8(1) + string("----"),
        u8(1) + string("____"),
        u8(1) + string("AA=="),
        u8(1) + string("AB=="),
        u8(1) + string("AAA="),
        u8(1) + string("AAB="),
        u8(1) + string("AAAA"),
        u8(1) + string("AA=A"),
        u8(1) + string("=AAA"),
        u8(2) + string("sk-abc"),
        u8(0) + string("sk-abc") + b"trailing",
        u8(0) + u32(0xFFFFFFFF),
        u8(0) + u32(5) + b"ab",
        u8(0) + u32(3) + b"\xff\xfe\xfd",
        u32(0) + string("sk-abc"),
    ]
    sealed = pair.rust.invoke("secret", u8(0) + string("sk-abc"))
    if sealed is not None:
        pair.compare("secret", u8(1) + sealed[8:], "open sealed sk-abc")
    for payload in secret_payloads:
        pair.compare("secret", payload, repr(payload)[:140])

    prompt_payloads = [
        b"",
        u8(0),
        u8(0) + string("example.com"),
        u8(0) + string("example.com") + string("sys") + opt_string("log line"),
        u8(0) + string("example.com") + string("  be brief  ") + opt_string(None),
        u8(0) + string("example.com") + string("") + opt_string("   "),
        u8(0) + string("example.com") + string("") + opt_string("  DNS: a.test -> BLOCKED \n"),
        u8(0) + string("域名.test") + string("  ") + opt_string("上下文\n行"),
        u8(1) + string(""),
        u8(1) + string("sys"),
        u8(1) + string("") + summary_payload({"dnsSamples": 1, "blockedDns": 1, "topDomains": [("a.test", 1)]}),
        u8(1) + string("sys") + summary_payload({"dnsSamples": 2, "unavailableReason": "简洁模式", "topDomains": [("a.test", 2), ("b.test", 1)]}),
        u8(1) + string("sys") + summary_payload({"dnsSamples": 0, "httpSamples": 0}),
        u8(1) + string("sys") + summary_payload({"httpSamples": 1, "blockedHttp": 1, "bypassedHttp": 0}),
        u8(2) + string("sys") + summary_payload({}),
        u8(0) + string("example.com") + string("sys"),
        u8(0) + string("example.com") + string("sys") + u32(0xFFFFFFFF),
        u8(0) + string("example.com") + string("sys") + opt_string(None) + b"extra",
        u8(0) + string("example.com") + u32(4) + b"ab",
        u8(0) + string("example.com") + string("sys") + u32(2) + b"\xff\xfe",
        u8(1) + string("sys") + summary_payload({})[:-2],
    ]
    for payload in prompt_payloads:
        pair.compare("prompt", payload, repr(payload)[:160])

    def summary_op0(dns: list[tuple[str, str, int]], http: list[str], unavailable: str | None) -> bytes:
        out = u8(0) + opt_string(unavailable) + u32(len(dns))
        for domain, result, cached in dns:
            out += string(domain) + string(result) + u8(cached)
        out += u32(len(http))
        for outcome in http:
            out += string(outcome)
        return out

    summary_payloads = [
        b"",
        u8(0),
        summary_op0([], [], None),
        summary_op0([("a.test", "PASSED", 0), ("a.test", "BLOCKED", 0), ("b.test", "CACHED", 1), ("c.test", "REWRITTEN", 0)], ["blocked", "passthrough"], None),
        summary_op0([("a.test", "blocked", 1), ("a.test", "Rewritten", 0), ("a.test", "PASSED", 0)], ["BLOCKED", "Bypassed", "bypassed", "invalid"], "简洁模式不产生 HTTPS 检查记录"),
        summary_op0([("a.test", "PASSED", 0)], [], ""),
        summary_op0([(f"h{i}.test", "PASSED", 0) for i in range(12)] + [("zz.test", "PASSED", 0), ("zz.test", "PASSED", 0)], [], None),
        summary_op0([("\U0001F600", "PASSED", 0), ("\uFFFF", "PASSED", 0)], [], None),
        summary_op0([("a.test", "PASSED", 2)], ["blocked", "passthrough"], None),
        u8(0) + opt_string(None) + u32(1) + string("a.test"),
        u8(0) + opt_string(None) + u32(0) + u32(1),
        u8(0) + opt_string(None) + u32(0) + u32(0) + b"extra",
        u8(0) + u32(0),
        u8(1) + summary_payload({"dnsSamples": 4, "blockedDns": 1, "rewrittenDns": 1, "cachedDns": 1, "httpSamples": 2, "blockedHttp": 1, "bypassedHttp": 1, "topDomains": [("a.test", 2)]}),
        u8(1) + summary_payload({"dnsSamples": 0, "httpSamples": 0}),
        u8(1) + summary_payload({"dnsSamples": 1, "unavailableReason": "reason  \n"}),
        u8(1) + summary_payload({"dnsSamples": 1, "httpSamples": 5, "unavailableReason": "reason"}),
        u8(2) + summary_payload({}),
        u8(1) + summary_payload({})[:-1],
    ]
    for payload in summary_payloads:
        pair.compare("summary", payload, repr(payload)[:160])

    def api_endpoint(op: int, base: str) -> bytes:
        return u8(op) + string(base)

    def api_body(op: int, body: str, fallback: str) -> bytes:
        return u8(op) + string(body) + string(fallback)

    def api_models(body: str) -> bytes:
        return u8(4) + string(body)

    def api_status(status: int, body: str) -> bytes:
        return u8(5) + u32(status) + string(body)

    api_payloads: list[bytes] = [
        b"",
        u8(6),
        u8(9),
        u8(0),
        u8(1),
        u8(2),
        u8(3),
        u8(4),
        u8(5),
    ]
    endpoints = [
        "https://api.deepseek.com",
        "https://api.openai.com/v1",
        "https://open.bigmodel.cn/api/paas/v4",
        "https://x.test/v1/chat/completions",
        "  https://x.test/api/  ",
        "  ",
        "",
        "HTTPS://API.OPENAI.COM/",
        "https://api.openai.com///",
        "https://api.openai.com/v1/",
        "https://x.test/v1/models",
        "https://x.test/chat/completions",
        "/chat/completions",
        "http://x.test/api//",
        "\u3000https://x.test\u00a0",
    ]
    for base in endpoints:
        api_payloads.append(api_endpoint(0, base))
        api_payloads.append(api_endpoint(1, base))

    temperatures = [0.2, 0.7, 0.0, -0.0, 1.0, 1e20, 1e-7, 1e-5, 1e-6, 0.30000000000000004, 1.2345678901234567, 5e-324, 1.7976931348623157e308, -2.5, math.nan, math.inf, -math.inf]
    for temperature in temperatures:
        payload = u8(2) + string("test-model") + f64(temperature) + u32(2)
        payload += string("system") + string("be brief")
        payload += string("user") + string('hi "quoted" \\ \n \t 中文')
        api_payloads.append(payload)
    api_payloads.extend(
        [
            u8(2) + string("   ") + f64(0.7) + u32(0),
            u8(2) + string("") + f64(0.2) + u32(1) + string("role") + string("content"),
            u8(2) + string("m") + f64(0.2) + u32(2) + string("a") + string("b"),
            u8(2) + string("m") + f64(0.2),
            u8(2) + string("m") + b"\x00" * 4,
            u8(2) + string("m") + f64(0.2) + u32(1) + string("role") + u32(2) + b"ab",
        ]
    )

    chat_bodies = [
        ('{"model":"test-model-v2","choices":[{"message":{"content":"  分析结论 "}}],"usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}}', "fallback"),
        ('{"choices":[{"text":" hi "}]}', "fallback"),
        ('{"choices":[{"message":{"content":"   "},"text":"hi"}]}', "m"),
        ('{"choices":[{"message":{"content":5},"text":" fallback "}]}', "m"),
        ('{"choices":[{"message":"x","text":" fallback "}]}', "m"),
        ('{"choices":[],"text":"x"}', "m"),
        ('{"choices":[{"text":"x"}],"model":"   ","usage":{"prompt_tokens":10.9,"completion_tokens":-2,"total_tokens":1e20}}', " fallback "),
        ('{"choices":[{"text":"x"}],"model":5,"usage":{"prompt_tokens":"5","total_tokens":null}}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":[]}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":{"total_tokens":1e20}}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":{"total_tokens":4294967295.0}}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":{"total_tokens":4294967295.4}}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":{"total_tokens":4294967296.0}}', "fallback"),
        ('{"choices":[{"text":"x"}],"usage":{"total_tokens":-1}}', "fallback"),
        ("not json", "m"),
        ("[]", "m"),
        ('{"choices":[{"message":{"content":"   "}}]}', "m"),
        ("{}", "m"),
        ('{"choices":[{"message":{"content":"\\u0000"}}]}', "m"),
        ('{"choices":[{"message":{"content":"x"}}]}', "m"),
        ('{"choices":[{"message":{"content":"x"}}]}', "  fallback  "),
    ]
    for body, fallback in chat_bodies:
        api_payloads.append(api_body(3, body, fallback))

    model_bodies = [
        '{"data":[{"id":"b-model"},{"id":"a-model"},{"id":"a-model"}]}',
        '{"models":["z","a"]}',
        '{"result":[{"model_id":"m2"},{"name":"m1"}]}',
        '{"data":null,"models":["m"]}',
        '{"data":5,"models":["m"]}',
        '{"data":[{"id":"  "},{"model_id":"m"},{"name":"n"},{"id":5,"name":"ok"},"s",5,null]}',
        '{"data":["\\uFFFF","\\ud83d\\ude00","a"]}',
        '{"data":[{"id":"\\uFFFF"},{"id":"\\ud83d\\ude00"}]}',
        '{"data":[]}',
        '{"data":[{"id":"  "},{}]}',
        "nope",
        "[]",
        "{}",
        '{"data":"x"}',
        '{"models":null,"result":[]}',
        '{"result":null}',
        '{"data":[null,true,[]]}',
    ]
    for body in model_bodies:
        api_payloads.append(api_models(body))

    status_bodies = [
        (401, '{"error":{"message":" Invalid token "}}'),
        (429, '{"message":"rate limited"}'),
        (503, ""),
        (404, "<html>"),
        (403, "{}"),
        (418, "{}"),
        (500, '{"error":{"message":"   "},"message":"fallback"}'),
        (500, '{"error":{"message":5},"message":" fallback "}'),
        (500, '{"error":5,"message":" fallback "}'),
        (500, '{"error":{"message":"err"},"message":"fallback"}'),
        (500, '{"message":5}'),
        (500, "[]"),
        (500, "null"),
        (500, '{"error":{"message":"x"}} trailing'),
        (600, '{"message":"x"}'),
        (65535, '{"message":"x"}'),
        (65536, '{"message":"x"}'),
        (0, '{"message":"x"}'),
        (500, '{"message":"' + "x" * 240 + '"}'),
        (500, '{"message":"' + "x" * 200 + '"}'),
        (500, '{"message":"' + "x" * 199 + '"}'),
        (500, '{"message":"' + "x" * 199 + "😀" + '"}'),
        (500, '{"message":"' + "x" * 200 + "😀" + '"}'),
        (500, '{"message":"' + "😀" * 150 + '"}'),
        (500, '{"message":"' + "中文" * 120 + '"}'),
    ]
    for status, body in status_bodies:
        api_payloads.append(api_status(status, body))

    for payload in api_payloads:
        pair.compare("api", payload, repr(payload)[:180])


def main() -> int:
    pairs = [
        (Pair("diting_log_query_core", ("call",)), log_query_cases),
        (
            Pair("diting_agent_core", ("paste", "secret", "prompt", "summary", "api")),
            agent_cases,
        ),
    ]
    total = 0
    failures: list[str] = []
    for pair, runner in pairs:
        runner(pair)
        total += pair.total
        failures.extend(pair.failures)
    if failures:
        print(f"differential phase 2b: {len(failures)}/{total} failed", file=sys.stderr)
        for failure in failures[:40]:
            print(failure, file=sys.stderr)
        if len(failures) > 40:
            print(f"... {len(failures) - 40} more", file=sys.stderr)
        return 1
    print(f"differential phase 2b: {total}/{total} identical")
    return 0


if __name__ == "__main__":
    sys.exit(main())
