#!/usr/bin/env python3
"""Differential harness for the nine small C ABI kernels migrated in phase 2a.

The Rust reference cdylibs are built from the pre-migration workspace:

    cargo build -p diting-app-update-core -p diting-captive-core -p diting-leak-core \
        -p diting-hit-core -p diting-cleanup-core -p diting-recognition-core \
        -p diting-rule-version-core -p diting-netprofile-core -p diting-ip-quality-core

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

KERNELS = [
    "diting_app_update_core",
    "diting_captive_core",
    "diting_leak_core",
    "diting_hit_core",
    "diting_cleanup_core",
    "diting_recognition_core",
    "diting_rule_version_core",
    "diting_netprofile_core",
    "diting_ip_quality_core",
]


class Library:
    def __init__(self, path: Path, prefix: str) -> None:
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
        self.callfn = getattr(self.lib, prefix + "_call")
        self.callfn.restype = ctypes.c_void_p
        self.callfn.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.c_void_p]

    def call(self, payload: bytes | None) -> bytes | None:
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
        out = self.callfn(inp, len(data), out_len)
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
    def __init__(self, name: str) -> None:
        rust_path = RUST_DIR / f"{name}.dll"
        cpp_path = CPP_DIR / f"{name}.dll"
        if not rust_path.exists():
            raise SystemExit(f"missing Rust reference library: {rust_path}")
        if not cpp_path.exists():
            raise SystemExit(f"missing C++ library: {cpp_path}")
        self.name = name
        self.rust = Library(rust_path, name)
        self.cpp = Library(cpp_path, name)
        if self.rust.abi_version != self.cpp.abi_version:
            raise SystemExit(
                f"ABI mismatch for {name}: {self.rust.abi_version} vs {self.cpp.abi_version}"
            )
        self.failures: list[str] = []
        self.total = 0

    def compare_request(self, request: object, label: str = "") -> None:
        payload = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.compare_raw(payload, label or repr(request)[:120])

    def compare_raw(self, payload: bytes | None, label: str = "") -> None:
        self.total += 1
        rust = self.rust.call(payload)
        cpp = self.cpp.call(payload)
        if rust == cpp:
            return
        self.failures.append(
            f"[{self.name}] {label}\n  rust: {self._text(rust)}\n  cpp : {self._text(cpp)}"
        )

    @staticmethod
    def _text(value: bytes | None) -> str:
        if value is None:
            return "<null>"
        try:
            return value[8:].decode("utf-8")[:600]
        except Exception:
            return repr(value[:200])

    def compare_recognition_parse(self, raw: str) -> None:
        request = {"op": "parse", "raw": raw}
        payload = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        self.total += 1
        rust = self.rust.call(payload)
        cpp = self.cpp.call(payload)
        if rust == cpp:
            return
        prefix = "名单配置不是合法 JSON："
        if rust and cpp and rust[:8] == cpp[:8]:
            try:
                left = json.loads(rust[8:].decode("utf-8"))
                right = json.loads(cpp[8:].decode("utf-8"))
                if (
                    left.get("ok") is False
                    and right.get("ok") is False
                    and isinstance(left.get("error"), str)
                    and isinstance(right.get("error"), str)
                    and left["error"].startswith(prefix)
                    and right["error"].startswith(prefix)
                ):
                    return
            except Exception:
                pass
        self.failures.append(
            f"[{self.name}] parse {raw!r}\n  rust: {self._text(rust)}\n  cpp : {self._text(cpp)}"
        )


def raw_edge_cases(pair: Pair) -> None:
    for payload in (
        b"",
        b"null",
        b"[]",
        b"not json",
        b"{}",
        b'{"op":"nope"}',
        b'{"op":1}',
        b'{"op":null}',
        b"   ",
        b'{"op":"nope","extra":[1,2,3]}',
    ):
        pair.compare_raw(payload)


def app_update_cases(pair: Pair) -> None:
    versions = [
        ("1.4.10", "1.4.9"),
        ("1.4.9", "1.4.10"),
        ("1.5", "1.4.4"),
        ("1.4.4.1", "1.4.4"),
        ("1.4", "1.4.0"),
        ("latest", "1.4.4"),
        ("1.4.x", "1.4.4"),
        ("", "1.4.4"),
        ("v1.4.5", "1.4.4"),
        ("1.4.5-beta", "1.4.4"),
        ("+1.1", "1.0"),
        ("-1.0", "-1.1"),
        ("  v1.2  ", "1.1"),
        ("\u30001.2\u00a0", "1.1"),
        ("1..2", "1.0"),
        ("1.", "1.0"),
        ("1.4.4-rc1", "1.4.4"),
        ("01.002", "1.1"),
        ("9223372036854775807", "1"),
        ("9223372036854775808", "1"),
        ("-9223372036854775808", "1"),
        ("1.2.3.4.5", "1.2.3.4"),
        ("1.2.3.4", "1.2.3.4.0"),
    ]
    for remote, current in versions:
        pair.compare_request(
            {"op": "isNewerVersion", "remote": remote, "current": current},
            f"version {remote!r} vs {current!r}",
        )
    pair.compare_request({"op": "isNewerVersion", "remote": 1, "current": "1"})
    pair.compare_request({"op": "isNewerVersion", "remote": "1"})
    payloads = [
        '{"tag_name":"v1.4.5","body":"- fix","assets":[{"name":"DITING-arm64-v8a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"  ","browser_download_url":" https://x/u.apk "}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"universal.apk","browser_download_url":"https://x/u.apk"},{"name":"arm64-v8a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"notes.txt","browser_download_url":"https://x/n.txt"},{"name":"universal.APK","browser_download_url":"https://x/u.apk"}]}',
        "not json",
        "[]",
        "null",
        '{"assets":[]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"x.zip","browser_download_url":"https://x/s.zip"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"x.apk","browser_download_url":"  "}]}',
        '{"tag_name":"v1.4.4"}',
        '{"tag_name":"v1.4.3"}',
        '{"tag_name":"\\u3000v2.0.0\\u00a0","assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":123,"assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":true,"assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":null,"assets":[]}',
        '{"tag_name":"vv2.0.0","assets":[{"name":"a.apk","browser_download_url":"https://x/a.apk"}]}',
        '{"tag_name":"v2.0.0","assets":"x"}',
        '{"tag_name":"v2.0.0","assets":[1,null,{"name":"a.apk","browser_download_url":"u"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"A_AVATAR.APK","browser_download_url":"u"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"a.apk","browser_download_url":123}]}',
        '{"tag_name":"v2.0.0","body":123,"assets":[{"name":"a.apk","browser_download_url":"u"}]}',
        '{"tag_name":"v2.0.0","body":{"a":1},"assets":[{"name":"a.apk","browser_download_url":"u"}]}',
        '{"tag_name":"v2.0.0","assets":[{"name":"a.apk","browser_download_url":"u"}],"extra":1}',
    ]
    for payload in payloads:
        pair.compare_request(
            {"op": "parseLatestRelease", "payload": payload, "currentVersion": "1.0.0"},
            f"release {payload[:60]!r}",
        )
    pair.compare_request({"op": "parseLatestRelease", "payload": 1, "currentVersion": "1.0.0"})
    pair.compare_request({"op": "parseLatestRelease", "payload": "{}"})
    for status in (403, 404, 500, 502, 600, 418, 499, 0, -1, 1000):
        for body in ("", "API rate limit exceeded", "forbidden", "RATE LIMIT"):
            pair.compare_request(
                {"op": "statusMessage", "status": status, "body": body},
                f"status {status} {body!r}",
            )
    pair.compare_request({"op": "statusMessage", "status": 403.0, "body": ""})
    pair.compare_request({"op": "statusMessage", "status": "403", "body": ""})
    pair.compare_request({"op": "statusMessage", "status": 403})
    pair.compare_request({"op": "statusMessage", "status": 403, "body": 1})
    raw_edge_cases(pair)


def captive_cases(pair: Pair) -> None:
    probes = [
        {"statusCode": 204, "bodyMatchesExpected": True},
        {"statusCode": 204},
        {"statusCode": 204, "bodyMatchesExpected": False},
        {"statusCode": 204, "bodyMatchesExpected": None},
        {"statusCode": 302, "redirectUrl": "http://wifi.portal/login"},
        {"statusCode": 511},
        {"statusCode": 300, "redirectUrl": "https://p"},
        {"statusCode": 399, "redirectUrl": "HTTP://PORTAL"},
        {"statusCode": 200, "redirectUrl": " http://p "},
        {"statusCode": 299, "redirectUrl": "http://p"},
        {"statusCode": 400, "redirectUrl": "javascript:alert(1)"},
        {"statusCode": 0},
        {"statusCode": 65536},
        {"statusCode": 65540},
        {"statusCode": 70000},
        {"statusCode": -1},
        {"statusCode": 204.0},
        {"statusCode": "204"},
        {"statusCode": None},
        {"redirectUrl": "http://portal"},
        {"redirectUrl": "https://portal.example/login"},
        {"redirectUrl": "portal.example"},
        {"redirectUrl": "javascript:alert(1)"},
        {"redirectUrl": "   "},
        {"redirectUrl": "http://a b"},
        {"redirectUrl": "http://"},
        {"redirectUrl": "https://a"},
        {"redirectUrl": "http://a\u3000b"},
        {"redirectUrl": "  http://portal  "},
        {"redirectUrl": 123},
        {"bodyMatchesExpected": 1, "statusCode": 204},
    ]
    for probe in probes:
        pair.compare_request(
            {"op": "captive.evaluate", "probe": probe}, f"probe {probe}"
        )
    for probe in probes[:8]:
        pair.compare_request(
            {"op": "captive.evaluate", **probe}, f"top-level probe {probe}"
        )
    pair.compare_request({"op": "captive.evaluate", "probe": None})
    pair.compare_request({"op": "captive.evaluate", "probe": []})
    pair.compare_request({"op": "captive.evaluate", "probe": "x"})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def leak_cases(pair: Pair) -> None:
    probes = [
        {},
        {"observedExitId": "Alt-DNS.example.", "expectedExitId": "alt-dns.example"},
        {"observedExitId": "isp-resolver", "expectedExitId": "doh.example"},
        {"observedExitId": "doh.example", "expectedExitId": "doh.example", "plaintextDnsSeen": True},
        {"usedConfiguredUpstream": False},
        {"observedExitId": "resolver", "usedConfiguredUpstream": True},
        {"observedExitId": "resolver", "usedConfiguredUpstream": False},
        {"observedExitId": "resolver", "usedConfiguredUpstream": None},
        {"observedExitId": "resolver", "usedConfiguredUpstream": "true"},
        {"observedExitId": "  DoH.Example...  ", "expectedExitId": "doh.example"},
        {"observedExitId": "\u3000a\u00a0", "expectedExitId": "A"},
        {"observedExitId": "", "expectedExitId": "a"},
        {"observedExitId": "a", "expectedExitId": ""},
        {"plaintextDnsSeen": 1},
        {"plaintextDnsSeen": "false"},
        {"observedExitId": 1, "expectedExitId": 2},
    ]
    for probe in probes:
        pair.compare_request({"op": "leak.evaluate", "probe": probe}, f"probe {probe}")
    for probe in probes[:8]:
        pair.compare_request({"op": "leak.evaluate", **probe}, f"top-level {probe}")
    pair.compare_request({"op": "leak.evaluate", "probe": None})
    pair.compare_request({"op": "leak.evaluate", "probe": []})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def hit_cases(pair: Pair) -> None:
    pair.compare_request({"op": "hit.reset"})
    steps = [
        {"op": "hit.increment", "ruleId": 5},
        {"op": "hit.increment", "ruleId": 5, "listId": 2},
        {"op": "hit.increment", "ruleId": 1, "listId": 9},
        {"op": "hit.increment", "ruleId": 1, "listId": 9, "count": 3},
        {"op": "hit.snapshot"},
        {"op": "hit.total"},
        {"op": "hit.increment", "ruleId": 7, "listId": 0},
        {"op": "hit.increment", "ruleId": 7, "listId": None},
        {"op": "hit.increment", "ruleId": 9, "count": 0},
        {"op": "hit.increment", "ruleId": 9, "count": -5},
        {"op": "hit.increment", "ruleId": 9, "count": 1.5},
        {"op": "hit.increment", "ruleId": 9, "count": 9223372036854775808},
        {"op": "hit.increment", "ruleId": -3, "listId": -4, "count": 2},
        {"op": "hit.snapshot"},
        {"op": "hit.total"},
        {"op": "hit.increment"},
        {"op": "hit.increment", "ruleId": 1.5},
        {"op": "hit.increment", "ruleId": "1"},
        {"op": "hit.increment", "ruleId": 9223372036854775808},
        {"op": "hit.increment", "ruleId": 2, "listId": 1.5},
        {"op": "hit.increment", "ruleId": 2, "listId": "1"},
        {"op": "hit.snapshot"},
        {"op": "hit.reset"},
        {"op": "hit.snapshot"},
        {"op": "hit.total"},
    ]
    for step in steps:
        pair.compare_request(step)
    raw_edge_cases(pair)
    pair.compare_request({"op": "hit.reset"})


def cleanup_cases(pair: Pair) -> None:
    pair.compare_request({"op": "plan"})
    pair.compare_request({"op": "plan", "extra": 1})
    pair.compare_request({"op": "nope"})
    pair.compare_request({})
    raw_edge_cases(pair)


def recognition_cases(pair: Pair) -> None:
    pair.compare_request({"op": "plan"})
    for size in (0, 1, -1, 1048576, 1048577, 9223372036854775807, 1.5, "1", None):
        pair.compare_request({"op": "avatarAccepted", "size": size})
    pair.compare_request({"op": "avatarAccepted"})
    valid_docs = [
        '{"version":2,"sponsors":[{"name":" a ","avatarFileName":" a_avatar.jpg "},{"name":"b"}]}',
        '{"version":7,"sponsors":[{"name":"healer","frame":" rainbow "}]}',
        '{"version":3,"sponsors":[{"name":"healer","count":4}]}',
        '{"version":1,"sponsors":[]}',
        '{"version":0,"sponsors":[{"name":"a","count":1},{"name":"b","count":9999}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":null,"frame":null,"count":null}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"","frame":"   ","count":2}]}',
        '{"version":1,"sponsors":[{"name":"\\u3000a\\u00a0"}]}',
        '{"version":-1,"sponsors":[{"name":"a"}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"a_1_avatar.jpg"}]}',
    ]
    invalid_docs = [
        '{"version":1,"sponsors":[{"name":"a","count":0}]}',
        '{"version":1,"sponsors":[{"name":"a","count":-1}]}',
        '{"version":1,"sponsors":[{"name":"a","count":1.5}]}',
        '{"version":1,"sponsors":[{"name":"a","count":"2"}]}',
        '{"version":1,"sponsors":[{"name":"a","count":10000}]}',
        '{"version":1,"sponsors":[{"name":"a","count":true}]}',
        '{"version":1,"sponsors":[{"name":"a","frame":"Rouge"}]}',
        '{"version":1,"sponsors":[{"name":"a","frame":1}]}',
        '{"version":1,"sponsors":[{}]}',
        '{"version":1,"sponsors":[{"name":"  "}]}',
        '{"version":1,"sponsors":[{"name":"a"},{"name":" a "}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":1}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"A.png"}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"A_avatar.jpg"}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"_avatar.jpg"}]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"a_avatar.jpg"},{"name":"b","avatarFileName":" x_avatar.jpg "}]}',
        '{"version":1,"sponsors":[{"name":"a"},1]}',
        '{"version":1,"sponsors":[{"name":"a","avatarFileName":"a_avatar.jpg.tmp"}]}',
        '{"sponsors":[]}',
        '{"version":"1","sponsors":[]}',
        '{"version":1.0,"sponsors":[]}',
        '{"version":1,"sponsors":{}}',
        '{"version":1,"sponsors":null}',
        "[]",
        "null",
        "1",
        '"x"',
    ]
    for doc in valid_docs + invalid_docs:
        pair.compare_request({"op": "parse", "raw": doc}, f"parse {doc[:70]!r}")
    for raw in [
        "not json",
        "",
        "{bad",
        '{"version":1,"sponsors":[]} trailing',
        "   ",
        "{",
        '{"version":1,"sponsors":[]',
        '{"version":1,"sponsors":[{"name":"a",}]}',
        "tru",
    ]:
        pair.compare_recognition_parse(raw)
    pair.compare_request({"op": "parse", "raw": 1})
    pair.compare_request({"op": "parse"})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def rule_version_cases(pair: Pair) -> None:
    diff_cases = [
        ([], []),
        (["a", "b", "c"], ["b", "c", "d"]),
        (["a", "a", " "], ["a", "b", "b"]),
        (["  a  ", "\u3000b\u00a0"], ["a", "c"]),
        (["a", 1, None], ["a", "b"]),
        (["a"], "x"),
        (["a"], None),
        (None, ["a"]),
    ]
    for old, new in diff_cases:
        pair.compare_request(
            {"op": "ruleversion.diff", "old": old, "new": new},
            f"diff {old!r} {new!r}",
        )
    pair.compare_request(
        {
            "op": "ruleversion.diff",
            "old": [f"old{i}" for i in range(300)],
            "new": [f"new{i}" for i in range(400)],
        },
        "diff samples",
    )
    pair.compare_request(
        {
            "op": "ruleversion.diff",
            "old": ["a"] * 250,
            "new": ["b"] * 250,
        },
        "diff duplicates",
    )
    record_cases = [
        {"versions": [], "hash": "h1", "ruleCount": 5, "createdAt": 100},
        {"versions": [{"hash": "h1", "ruleCount": 5, "createdAt": 100}], "hash": "h2", "ruleCount": 6, "createdAt": 200, "max": 5},
        {"versions": [{"hash": "h2", "ruleCount": 20, "createdAt": 200}], "hash": "h2", "ruleCount": 999, "createdAt": 999},
        {"versions": [{"hash": "h1", "ruleCount": 1, "createdAt": 1}, {"hash": "h2", "ruleCount": 2, "createdAt": 2}], "hash": "h1", "ruleCount": 1, "createdAt": 3},
        {"versions": [{"hash": "h1"}, {"ruleCount": 2}, {"hash": 3}, 1, {"hash": "h2", "ruleCount": 1.5, "createdAt": "x"}], "hash": "h3"},
        {"versions": [{"hash": "a"}, {"hash": "b"}, {"hash": "c"}], "hash": "d", "max": 0},
        {"versions": [{"hash": "a"}, {"hash": "b"}, {"hash": "c"}], "hash": "d", "max": 1},
        {"versions": [{"hash": "a"}, {"hash": "b"}, {"hash": "c"}], "hash": "d", "max": 2},
        {"versions": [{"hash": "a"}, {"hash": "b"}], "hash": "c", "max": 50},
        {"versions": [{"hash": "a"}, {"hash": "b"}], "hash": "c", "max": 51},
        {"versions": [{"hash": "a"}, {"hash": "b"}], "hash": "c", "max": 100},
        {"versions": [{"hash": "a"}], "hash": "b", "max": -1},
        {"versions": [{"hash": "a"}], "hash": "b", "max": 1.5},
        {"versions": [{"hash": "a"}], "hash": "b", "max": "5"},
        {"versions": [{"hash": "a"}], "hash": "b", "max": None},
        {"versions": "x", "hash": "b"},
        {"versions": [{"hash": "a"}], "hash": 1},
        {"versions": [{"hash": "a"}]},
        {"hash": "h", "ruleCount": 1.5, "createdAt": "x"},
    ]
    for request in record_cases:
        pair.compare_request({"op": "ruleversion.record", **request})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def netprofile_cases(pair: Pair) -> None:
    base_ctx = {"type": "wifi", "metered": False, "roaming": False, "validated": True,
                "ssid": "Office-Guest", "bssid": "AA:BB"}
    profiles = [
        {"id": "home", "name": "家", "priority": 100, "networkMatch": {"types": ["wifi"], "ssid": "Office*"}, "upstreamSet": "home-up", "ruleGroupStates": ["ads"], "featureToggles": {"blocking": True}},
        {"id": "cell", "priority": 10, "networkMatch": {"types": ["cellular"]}, "upstreamSet": "cell-up"},
        {"id": "low", "priority": 1, "networkMatch": {"types": ["WIFI"]}, "upstreamSet": "low-up"},
        {"id": "tie", "priority": 1, "networkMatch": {"types": ["wifi"]}, "upstreamSet": "tie-up"},
        {"id": "off", "priority": 999, "enabled": False, "networkMatch": {"types": ["wifi"]}, "upstreamSet": "off-up"},
        {"id": "fb", "priority": 0, "networkMatch": {"types": ["cellular"]}, "upstreamSet": "fb-up"},
    ]
    requests = [
        {"networkCtx": base_ctx, "profiles": profiles},
        {"networkCtx": {"type": "cellular"}, "profiles": profiles},
        {"networkCtx": {"type": "cellular"}, "profiles": profiles, "fallbackId": "fb"},
        {"networkCtx": {"type": "ethernet"}, "profiles": profiles, "fallbackId": "fb"},
        {"networkCtx": {"type": "ethernet"}, "profiles": profiles, "fallbackId": "off"},
        {"networkCtx": {"type": "ethernet"}, "profiles": profiles, "fallbackId": ""},
        {"networkCtx": base_ctx, "profiles": profiles, "fallbackId": 1},
        {"networkCtx": {"type": "wifi", "metered": True}, "profiles": profiles},
        {"networkCtx": {"type": "wifi", "metered": "yes"}, "profiles": profiles},
        {"networkCtx": {"type": "wifi", "ssid": "Home"}, "profiles": profiles},
        {"networkCtx": {"type": "wifi", "ssid": "Office-Guest"}, "profiles": [
            {"id": "a", "networkMatch": {"ssid": " office "}, "upstreamSet": "u"},
            {"id": "b", "networkMatch": {"ssid": "office*"}, "upstreamSet": "u"},
            {"id": "c", "networkMatch": {"ssid": "*Guest"}, "upstreamSet": "u"},
            {"id": "d", "networkMatch": {"ssid": "*ffi*"}, "upstreamSet": "u"},
            {"id": "e", "networkMatch": {"ssid": "**"}, "upstreamSet": "u"},
            {"id": "f", "networkMatch": {"ssid": "   "}, "upstreamSet": "u"},
            {"id": "g", "networkMatch": {"ssid": ""}, "upstreamSet": "u"},
            {"id": "h", "networkMatch": {"ssid": "*Office"}, "upstreamSet": "u"},
            {"id": "i", "networkMatch": {"ssid": "office-gu*"}, "upstreamSet": "u"},
        ]},
        {"networkCtx": {"type": "wifi", "ssid": "Office-Guest", "bssid": "AA:BB"}, "profiles": [
            {"id": "a", "networkMatch": {"bssid": "aa:bb"}, "upstreamSet": "u"},
            {"id": "b", "networkMatch": {"bssid": "AA:*"}, "upstreamSet": "u"},
            {"id": "c", "networkMatch": {"bssid": "*BB"}, "upstreamSet": "u"},
        ]},
        {"networkCtx": {"type": "wifi", "ssid": "Office-Guest", "roaming": True, "validated": False}, "profiles": [
            {"id": "a", "networkMatch": {"roaming": False}, "upstreamSet": "u"},
            {"id": "b", "networkMatch": {"roaming": True, "validated": False}, "upstreamSet": "u"},
        ]},
        {"networkCtx": {"type": "wifi"}, "profiles": [
            {"id": "", "priority": 1},
            {"name": "no id"},
            {"id": "fb", "name": "", "enabled": "yes", "priority": "high", "networkMatch": {"types": ["cellular"]}, "featureToggles": []},
            {"id": "second", "enabled": False, "networkMatch": {"types": ["wifi"]}},
        ], "fallbackId": "fb"},
        {"networkCtx": {"type": "wifi"}, "profiles": [
            {"id": "x", "networkMatch": {"types": "wifi"}, "ruleGroupStates": "ads", "featureToggles": None},
        ]},
        {"networkCtx": {"type": "wifi"}, "profiles": [
            {"id": "x", "networkMatch": {"types": ["wifi", 1, "WIFI"]}, "ruleGroupStates": ["a", 1, "b"], "featureToggles": {"z": 1, "a": [2]}},
        ]},
        {"networkCtx": None, "profiles": profiles},
        {"profiles": profiles},
        {"networkCtx": {"type": "wifi"}, "profiles": {}},
        {"networkCtx": {"type": "wifi"}, "profiles": [1, None, "x"]},
        {"networkCtx": {"type": "wifi"}, "profiles": []},
    ]
    for request in requests:
        pair.compare_request({"op": "netprofile.resolve", **request})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def ip_quality_cases(pair: Pair) -> None:
    probe_bodies = [
        " 9.9.9.9\n",
        '{"ip":"2001:4860:4860::8888"}',
        '{ "ip" : " 1.2.3.4 " }',
        "<html><body>captive portal</body></html>",
        "rate limited",
        '{"address":"1.2.3.4"}',
        '{"ip":1234}',
        '{"ip":"not-an-ip"}',
        "{}",
        "",
        "1234567890123456789012345678901234567890123456",
        '{"ip":"1.2.3.4"} trailing',
        "1.2.3.4",
        "::1",
        "2001:db8::",
        "localhost",
        "[::1]",
        "1.2.3.4 ",
        "{\"ip\":\"\\u30001.2.3.4\\u00a0\"}",
        "ABCDEF",
    ]
    for body in probe_bodies:
        pair.compare_request({"op": "parseProbe", "body": body}, f"probe {body!r}")
    pair.compare_request({"op": "parseProbe", "body": 1})
    pair.compare_request({"op": "parseProbe"})

    source_bodies = [
        ("ipApi", 200, '{"status":"success","as":"AS15169 Google LLC","isp":"Google"}'),
        ("ipApi", 200, '{"status":"success","as":"AS15169 Google LLC","isp":"Google","org":"Org"}'),
        ("ipApi", 200, '{"status":"success","as":"AS15169 Google LLC","isp":"","org":"Org"}'),
        ("ipApi", 200, '{"status":"success","as":"AS15169 Google LLC","isp":null,"org":"Org"}'),
        ("ipApi", 200, '{"status":"success","as":"AS15169 Google LLC","isp":123,"org":true}'),
        ("ipApi", 200, '{"status":"success","as":123,"isp":true,"org":{"a":1},"message":false}'),
        ("ipApi", 200, '{"status":"success"}'),
        ("ipApi", 200, '{"status":"fail"}'),
        ("ipApi", 200, '{"status":"fail","message":"bad"}'),
        ("ipApi", 200, '{"status":"fail","message":123}'),
        ("ipApi", 200, '{"status":"fail","message":null}'),
        ("ipApi", 200, '{"status":"fail","message":{"a":1}}'),
        ("ipApi", 200, "[]"),
        ("ipApi", 200, "null"),
        ("ipApi", 200, "not json"),
        ("ipApi", 200, "<html>"),
        ("ipApi", 500, "oops"),
        ("ipApi", -1, ""),
        ("ipApi", 429, "irrelevant"),
        ("ipApi", 404, "{}"),
        ("ipWhoIs", 200, '{"success":true,"connection":{"asn":15169,"isp":"Google LLC","domain":"google.com"}}'),
        ("ipWhoIs", 200, '{"success":true,"connection":{"asn":"15169","isp":"Google LLC","org":"Org"}}'),
        ("ipWhoIs", 200, '{"success":true,"connection":{"asn":"","isp":"Google LLC"}}'),
        ("ipWhoIs", 200, '{"success":true,"connection":{"asn":null,"isp":null,"org":null,"domain":null}}'),
        ("ipWhoIs", 200, '{"success":true,"connection":"x"}'),
        ("ipWhoIs", 200, '{"success":true}'),
        ("ipWhoIs", 200, '{"success":false,"message":"bad ip"}'),
        ("ipWhoIs", 200, '{"success":false,"message":null}'),
        ("ipWhoIs", 200, '{"success":"false","message":"bad ip"}'),
        ("ipWhoIs", 200, '{"success":null}'),
        ("ipInfo", 200, '{"error":{"message":"rate limited"}}'),
        ("ipInfo", 200, '{"error":{}}'),
        ("ipInfo", 200, '{"error":{"message":123}}'),
        ("ipInfo", 200, '{"error":"boom"}'),
        ("ipInfo", 200, '{"error":123}'),
        ("ipInfo", 200, '{"error":[]}'),
        ("ipInfo", 200, '{"error":null,"org":"AS15169 Google LLC"}'),
        ("ipInfo", 200, '{"org":"AS15169 Google LLC"}'),
        ("ipInfo", 200, '{"org":"AS15169"}'),
        ("ipInfo", 200, '{"org":"  Google  "}'),
        ("ipInfo", 200, '{"org":"ASX Google"}'),
        ("ipInfo", 200, '{"org":123}'),
        ("ipInfo", 200, '{"org":null}'),
        ("ipInfo", 200, "[]"),
        ("ipInfo", 200, "not json"),
        ("ipInfo", 200, '{"success":false,"message":"x"}'),
    ]
    for source, status, body in source_bodies:
        pair.compare_request(
            {"op": "sourceResult", "source": source, "status": status, "body": body},
            f"source {source} {status} {body[:60]!r}",
        )
    for source in ("nope", "", None, 1):
        pair.compare_request(
            {"op": "sourceResult", "source": source, "status": 200, "body": ""}
        )
    pair.compare_request({"op": "sourceResult", "source": "ipApi", "status": 200.0, "body": ""})
    pair.compare_request({"op": "sourceResult", "source": "ipApi", "status": "200", "body": ""})
    pair.compare_request({"op": "sourceResult", "source": "ipApi", "status": 200, "body": 1})
    pair.compare_request({"op": "sourceResult", "source": "ipApi", "status": 200})

    def row(status: str, ip_type: str = "", organization: str = "", asn: str = "") -> dict:
        return {"status": status, "ipType": ip_type, "organization": organization, "asn": asn}

    summary_cases = [
        ("1.2.3.4", [row("hit", "hosting", "", "AS1"), row("hit", "hosting", "Google", ""), row("hit", "mobile")]),
        ("1.2.3.4", [row("hit", "mobile"), row("hit", "business")]),
        ("1.2.3.4", [row("failed", "mobile", "ignored", "AS9"), row("hit")]),
        ("1.2.3.4", [row("hit", "mobile")]),
        ("1.2.3.4", []),
        ("1.2.3.4", [None, {}, row("hit", "weird", "Org", "AS7")]),
        ("1.2.3.4", [row("hit", "hosting", "A", "AS1"), row("hit", "business", "B", "AS2")]),
        ("1.2.3.4", [{"status": "hit", "ipType": 1, "organization": 2, "asn": 3}]),
        ("1.2.3.4", [{"status": "hit", "ipType": "hosting", "organization": "A"}]),
    ]
    for ip, sources in summary_cases:
        pair.compare_request({"op": "summarize", "ip": ip, "sources": sources})
    pair.compare_request({"op": "summarize", "ip": "1.2.3.4", "sources": {}})
    pair.compare_request({"op": "summarize", "ip": 1, "sources": []})
    pair.compare_request({"op": "summarize", "ip": "1.2.3.4"})
    pair.compare_request({"op": "nope"})
    raw_edge_cases(pair)


def main() -> int:
    cases = {
        "diting_app_update_core": app_update_cases,
        "diting_captive_core": captive_cases,
        "diting_leak_core": leak_cases,
        "diting_hit_core": hit_cases,
        "diting_cleanup_core": cleanup_cases,
        "diting_recognition_core": recognition_cases,
        "diting_rule_version_core": rule_version_cases,
        "diting_netprofile_core": netprofile_cases,
        "diting_ip_quality_core": ip_quality_cases,
    }
    total = 0
    failures: list[str] = []
    for name in KERNELS:
        pair = Pair(name)
        cases[name](pair)
        total += pair.total
        failures.extend(pair.failures)
        print(f"[{name}] {pair.total - len(pair.failures)}/{pair.total} matched")
    print(f"differential checks: {total - len(failures)}/{total} matched")
    if failures:
        for failure in failures[:40]:
            print(failure)
        print(f"... {len(failures)} failures total")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
