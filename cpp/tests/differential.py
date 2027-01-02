#!/usr/bin/env python3
"""Differential harness comparing the C++ kernels against the Rust reference cdylibs.

The Rust cdylibs are built with:
    cargo build -p diting-schedule-core -p diting-subscription-core \
        -p diting-vpn-config-core -p diting-backup-core

The C++ host libraries are built with:
    cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=OFF
    cmake --build cpp/build-host
"""

from __future__ import annotations

import ctypes
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
FIXTURES = ROOT / "cpp" / "tests" / "fixtures"


class Library:
    def __init__(self, path: Path, prefix: str, entries: list[str]) -> None:
        self.prefix = prefix
        self.lib = ctypes.CDLL(str(path))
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
        self.entries = {}
        for entry in entries:
            fn = getattr(self.lib, prefix + "_" + entry)
            fn.restype = ctypes.c_void_p
            fn.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.c_void_p]
            self.entries[entry] = fn

    def call(self, entry: str, payload: bytes | None) -> bytes | None:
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
    def __init__(self, rust: Library, cpp: Library, name: str) -> None:
        self.rust = rust
        self.cpp = cpp
        self.name = name
        self.failures: list[str] = []
        self.total = 0

    def compare(self, entry: str, request: object, label: str = "") -> None:
        self.total += 1
        payload = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        a = self.rust.call(entry, payload)
        b = self.cpp.call(entry, payload)
        if a == b:
            return
        if entry == "export" and a and b and a[:8] == b[:8]:
            try:
                left = json.loads(a[8:].decode("utf-8"))
                right = json.loads(b[8:].decode("utf-8"))
                if (
                    left.get("error") == "writeFailed"
                    and right.get("error") == "writeFailed"
                    and isinstance(left.get("detail"), str)
                    and left["detail"]
                    and isinstance(right.get("detail"), str)
                    and right["detail"]
                ):
                    return
            except Exception:
                pass
        def text(value: bytes | None) -> str:
            if value is None:
                return "<null>"
            try:
                return value[8:].decode("utf-8")
            except Exception:
                return repr(value)
        self.failures.append(
            f"[{self.name}:{entry}] {label}\n  rust: {text(a)[:1200]}\n  cpp : {text(b)[:1200]}"
        )

    def compare_raw(self, entry: str, payload: bytes, label: str = "") -> None:
        self.total += 1
        a = self.rust.call(entry, payload)
        b = self.cpp.call(entry, payload)
        if a != b:
            self.failures.append(
                f"[{self.name}:{entry}] {label} raw mismatch: rust={a!r:.200} cpp={b!r:.200}"
            )


def load_pair(crate: str, prefix: str, entries: list[str]) -> Pair:
    rust_path = RUST_DIR / f"{crate}.dll"
    cpp_path = CPP_DIR / f"{crate}.dll"
    if not rust_path.exists():
        raise SystemExit(f"missing Rust reference library: {rust_path}")
    if not cpp_path.exists():
        raise SystemExit(f"missing C++ library: {cpp_path}")
    rust = Library(rust_path, prefix, entries)
    cpp = Library(cpp_path, prefix, entries)
    if rust.abi_version != cpp.abi_version:
        raise SystemExit(f"ABI mismatch for {crate}: {rust.abi_version} vs {cpp.abi_version}")
    return Pair(rust, cpp, crate)


