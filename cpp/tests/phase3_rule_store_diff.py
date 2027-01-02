#!/usr/bin/env python3
"""Rule-store C ABI differential cases for phase 3."""

from __future__ import annotations

import ctypes
import json
from pathlib import Path

from phase3_diff_support import Differential


def setup_library(lib: ctypes.CDLL) -> ctypes.CDLL:
    lib.diting_rule_store_core_abi_version.restype = ctypes.c_uint32
    lib.diting_rule_store_core_alloc.argtypes = [ctypes.c_size_t]
    lib.diting_rule_store_core_alloc.restype = ctypes.c_void_p
    lib.diting_rule_store_core_free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
    for name in ("rows", "plan"):
        fn = getattr(lib, f"diting_rule_store_core_{name}")
        fn.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.POINTER(ctypes.c_size_t)]
        fn.restype = ctypes.c_void_p
    return lib


def call(lib: ctypes.CDLL, name: str, data: bytes) -> tuple[bytes | None, int]:
    fn = getattr(lib, f"diting_rule_store_core_{name}")
    out = ctypes.c_size_t(999)
    if data:
        buf = ctypes.create_string_buffer(data, len(data))
        pointer = fn(buf, len(data), ctypes.byref(out))
    else:
        pointer = fn(None, 0, ctypes.byref(out))
    if not pointer:
        return (None, out.value)
    raw = ctypes.string_at(pointer, out.value)
    lib.diting_rule_store_core_free(pointer, out.value)
    return (raw, out.value)