def subscription_cases(pair: Pair) -> None:
    url_fixture = json.loads((FIXTURES / "url.json").read_text(encoding="utf-8"))
    for case in url_fixture["urls"]:
        parts = {
            "parsed": bool(case.get("parsed", False)),
            "hasScheme": bool(case.get("hasScheme", False)),
            "scheme": case.get("scheme") or "",
            "host": case.get("host") or "",
            "path": case.get("path") or "",
            "query": case.get("query") or "",
        }
        url = case.get("url") or ""
        pair.compare("call", {"op": "url.validate", "url": url, "urlParts": parts}, f"validate {url!r}")
        pair.compare(
            "call",
            {"op": "url.name", "url": url, "path": parts["path"], "host": parts["host"]},
            f"name {url!r}",
        )
        for template in (
            "https://m.example.com/{url}",
            "https://m.example.com/{scheme}/{host}{pathAndQuery}",
        ):
            pair.compare(
                "call",
                {"op": "url.build", "url": url, "template": template, "urlParts": parts},
                f"build {template!r} {url!r}",
            )
    for case in url_fixture["templates"]:
        template = case.get("template")
        pair.compare("call", {"op": "url.normalize", "template": template}, f"normalize {template!r}")
        example = case.get("exampleComponents") or {}
        parts = {
            "parsed": True,
            "hasScheme": True,
            "scheme": example.get("scheme") or "",
            "host": example.get("host") or "",
            "path": example.get("path") or "",
            "query": example.get("query") or "",
        }
        url = "https://example.com/rules.txt?q=1"
        for template_value in (template, None):
            pair.compare(
                "call",
                {"op": "url.build", "url": url, "template": template_value, "urlParts": parts},
                f"template build {template_value!r}",
            )
    for case in url_fixture["contents"]:
        pair.compare(
            "call",
            {"op": "url.lines", "content": case.get("content") or ""},
            f"lines {case.get('content')!r:.40}",
        )

    model_fixture = json.loads((FIXTURES / "model.json").read_text(encoding="utf-8"))
    for table, rows in (
        ("model.records", model_fixture["records"]),
        ("model.groups", model_fixture["groups"]),
        ("model.items", model_fixture["items"]),
    ):
        for case in rows:
            pair.compare("call", {"op": table, "rows": [case["row"]]}, f"{table} {case['row']}")
        pair.compare("call", {"op": table, "rows": [c["row"] for c in rows]}, f"{table} all")
        pair.compare("call", {"op": table, "rows": []}, f"{table} empty")
        pair.compare("call", {"op": table}, f"{table} missing")
    for key in model_fixture["kinds"]:
        row = {} if key == "null" else {"kind": key}
        pair.compare("call", {"op": "model.records", "rows": [row]}, f"kind {key!r}")
    for key in model_fixture["sourceTypes"]:
        row = {} if key == "null" else {"sourceType": key}
        pair.compare("call", {"op": "model.records", "rows": [row]}, f"sourceType {key!r}")
    for key in model_fixture["importStates"]:
        row = {} if key == "null" else {"importState": key}
        pair.compare("call", {"op": "model.records", "rows": [row]}, f"importState {key!r}")
    for key in model_fixture["autoUpdateStatuses"]:
        row = {} if key == "null" else {"status": key}
        pair.compare("call", {"op": "model.items", "rows": [row]}, f"autoUpdateStatus {key!r}")

    parts = {
        "parsed": True,
        "hasScheme": True,
        "scheme": "https",
        "host": "example.com",
        "path": "/rules.txt",
        "query": "",
    }
    for template in (None, "", "https://m/{url}", "ftp://m/{url}", "bad template"):
        for fallback in (True, False):
            for global_template in (None, "https://g/{url}"):
                pair.compare(
                    "call",
                    {
                        "op": "fetch.targets",
                        "record": {
                            "url": "https://example.com/rules.txt",
                            "sourceType": "remote",
                            "mirrorTemplate": template,
                            "mirrorFallback": fallback,
                        },
                        "globalTemplate": global_template,
                        "urlParts": parts,
                    },
                    f"targets {template!r} {fallback} {global_template!r}",
                )
    pair.compare(
        "call",
        {
            "op": "fetch.targets",
            "record": {
                "url": "content://x/rules.txt",
                "sourceType": "local",
                "mirrorTemplate": "https://m/{url}",
            },
            "globalTemplate": "https://g/{url}",
            "urlParts": parts,
        },
        "targets local",
    )
    for status in (None, 0, 200, 204, 304, 412, 500, -1):
        for validators in (True, False):
            pair.compare(
                "call",
                {"op": "fetch.verdict", "status": status, "useValidators": validators},
                f"verdict {status} {validators}",
            )
    for etag in (None, "", "abc", "W/\"1\""):
        for modified in (None, "", "yesterday"):
            for validators in (True, False):
                pair.compare(
                    "call",
                    {
                        "op": "fetch.headers",
                        "etag": etag,
                        "lastModified": modified,
                        "useValidators": validators,
                    },
                    f"headers {etag!r} {modified!r} {validators}",
                )
    for state in ("ready", "failed", "importing", None):
        for rule_count in (0, 5):
            for last_updated in (0, 100):
                for last_result in (None, "ok", "unchanged", "failed", "weird"):
                    pair.compare(
                        "call",
                        {
                            "op": "health.classify",
                            "importState": state,
                            "ruleCount": rule_count,
                            "lastUpdated": last_updated,
                            "lastResult": last_result,
                        },
                        f"health {state} {rule_count} {last_updated} {last_result}",
                    )
    rows = [
        {"importState": "ready", "ruleCount": 5, "lastUpdated": 100},
        {"importState": "failed", "ruleCount": 5, "lastUpdated": 100},
        {"importState": "failed", "ruleCount": 0, "lastUpdated": 0},
        {"importState": "ready", "ruleCount": 0, "lastUpdated": 0},
    ]
    pair.compare("call", {"op": "health.summary", "rows": rows}, "health summary")
    pair.compare("call", {"op": "health.summary"}, "health summary missing")

    for source_type in ("local", "remote", None, "LOCAL"):
        for url in ("", "   ", "content://x/Rules.TXT", "content://x/y/.txt", "https://example.com/a", "ftp://bad"):
            for name in ("", "  My Name  ", None):
                for template in (None, "", "https://m/{url}", "bad"):
                    pair.compare(
                        "call",
                        {
                            "op": "prepare.add",
                            "url": url,
                            "sourceType": source_type,
                            "name": name,
                            "kind": " HOSTS ",
                            "mirrorTemplate": template,
                            "mirrorFallback": False,
                            "nowMs": 1234,
                            "groupId": 7,
                            "urlParts": parts,
                        },
                        f"prepare.add {source_type} {url!r} {name!r} {template!r}",
                    )
    for existing_source in ("local", "remote"):
        for existing_url in ("content://x/a.txt", "https://example.com/old.txt"):
            for url in ("", "https://example.com/new.txt", "bad"):
                for name in ("", "  ", "New"):
                    for kind in ("domain", " HOSTS ", "weird"):
                        for template in (None, "", "https://m/{url}"):
                            pair.compare(
                                "call",
                                {
                                    "op": "prepare.edit",
                                    "existing": {
                                        "url": existing_url,
                                        "name": "Old",
                                        "kind": "domain",
                                        "sourceType": existing_source,
                                    },
                                    "url": url,
                                    "name": name,
                                    "kind": kind,
                                    "mirrorTemplate": template,
                                    "mirrorFallback": True,
                                    "groupId": 3,
                                    "urlParts": parts,
                                },
                                f"prepare.edit {existing_source} {url!r} {name!r} {kind!r} {template!r}",
                            )
    for name in ("", "  ", "N"):
        for template in ("", "  ", "https://m/{url}"):
            pair.compare("call", {"op": "prepare.mirror", "name": name, "template": template}, f"prepare.mirror {name!r} {template!r}")

    schedule_cases(pair, prefix_ops=True)


def schedule_cases(pair: Pair, prefix_ops: bool) -> None:
    hour = 3_600_000
    day = 86_400_000
    minute = 60_000

    def slots(around: int) -> list[dict[str, int]]:
        return [{"day": d, "ms": d * day + 4 * hour} for d in range(around - 4, around + 9)]

    def request(schedule: str, since_ms: int, now_ms: int) -> dict[str, object]:
        now_day = now_ms // day
        since_day = max(since_ms, 0) // day
        return {
            "schedule": schedule,
            "intervalHours": 24,
            "timeMinutes": 4 * 60,
            "sinceMs": since_ms,
            "nowMs": now_ms,
            "nowDay": now_day,
            "sinceDay": since_day,
            "sinceBeforeDay": max(since_ms - 1, 0) // day,
            "slots": slots(max(now_day, since_day)),
            "records": [],
        }

    def emit(schedule_request: dict[str, object], records: list[tuple[int, int]], label: str) -> None:
        body = dict(schedule_request)
        body["records"] = [{"id": i, "lastAttemptAt": last} for i, last in records]
        op = "schedule.evaluate" if prefix_ops else "schedule.evaluate"
        pair.compare("call", {"op": op, **body}, label)

    now = 100 * day + 9 * hour
    base = request("interval", 0, now)
    for rows in ([(1, 0)], [(1, now - 23 * hour)], [(1, now - 24 * hour)], [(1, now - 2 * hour), (2, now - 20 * hour), (3, now - 10 * hour)], []):
        emit(base, rows, f"interval {rows}")
    emit(base, [(1, 100 * day + 5 * hour)], "interval future record")
    for schedule in ("daily", "every_other_day", "pause", "window", "weird"):
        for since, current in (
            (100 * day + 12 * hour, 102 * day + 9 * hour),
            (102 * day + 12 * hour, 102 * day + 13 * hour),
            (102 * day + 12 * hour, 104 * day + 9 * hour),
            (105 * day + 4 * hour + minute, 105 * day + 4 * hour + minute),
        ):
            for rows in ([(1, 0)], [(1, 101 * day + 5 * hour)], [(1, current - hour)], [(1, current)]):
                emit(request(schedule, since, current), rows, f"{schedule} {since} {current} {rows}")
    dst_day = 20_000
    dst_slot = dst_day * day + 3 * hour
    next_slot = (dst_day + 1) * day + 4 * hour
    dst_request = {
        "schedule": "daily",
        "intervalHours": 24,
        "sinceMs": dst_slot - day,
        "nowMs": dst_slot + minute,
        "nowDay": dst_day,
        "sinceDay": dst_day - 1,
        "sinceBeforeDay": dst_day - 2,
        "slots": [
            {"day": dst_day - 1, "ms": (dst_day - 1) * day + 4 * hour},
            {"day": dst_day, "ms": dst_slot},
            {"day": dst_day + 1, "ms": next_slot},
        ],
        "records": [],
    }
    for rows in ([(1, dst_slot - hour)], [(1, dst_slot + minute)], [(1, 0)]):
        emit(dst_request, rows, f"dst {rows}")
    for expression in ("30 23 * * *", "*/5 * * * *", "0 0 1 * *", "1-59/9223372036854775807 * * * *", "not a cron", "* * * *", "60 * * * *"):
        for now_ms in (1706744700000, 0, -1, 9223372036854775807, -9223372036854775808):
            body = {"schedule": "cron", "cron": expression, "nowMs": now_ms, "records": [{"id": 1, "lastAttemptAt": 0}]}
            pair.compare("call", {"op": "schedule.evaluate", **body}, f"cron {expression} {now_ms}")
            body2 = dict(body)
            body2["records"] = [{"id": 1, "lastAttemptAt": now_ms}]
            pair.compare("call", {"op": "schedule.evaluate", **body2}, f"cron same {expression} {now_ms}")
    for start, end in ((120, 240), (23 * 60, 120), (0, 0), (100, 100), (1440, 0)):
        for now_minutes in (0, 30, 150, 300, 1439):
            now_ms = 1709251200000 + now_minutes * minute
            body = {
                "schedule": "window",
                "windowStartMinutes": start,
                "windowEndMinutes": end,
                "nowMs": now_ms,
                "records": [{"id": 1, "lastAttemptAt": 0}],
            }
            pair.compare("call", {"op": "schedule.evaluate", **body}, f"window {start} {end} {now_minutes}")
    for hours in (0, 1, 24, 100, 9223372036854775807):
        for since in (0, now):
            body = {"schedule": "interval", "intervalHours": hours, "sinceMs": since, "nowMs": now, "records": [{"id": 1, "lastAttemptAt": now - hour}]}
            pair.compare("call", {"op": "schedule.evaluate", **body}, f"interval hours {hours} {since}")
    for bad in ({}, {"schedule": "interval"}, {"op": "schedule.evaluate"}, {"op": "schedule.evaluate", "schedule": "nope"}):
        pair.compare("call", bad, f"schedule bad {bad}")
    for rules_doc in (
        {
            "nowMs": now,
            "rules": [
                {"id": "a", "kind": "interval", "intervalHours": 24, "lastAttemptAt": 0},
                {"id": "b", "kind": "interval", "intervalHours": 24, "lastAttemptAt": now - 23 * hour},
            ],
        },
        {
            "nowMs": now,
            "rules": [
                {"id": "a", "kind": "daily", "timeMinutes": 240, "lastAttemptAt": 0, "sinceMs": 0},
                {"id": "b", "kind": "cron", "cron": "0 9 * * *", "lastAttemptAt": now - day},
                {"id": "c", "kind": "window", "windowStartMinutes": 0, "windowEndMinutes": 1440, "lastAttemptAt": 0},
                {"id": "d", "kind": "pause", "pauseUntilMs": now + hour, "lastAttemptAt": 0},
                {"id": "e", "kind": "weird"},
                {"kind": "interval", "intervalHours": 1},
            ],
        },
        {"nowMs": now, "rules": []},
        {"rules": [{"id": "x", "kind": "interval", "intervalHours": 1}]},
    ):
        pair.compare("call", {"op": "schedule.rules", **rules_doc}, f"schedule.rules {rules_doc}")