def build_cases() -> list[bytes]:
    cases: list[bytes] = []

    def req(obj: object) -> None:
        cases.append(
            json.dumps(obj, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        )

    req({"op": "tables"})
    req({"op": "predicate", "name": "loadForApp", "package": "com.a"})
    req({"op": "predicate", "name": "fullBlock", "package": "com.a"})
    req({"op": "predicate", "name": "fullBlockEnabled", "package": "com.a"})
    req({"op": "predicate", "name": "other", "package": "com.a"})
    req({"op": "targetType", "target": "1.1.1.1"})
    req({"op": "targetType", "target": "::1"})
    req({"op": "targetType", "target": "a.test"})
    req({"op": "targetType", "target": ""})
    req({"op": "targetType"})
    req({"op": "pageQuery", "kind": "block", "beforeId": 500, "limit": 800})
    req({"op": "pageQuery", "kind": "rewrite"})
    req({"op": "pageQuery", "kind": "ip", "beforeId": -5})
    req({"op": "removeSource", "source": "sub_4"})
    req({"op": "commitSource", "staging": "staging_sub_4", "source": "sub_4", "enabled": True})
    req({"op": "setSourceEnabled", "source": "sub_4", "enabled": False})
    req({
        "op": "identity", "kind": "block", "flavor": "global", "nowMs": 1000,
        "rule": {"pattern": "a.test", "important": False, "appScope": None,
                 "appInverted": False, "dnsType": None, "isRegex": False},
    })
    req({
        "op": "identity", "kind": "block", "flavor": "global", "nowMs": 1000,
        "rule": {"pattern": "a.test", "denyallow": "safe.a.test"},
    })
    req({
        "op": "identity", "kind": "allow", "flavor": "scoped", "package": "com.a",
        "nowMs": 1000, "rule": {"pattern": "a.test", "important": True},
    })
    req({
        "op": "identity", "kind": "block", "flavor": "fullBlock", "package": "com.a",
        "nowMs": 1000, "rule": {"pattern": "*"},
    })
    req({
        "op": "identity", "kind": "block", "flavor": "fullBlock", "nowMs": 1000,
        "rule": {"pattern": "*"},
    })
    req({
        "op": "identity", "kind": "rewrite", "nowMs": 1000,
        "rule": {"pattern": "a.test", "target": "1.1.1.1"},
    })
    req({
        "op": "identity", "kind": "rewrite", "nowMs": 1000,
        "rule": {"pattern": "a.test", "target": None},
    })
    req({
        "op": "identity", "kind": "ip", "package": "", "nowMs": -3,
        "rule": {"pattern": "a*", "group": "g", "appScope": "", "denyallow": "",
                 "dnsType": "", "isRegex": 1, "appInverted": 2, "important": True},
    })
    req({
        "op": "identity", "kind": "rewrite", "nowMs": 1000,
        "rule": {"pattern": "a.test", "target": "::ffff:1.2.3.4", "rawLine": ""},
    })
    req({"op": "identity"})
    req({
        "op": "import",
        "parsed": {
            "blockRules": [{"pattern": "a.test", "rawLine": "@@a.test", "important": True,
                            "appScope": "com.a", "appInverted": False, "isWildcard": False,
                            "denyallow": None, "isRegex": False, "dnsType": None}],
            "allowRules": [{"pattern": "b.test", "rawLine": "b.test"}],
            "rewriteRules": [{"pattern": "c.test", "targetType": "IPv4",
                              "targetValue": "1.1.1.1", "rawLine": "c.test 1.1.1.1"}],
            "urlBlockRules": [
                {"pattern": "https://a.test/x", "rawLine": "|https://a.test/x", "isAllow": False},
                {"pattern": "https://a.test/y", "rawLine": "|https://a.test/y",
                 "isAllow": False, "appScope": "com.a"},
            ],
            "urlAllowRules": [{"pattern": "https://b.test", "rawLine": "@@||b.test", "isAllow": True}],
            "cosmeticRules": [{"domain": "a.test", "selector": ".ad"}],
            "scriptletRules": [{"domain": "a.test", "name": "set-constant", "argsJson": "[]",
                                "rawLine": "a.test##+js(set-constant)"}],
            "removeParamRules": [{"pattern": "https://a.test/x", "param": "utm_source",
                                  "rawLine": "||a.test^$removeparam=utm_source"}],
            "ipRules": [{"cidr": "1.2.3.0/24", "rawLine": "1.2.3.0/24", "isAllow": False}],
            "duplicateCount": 2, "invalidCount": 1, "unsupportedCount": 3, "badfilteredCount": 4,
        },
        "source": "sub_4", "kind": "domain", "enabled": True, "chunkSize": 1000, "nowMs": 7000,
    })
    req({
        "op": "import",
        "parsed": {"blockRules": [{"pattern": x, "rawLine": x} for x in ["a", "b", "c"]]},
        "source": "useradd", "kind": "domain", "enabled": False, "chunkSize": 2, "nowMs": 1,
    })
    req({
        "op": "import",
        "parsed": {"blockRules": [{"pattern": "a.test"}],
                   "scriptletRules": [{"domain": "a.test", "name": "n"}],
                   "removeParamRules": [{"pattern": "p", "param": "x"}]},
        "source": "sub_4", "kind": "hosts", "enabled": True,
    })
    req({"op": "import", "parsed": {}})
    req({"op": "import", "source": "x"})
    req({"op": "nope"})
    req({
        "op": "identity",
        "rule": {"pattern": "*", "denyallow": 123, "dnsType": 5, "appScope": 7,
                 "important": "yes", "appInverted": 1.0, "isRegex": 0},
    })
    subscriptions = [
        {"id": 4, "name": "订阅A"}, {"id": -3, "name": "neg"},
        {"id": 8, "name": "eight"}, {"id": 12, "name": "twelve"},
    ]
    for source_name in [
        "sub_4", "staging_sub_12", "sub_-3", "sub_+4", "sub_08", "sub_", "sub_x",
        "sub_999999999999999999999999", "useradd", "preset",
    ]:
        req({
            "kind": "block", "subscriptions": subscriptions,
            "joined": [
                {"id": 9, "pattern": "a.test", "enabled": 1, "important": 1,
                 "groupName": "我的", "appScope": " com.a ", "sourceName": source_name,
                 "sourceEnabled": 1},
                {"id": 9, "pattern": "a.test", "enabled": 1, "important": 1,
                 "groupName": "我的", "appScope": " com.a ", "sourceName": "useradd",
                 "sourceEnabled": 0},
            ],
        })
    req({
        "kind": "rewrite", "subscriptions": [],
        "joined": [{"id": 5, "pattern": "a.test", "enabled": 1, "important": 1,
                    "appInverted": 1, "targetValue": "1.1.1.1", "sourceName": "useradd",
                    "sourceEnabled": 1}],
    })
    req({"kind": "block", "joined": [{"id": 3, "pattern": "*", "enabled": 0, "sourceName": None}]})
    req({"kind": "block", "joined": []})
    req({
        "kind": "block",
        "rules": [{"id": 20, "pattern": "b.test", "enabled": 1},
                  {"id": 10, "pattern": "a.test", "enabled": 1}],
        "sources": [{"ruleId": 10, "source": "useradd", "enabled": 0},
                    {"ruleId": 20, "source": "useradd", "enabled": 1}],
    })
    req({"kind": "block", "joined": [{"id": "9", "pattern": "x", "enabled": True},
                                     {"id": 9, "pattern": "y", "enabled": False}]})
    req({"kind": "block", "joined": [{"id": 1.5, "pattern": "x", "enabled": True}]})
    cases += [b"", b"{", b"[]", b"null", b'{"op":"targetType","target":"1.1.1.1"} trailing']
    return cases


def run(diff: Differential, rust_artifact: Path, cpp_artifact: Path) -> None:
    ref = setup_library(ctypes.CDLL(str(rust_artifact)))
    cpp = setup_library(ctypes.CDLL(str(cpp_artifact)))
    diff.check(
        "rule-store abi version",
        ref.diting_rule_store_core_abi_version(),
        cpp.diting_rule_store_core_abi_version(),
    )
    for index, data in enumerate(build_cases()):
        for name in ("plan", "rows"):
            diff.check(
                f"rule-store {name} case {index}",
                call(ref, name, data),
                call(cpp, name, data),
            )