def backup_cases(pair: Pair) -> None:
    fields = {
        "providers": {
            "itemsJson": json.dumps([
                {"id": "p1", "name": "P1", "protocol": "DOH", "url": "https://a"},
                {"name": "NoId", "protocol": "DOT"},
            ]),
            "selectedProviderId": "p1",
            "resolutionMode": "race",
            "presetDnsService": "cloudflare",
            "raceTestDomain": " example.com ",
            "catalog": [
                {"id": "p1", "name": "P1", "protocol": "DOH"},
                {"id": "preset_cf", "name": "CF", "protocol": "doh"},
            ],
            "raceProviderIds": ["p1", "preset_cf", 5],
            "smartPredictionProviderIds": ["missing"],
            "parallelRaceProviderIds": [],
            "primaryBackupProviderIds": ["p1"],
            "latencyTestProviderIds": ["preset_cf"],
            "homeVisibleProtocols": ["DOH", " dot ", "DOH"],
            "homeHiddenProviderIds": ["p1"],
            "homeVisibleProviderIds": ["preset_cf"],
        },
        "bootstrap": {"enabled": True, "presetIds": ["b", "a", "b"], "customJson": "{\"x\":[1,2]}"},
        "cache": {"enabled": True, "preset": "aggressive", "ttlScalePercent": 150},
        "outbound": {"enabled": True, "protocol": "SOCKS5", "host": "127.0.0.1", "port": 7890, "proxyAppPackage": "com.proxy", "username": "u", "password": "p"},
        "subscriptions": {
            "groups": [{"id": 1, "name": "Group A"}],
            "mirrorTemplates": [{"name": "M", "template": "https://m/{url}", "extra": 1}],
            "items": [
                {"url": "https://a", "name": "A", "kind": " HOSTS ", "sourceType": "local", "enabled": False, "groupId": 1, "mirrorTemplate": "https://m/{url}", "mirrorFallback": 0},
                {"url": "https://b", "name": "B", "kind": "domain", "sourceType": "remote", "enabled": 1, "groupId": 2},
                {},
            ],
        },
        "domainRules": {
            "block": [{"pattern": "a.com", "enabled": True, "important": True, "appScope": "com.a", "appInverted": 1, "rawLine": "||a.com^", "groupName": "G"}],
            "allow": [{"pattern": "b.com", "enabled": False, "important": 0, "rawLine": "@@b.com"}],
        },
        "rewriteDomain": {"rows": [
            {"pattern": "a.com", "targetType": "IPv4", "targetValue": "1.2.3.4", "rawLine": "a.com 1.2.3.4", "enabled": True},
            {"pattern": "b.com", "targetType": "IPv6", "targetValue": "::1"},
            {"pattern": "c.com", "targetType": "CNAME", "targetValue": "x.com"},
        ]},
        "rewriteCname": {"rows": [
            {"pattern": "a.com", "targetType": "CNAME", "targetValue": "x.com"},
            {"pattern": "b.com", "targetType": "IPv4", "targetValue": "1.2.3.4"},
        ]},
        "addressRules": {"rows": [{"pattern": "1.1.1.1", "kind": "IPv4", "rawLine": "1.1.1.1", "enabled": 0}]},
        "excluded": {"packages": [" com.b ", "com.a", "com.a", " ", 3]},
        "blocked": {"enabled": 1, "packages": ["com.c", " com.a "]},
        "allowlist": {"enabled": True, "rules": {"com.a": ["b.com", " a.com "], "com.b": [], " ": ["x"]}},
        "httpInspection": {"enabled": True, "http3Enabled": 1, "packages": ["com.x", "com.x"]},
        "appearance": {
            "themeMode": "dark",
            "palette": "blue",
            "liquidGlassMode": "on",
            "bottomBarStyle": "compact",
            "tabTransition": "fade",
            "componentOpacity": 0.800000011920929,
            "hapticEnabled": True,
            "bottomBarIds": ["a", "b"],
            "customBackgroundEnabled": False,
            "homePowerButtonOpacity": "0.5",
            "homePoemOpacity": 1.5,
            "homeDnsDetailOpacity": -1,
            "homeSentenceRunning": "run",
            "homeSentenceStopped": "stop",
            "customBackgroundUri": "content://bg",
        },
        "system": {
            "bypassLan": True,
            "ipv6Mode": "auto",
            "routeAddress": ["10.0.0.0/8", " 192.168.0.0/16 "],
            "routeExcludeAddress": ["1.1.1.1/32"],
            "logRetentionDays": 7,
            "autoCleanupPolicies": "x",
            "dnsLogMode": "full",
            "hideFromRecents": True,
            "floatingLogEnabled": True,
            "floatingLogPanelSize": 42,
            "disableStartupUpdateCheck": False,
            "appLanguageMode": "zh",
            "notificationPersistent": True,
            "notificationSpeed": True,
            "notificationStatsItems": ["a", 1, "b"],
            "customRunningNotificationText": "r",
            "customStoppedNotificationText": "s",
            "domainRulesEnabled": True,
            "addressRulesEnabled": True,
            "encryptedDnsBlockingEnabled": True,
            "blockResponseMode": "nxdomain",
            "allowEditDefaultWhitelist": True,
            "dynamicBlockResponse": {"enabled": 1, "requestThreshold": 5, "windowSeconds": 30, "nxDomainDurationSeconds": 120},
            "appTrafficStatsEnabled": False,
            "trafficStatsRetentionDays": 60,
            "trafficStatsHideSystemApps": True,
            "subscriptionAutoUpdateEnabled": True,
            "subscriptionAutoUpdateIntervalHours": 6,
            "subscriptionAutoUpdateSchedule": "daily",
            "subscriptionAutoUpdateTimeMinutes": 240,
        },
    }
    all_groups = list(fields.keys())
    pair.compare(
        "export",
        {"nowMs": 123456789, "groups": all_groups, "fields": fields},
        "export all groups",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": [], "fields": {}},
        "export empty selection",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["excluded", "excluded", "bogus", "system"], "fields": fields},
        "export dedupe selection",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["providers"], "fields": {"providers": {"itemsJson": "not json"}}},
        "export invalid providers",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["providers"], "fields": {"providers": {"itemsJson": "{\"a\":1}"}}},
        "export providers non-array json",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["providers"], "fields": {"providers": {"itemsJson": "   "}}},
        "export providers blank json",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["bootstrap"], "fields": {"bootstrap": {"customJson": "{bad"}}},
        "export invalid bootstrap",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["bootstrap"], "fields": {"bootstrap": {"customJson": "  "}}},
        "export blank bootstrap",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": ["excluded"], "fields": {"excluded": {"packages": ["com.a"]}}, "outputPath": None},
        "export outputPath null",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": [], "fields": {}, "outputPath": 42},
        "export outputPath non-string",
    )
    pair.compare(
        "export",
        {"nowMs": 1, "groups": [], "fields": {}, "outputPath": "Z:/definitely/missing/dir/out.json"},
        "export unwritable path",
    )

    export_response = pair.rust.call(
        "export",
        json.dumps({"nowMs": 123456789, "groups": all_groups, "fields": fields}).encode("utf-8"),
    )
    content = json.loads(export_response[8:].decode("utf-8"))["content"]

    current = {
        "providers": {
            "itemsJson": json.dumps([
                {"id": "keep-id", "name": "P1", "protocol": "DOT", "url": "https://old"},
                {"id": "user_no_id", "name": "NoId", "protocol": "DOT"},
            ]),
            "presets": [{"id": "preset_cf", "name": "CF", "protocol": "DOH"}],
            "homeVisibleProtocols": ["DOT"],
        },
        "bootstrap": {"enabled": False, "presetIds": ["a"], "customJson": "{}"},
        "cache": {"enabled": False, "preset": "standard", "ttlScalePercent": 100},
        "outbound": {"enabled": False, "protocol": "SOCKS5", "host": "127.0.0.1", "port": 7890},
        "subscriptions": {
            "groupNames": ["Group A", "Other"],
            "urls": [{"url": "https://a", "kind": "hosts"}],
        },
        "domainRules": {
            "block": [{"pattern": "a.com", "important": True, "appScope": "com.a"}],
            "allow": [{"pattern": "c.com"}],
        },
        "rewriteDomain": {"rows": [
            {"id": 9, "pattern": "a.com", "targetType": "IPv4", "targetValue": "5.6.7.8"},
            {"id": 10, "pattern": "b.com", "targetType": "IPv6", "targetValue": "::1"},
        ]},
        "rewriteCname": {"rows": [{"id": 1, "pattern": "a.com", "targetType": "CNAME", "targetValue": "y.com"}]},
        "addressRules": {"rows": [{"pattern": "1.1.1.1", "kind": "IPv4"}]},
        "excluded": {"packages": ["com.c"]},
        "blocked": {"enabled": True, "packages": ["com.b"]},
        "allowlist": {"enabled": True, "rules": {"com.a": ["a.com"], "com.c": ["z.com"]}},
        "httpInspection": {"enabled": True, "packages": ["com.a"]},
        "appearance": {
            "themeMode": "light",
            "palette": "",
            "bottomBarIds": ["a", "b"],
            "homeSentenceRunning": "old",
            "componentOpacity": 0.9,
        },
        "system": {
            "bypassLan": False,
            "ipv6Mode": "ipv4",
            "routeAddress": ["10.0.0.0/8"],
            "logRetentionDays": 7,
            "floating_log_panel_size": 42,
            "notificationStatsItems": ["a", "b"],
            "addressRulesEnabled": True,
            "encryptedDnsBlockingEnabled": False,
            "http3Enabled": False,
            "allow_edit_default_whitelist": True,
            "dynamicBlockResponse": {"enabled": False, "requestThreshold": 5, "windowSeconds": 30, "nxDomainDurationSeconds": 120},
            "app_traffic_stats_enabled": True,
            "traffic_stats_retention_days": 30,
            "traffic_stats_hide_system_apps": False,
            "subscriptionAutoUpdateEnabled": False,
            "subscriptionAutoUpdateIntervalHours": 6,
            "subscriptionAutoUpdateSchedule": "daily",
            "subscriptionAutoUpdateTimeMinutes": 240,
        },
    }
    for has_database in (True, False):
        pair.compare(
            "import",
            {"content": content, "nowMs": 999, "hasDatabase": has_database, "current": current},
            f"import full hasDb={has_database}",
        )
    pair.compare(
        "import",
        {"content": content, "nowMs": 999, "hasDatabase": True, "current": {}},
        "import full empty current",
    )
    pair.compare(
        "import",
        {"content": content, "nowMs": 999, "hasDatabase": True, "current": current, "onlyGroups": ["system", "appearance", "bogus"]},
        "import onlyGroups",
    )
    pair.compare(
        "import",
        {"content": content, "nowMs": 999, "hasDatabase": True, "current": current, "onlyGroups": []},
        "import onlyGroups empty",
    )
    pair.compare(
        "import",
        {"content": content, "nowMs": 999, "hasDatabase": True, "current": current, "onlyGroups": "system"},
        "import onlyGroups non-array",
    )

    envelopes = [
        "",
        "   \n\t ",
        "hello",
        "[]",
        "null",
        "123",
        '"text"',
        "{}",
        '{"foo":1}',
        '{"formatVersion":10}',
        '{"format":"diting-backup"}',
        '{"format":"diting-backup","version":1}',
        '{"format":"diting-backup","version":0,"data":{}}',
        '{"format":"diting-backup","version":-1,"data":{}}',
        '{"format":"diting-backup","version":99,"data":{}}',
        '{"format":"diting-backup","version":"1","data":{}}',
        '{"format":"diting-backup","version":1.0,"data":{}}',
        '{"format":"diting-backup","version":1.5,"data":{}}',
        '{"format":"diting-backup","version":1,"data":[]}',
        '{"format":"diting-backup","version":1,"data":{}}',
        '{"format":"diting-backup","version":2,"data":{"excluded":["com.a"]}}',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]}}',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]}} trailing',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]}',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]},"exportedAt":123}',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]},"exportedAt":1.5}',
        '{"format":"diting-backup","version":3,"data":{"excluded":["com.a"]},"exportedAt":"x"}',
        '  {"format":"diting-backup","version":3,"data":{"excluded":["com.a"]}}  ',
    ]
    for index, envelope in enumerate(envelopes):
        pair.compare(
            "import",
            {"content": envelope, "nowMs": 5, "hasDatabase": True, "current": current},
            f"envelope {index} {envelope!r:.60}",
        )

    # Per-group malformed payloads to exercise the error and fallback branches.
    group_payloads: dict[str, list[object]] = {
        "providers": [None, [], [{"name": "A"}], {"items": [{"name": "A"}]}, {"items": "x"}, {"items": [], "selection": {"selectedProvider": {"id": "p"}, "resolutionMode": "", "raceTestDomain": "  ", "raceProviderRefs": [{"id": "p"}, {"name": "CF", "protocol": "doh"}, 3], "homeProviderVisibility": {"visibleProtocols": [], "hiddenProviderRefs": [], "visibleProviderRefs": [{"id": "missing"}]}}}],
        "bootstrap": [None, [], {}, {"enabled": True}, {"presetIds": []}, {"custom": None}, {"custom": {"a": 1}}],
        "cache": [None, [], {}, {"enabled": True}, {"preset": "custom"}, {"ttlScalePercent": 0}, {"ttlScalePercent": 9999}, {"preset": "standard", "ttlScalePercent": 150}, {"ttlScalePercent": -5}],
        "outbound": [None, [], {}, {"protocol": ""}, {"host": "h"}, {"port": "80"}, {"port": 1080}],
        "subscriptions": [None, [], {}, {"groups": [1, {"name": " "}, {"name": "New"}]}, {"mirrorTemplates": [{"name": " ", "template": "t"}, {"name": "n", "template": " t "}]}, {"items": [1, {}, {"url": " "}, {"url": "https://a"}, {"url": "https://new", "name": "N", "mirrorFallback": False, "enabled": False}]}],
        "domainRules": [None, {}, [], [1, {}, {"pattern": " "}, {"pattern": "new.com", "kind": "allow", "rawLine": " r ", "enabled": False}, {"pattern": "new.com", "kind": "allow", "important": True, "appScope": "a", "appInverted": True}, {"pattern": "new.com", "kind": "allow", "important": True, "appScope": "a"}]],
        "rewriteDomain": [None, {}, [], [1, {}, {"pattern": "p"}, {"pattern": "p", "targetType": "CNAME", "targetValue": "v"}, {"pattern": "new.com", "targetType": "IPv4", "targetValue": "1.2.3.4"}, {"pattern": "a.com", "targetType": "IPv4", "targetValue": "9.9.9.9", "rawLine": "x"}, {"pattern": "a.com", "targetType": "IPv4", "targetValue": "9.9.9.9"}, {"pattern": "b.com", "targetType": "IPv6", "targetValue": "::2", "enabled": False}]],
        "rewriteCname": [None, {}, [], [{"pattern": "a.com", "targetType": "CNAME", "targetValue": "z.com"}, {"pattern": "x.com", "targetType": "IPv6", "targetValue": "::1"}]],
        "addressRules": [None, {}, [], [1, {}, {"pattern": "p"}, {"pattern": "p", "kind": ""}, {"pattern": "p", "kind": "IPv4"}, {"pattern": "2.2.2.2", "kind": "IPv6", "rawLine": " r ", "enabled": False}]],
        "excluded": [None, [], [" ", "com.a"], {"x": 1}, {"com.x": 1}],
        "blocked": [None, [], {}, {"packages": ["com.a"], "enabled": True}, {"packages": {"com.x": 1}}],
        "allowlist": [None, [], {}, {"rules": {"com.a": ["b", "a"], " ": ["x"], "com.b": []}}, {"rules": {"com.a": "notarray"}}, {"enabled": True, "rules": []}],
        "httpInspection": [None, [], {}, {"packages": ["a", "b"], "http3Enabled": True}, {"packages": {"a": 1}, "http3Enabled": False}],
        "appearance": [None, [], {}, {"themeMode": "dark"}, {"bottomBarIds": ["a"]}, {"bottomBarIds": ["a", "b"]}, {"componentOpacity": "0.5", "homePoemOpacity": 0.2}, {"componentOpacity": 2}, {"homeSentenceRunning": "", "homeSentenceStopped": "new"}, {"homeSentenceRunning": "new"}, {"homeSentenceRunning": 5}, {"componentOpacity": "nan"}],
        "system": [None, [], {}, {"ipv6Mode": " AUTO "}, {"ipv6Mode": "bad"}, {"routeAddress": {"b": 1, "a": 2}}, {"routeExcludeAddress": "bad"}, {"floatingLogPanelSize": 43}, {"notificationStatsItems": ["b", 1, "a"]}, {"customRunningNotificationText": "", "customStoppedNotificationText": "s"}, {"addressRulesEnabled": False, "http3Enabled": True}, {"allowEditDefaultWhitelist": False}, {"dynamicBlockResponse": {"enabled": True, "requestThreshold": 1.9, "windowSeconds": 999, "nxDomainDurationSeconds": "60"}}, {"dynamicBlockResponse": {"requestThreshold": 50}}, {"appTrafficStatsEnabled": False, "trafficStatsRetentionDays": 61.5, "trafficStatsHideSystemApps": "yes"}, {"trafficStatsHideSystemApps": True}, {"subscriptionAutoUpdateEnabled": True, "subscriptionAutoUpdateIntervalHours": 12, "subscriptionAutoUpdateSchedule": "weekly", "subscriptionAutoUpdateTimeMinutes": 61}, {"subscriptionAutoUpdateSchedule": ""}, {"subscriptionAutoUpdateTimeMinutes": 0}],
    }
    for group, payloads in group_payloads.items():
        for index, payload in enumerate(payloads):
            document = {"format": "diting-backup", "version": 3, "exportedAt": 1, "data": {group: payload}}
            pair.compare(
                "import",
                {"content": json.dumps(document, ensure_ascii=False), "nowMs": 42, "hasDatabase": True, "current": current},
                f"group {group} #{index}",
            )
            pair.compare(
                "import",
                {"content": json.dumps(document, ensure_ascii=False), "nowMs": 42, "hasDatabase": False, "current": {}},
                f"group {group} #{index} noDb",
            )
    # Non-object data group values and mixed docs.
    for content_doc in (
        {"excluded": ["com.a"], "blocked": {"packages": ["com.b"]}, "system": {"bypassLan": True}},
        {"unknown": 1, "excluded": ["com.c"]},
    ):
        pair.compare(
            "import",
            {"content": json.dumps({"format": "diting-backup", "version": 2, "data": content_doc}), "nowMs": 1, "hasDatabase": True, "current": current},
            f"mixed {content_doc}",
        )

    # Raw bytes edge cases at the FFI boundary.
    for raw in (b"", b"null", b"{}", b"[]", b"not json", b'{"nowMs":1,"groups":["excluded"],"fields":{"excluded":{"packages":["com.a"]}}}'):
        pair.compare_raw("export", raw, f"export raw {raw!r}")
        pair.compare_raw("import", raw, f"import raw {raw!r}")


def main() -> int:
    failures: list[str] = []
    total = 0

    schedule = load_pair("diting_schedule_core", "diting_schedule_core", ["call"])
    schedule_cases(schedule, prefix_ops=True)
    total += schedule.total
    failures.extend(schedule.failures)

    subscription = load_pair("diting_subscription_core", "diting_subscription_core", ["call"])
    subscription_cases(subscription)
    total += subscription.total
    failures.extend(subscription.failures)

    backup = load_pair("diting_backup_core", "diting_backup_core", ["export", "import"])
    backup_cases(backup)
    total += backup.total
    failures.extend(backup.failures)

    print(f"differential checks: {total - len(failures)}/{total} matched")
    if failures:
        for failure in failures[:40]:
            print(failure)
        print(f"... {len(failures)} failures total")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
