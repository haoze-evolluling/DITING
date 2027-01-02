#!/usr/bin/env python3
"""Differential harness for diting-outbound-proxy-core (phase 2f).

The Rust reference cdylib is built from the pre-migration workspace:

    cargo build -p diting-outbound-proxy-core

The C++ host library is built with:

    cmake --build cpp/build-host

Both libraries are exercised through the C ABI `DOP1` wire protocol (ctypes)
and through the five JNI methods used by OutboundProxyNative.  The JNI half
runs one JVM per library so that the identically named JNI exports never
collide in one process.
"""

from __future__ import annotations

import base64
import ctypes
import json
import random
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
JAVA_DIR = ROOT / "cpp" / "tests" / "phase2f_diff"


def find_library(directory: Path, name: str, rust: bool) -> Path | None:
    if rust:
        candidates = [
            directory / f"{name}.dll",
            directory / f"lib{name}.so",
            directory / f"lib{name}.dylib",
        ]
    else:
        candidates = [
            directory / f"{name}.dll",
            directory / f"{name}.so",
            directory / f"lib{name}.so",
            directory / f"{name}.dylib",
            directory / f"lib{name}.dylib",
        ]
    for candidate in candidates:
        if candidate.exists():
            return candidate
    return None


def encode_request(value: object) -> bytes:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf-8")


def b64_token(value: str | None) -> str:
    if value is None:
        return "null"
    return base64.b64encode(value.encode("utf-8")).decode("ascii")


def decode_utf16_token(token: str) -> str:
    if token == "null":
        return "null"
    try:
        raw = base64.b64decode(token)
        return repr(raw.decode("utf-16-be", errors="backslashreplace"))
    except Exception:
        return token


HOSTS = [
    "127.0.0.1",
    " 127.0.0.1 ",
    "127.0.0.2",
    "127.255.255.255",
    "127.1.2.3",
    "126.0.0.1",
    "0.0.0.0",
    "localhost",
    "",
    " ",
    "127.0.0.01",
    "127.0.0",
    "127.0.0.1.1",
    "127.0.0.1:7890",
    "::1",
    " ::1 ",
    "0:0:0:0:0:0:0:1",
    "0:0:0:0:0:0:0:0",
    "::ffff:127.0.0.1",
    "::FFFF:127.1.2.3",
    "0:0:0:0:0:ffff:7f00:1",
    "::ffff:126.0.0.1",
    "::ffff:127.0.0.01",
    "::127.0.0.1",
    "::",
    "::2",
    ":::",
    "1::2::3",
    "fe80::1%1",
    "1:2:3:4:5:6:7:8",
    "1:2:3:4:5:6:7",
    "::1:2:3:4:5:6:7",
    "::1:2:3:4:5:6:7:8",
    "1:2:3:4:5:6:7::",
    "1:2:3:4:5:6:7:8::",
    "1:2:3:4:5:6:1.2.3.4",
    "::1.2.3.4",
    "127.1",
    "\u3000127.0.0.1\u3000",
    "127.0.0.1\u0085",
    "127.0.0.1\u00a0",
    "127.0.0.1\u200b",
    "127.0.0.1\n",
    "\u0130127.0.0.1",
    "1:2:3:4:5:6:7:8:9",
    "1::2:3:4:5:6:7:8",
    "::1%lo",
    "::ffff:7f00:1",
]

PORTS = [
    -1,
    0,
    1,
    65535,
    65536,
    7890,
    7890.0,
    7890.5,
    "7890",
    True,
    False,
    None,
    9223372036854775807,
    -9223372036854775808,
    9223372036854775808,
    1e3,
    1.5,
]

PROTOCOLS = [
    "socks5",
    " SOCKS5 ",
    "HTTP",
    "http",
    "\thttp\n",
    "socks5h",
    "quic",
    "",
    " ",
    "SOCKS5",
    "HTTP\u0130",
    "SOCK\u212a5",
    "\uff28\uff34\uff34\uff30",
    "\u00a0http\u00a0",
    "\u3000HTTP\u3000",
    "\u0130",
    "\u03a3",
    "a\u0000b",
    "http\r\n",
]

SCOPES = [
    "all",
    "apps",
    " APPS ",
    "APPS",
    "weird",
    "",
    " ",
    "\u00a0apps\u00a0",
    "\u3000apps\u3000",
    "a\u0000pps",
    "app\u200b",
]

PACKAGES = [
    None,
    [],
    ["com.a"],
    ["com.proxy"],
    ["", "com.proxy"],
    ["com.b", "com.a", "com.b"],
    ["com.a", 1, None, True, {}, []],
    ["com.a", "com.a"],
    ["com.b", "com.proxy", "com.a", "com.a"],
    ["com.\"x\"", "com.\\y"],
    ["\u5e94\u7528", "com.a"],
    ["\u0130", "i"],
    "com.a",
    {"a": "b"},
]

CREDENTIALS = [
    ("", ""),
    ("u", "p"),
    ("u" * 255, "p" * 255),
    ("u" * 256, "p"),
    ("u", "p" * 256),
    ("\u4e2d" * 85, ""),
    ("\u4e2d" * 86, ""),
    ("", "\u4e2d" * 86),
    ("a\"b\\c\nd\te\u0001", "p\"\\"),
]

PROXY_APPS = [
    "",
    " ",
    "\t\n",
    "com.proxy",
    " com.proxy ",
    "\u00a0",
    "\u3000com.proxy\u3000",
    "com.\"proxy\"",
    "com.\\proxy",
    "\u5e94\u7528",
]

VALUE_CASES = [
    "HTTP",
    "http",
    " HTTP ",
    "\thttp\n",
    "socks5",
    "SOCKS5",
    " SOCKS5 ",
    "quic",
    "APPS",
    "apps",
    " APPS ",
    "weird",
    "",
    " ",
    "\u0130STANBUL",
    "HTTP\u0130",
    "SOCK\u212a5",
    "\u03a3",
    "\uff28\uff34\uff34\uff30",
    "\u00a0http\u00a0",
    "\u3000APPS\u3000",
    "a\u0000b",
    "\U0001f600",
]


def build_c_abi_cases() -> list[tuple[str, bytes | None]]:
    cases: list[tuple[str, bytes | None]] = []

    def add(label: str, payload: bytes | None) -> None:
        cases.append((label, payload))

    raw_cases: list[tuple[str, bytes | None]] = [
        ("raw-null", None),
        ("raw-empty", b""),
        ("raw-space", b"   "),
        ("raw-brace", b"{"),
        ("raw-null-json", b"null"),
        ("raw-array", b"[]"),
        ("raw-string", b"\"x\""),
        ("raw-number", b"123"),
        ("raw-bool", b"true"),
        ("raw-trailing", b'{"op":"normalizeProtocol","value":"HTTP"} trailing'),
        ("raw-bom", b"\xef\xbb\xbf" + encode_request({"op": "normalizeProtocol", "value": "HTTP"})),
        ("raw-utf16", encode_request({"op": "normalizeProtocol", "value": "HTTP"}).decode().encode("utf-16")),
        ("raw-invalid-utf8", b'{"op":"normalizeProtocol","value":"\xff"}'),
        ("raw-lone-surrogate", b'{"op":"normalizeProtocol","value":"\\ud800"}'),
        ("raw-surrogate-pair", b'{"op":"normalizeProtocol","value":"\\ud83d\\ude00"}'),
        ("raw-escaped-unicode", b'{"op":"normalizeProtocol","value":"\\u0048TTP"}'),
        ("raw-escaped-i", b'{"op":"normalizeProtocol","value":"HTTP\\u0130"}'),
        ("raw-duplicate-op", b'{"op":"normalizeProtocol","value":"HTTP","op":"normalizeScope"}'),
        ("raw-duplicate-value", b'{"op":"normalizeProtocol","value":"HTTP","value":"APPS"}'),
        ("raw-dup-config", b'{"op":"engineJson","config":{"proxyAppPackage":"a"},"config":{"proxyAppPackage":"b"}}'),
        ("raw-big-exponent", b'{"op":"engineJson","config":{"port":1e999}}'),
        ("raw-nan", b'{"op":"engineJson","config":{"port":NaN}}'),
        ("raw-infinity", b'{"op":"engineJson","config":{"port":Infinity}}'),
        ("raw-neg-infinity", b'{"op":"engineJson","config":{"port":-Infinity}}'),
        ("raw-leading-zero", b'{"op":"engineJson","config":{"port":01}}'),
        ("raw-trailing-comma", b'{"op":"engineJson","config":{"port":7890,}}'),
        ("raw-single-quote", b"{'op':'engineJson'}"),
        ("raw-unicode-whitespace", b' \t\r\n{"op":"normalizeScope","value":"APPS"} \n'),
        ("raw-nul-in-string", b'{"op":"normalizeProtocol","value":"a\\u0000b"}'),
        ("raw-unpaired-low", b'{"op":"normalizeProtocol","value":"\\udc00"}'),
        ("raw-empty-escaped", b'{"op":"engineJson","config":{"host":"\\u0000"}}'),
        ("raw-deep", b'{"op":"engineJson","config":{"username":"' + b"a" * 5000 + b'"}}'),
    ]
    cases.extend(raw_cases)

    for index, value in enumerate(VALUE_CASES):
        add(f"protocol-value-{index}", encode_request({"op": "normalizeProtocol", "value": value}))
        add(f"scope-value-{index}", encode_request({"op": "normalizeScope", "value": value}))
    for index, value in enumerate([None, 1, True, [], {}, "\u0130"]):
        add(f"protocol-bad-value-{index}", encode_request({"op": "normalizeProtocol", "value": value}))
        add(f"scope-bad-value-{index}", encode_request({"op": "normalizeScope", "value": value}))
    for label, request in [
        ("protocol-missing-value", {"op": "normalizeProtocol"}),
        ("scope-missing-value", {"op": "normalizeScope"}),
        ("missing-op", {}),
        ("null-op", {"op": None}),
        ("number-op", {"op": 1}),
        ("unknown-op", {"op": "nope"}),
        ("unknown-op-config", {"op": "nope", "config": {}}),
        ("validate-no-config", {"op": "validate"}),
        ("validate-null-config", {"op": "validate", "config": None}),
        ("validate-array-config", {"op": "validate", "config": []}),
        ("validate-string-config", {"op": "validate", "config": "x"}),
        ("engine-no-config", {"op": "engineJson"}),
        ("engine-null-config", {"op": "engineJson", "config": None}),
        ("targets-no-config", {"op": "effectiveTargets"}),
        ("targets-null-config", {"op": "effectiveTargets", "config": None}),
    ]:
        add(label, encode_request(request))

    base = {
        "enabled": True,
        "protocol": "socks5",
        "host": "127.0.0.1",
        "port": 7890,
        "proxyAppPackage": "com.proxy",
        "scope": "apps",
        "targetPackages": ["com.a", "com.proxy"],
    }
    configs: list[tuple[str, object]] = [
        ("defaults", {}),
        ("base", base),
        ("nonobject", []),
        ("null", None),
        ("string", "config"),
    ]
    for index, host in enumerate(HOSTS):
        configs.append((f"host-{index}", {**base, "host": host}))
    for index, port in enumerate(PORTS):
        configs.append((f"port-{index}", {**base, "port": port}))
    for index, protocol in enumerate(PROTOCOLS):
        configs.append((f"protocol-{index}", {**base, "protocol": protocol}))
    for index, scope in enumerate(SCOPES):
        configs.append((f"scope-{index}", {**base, "scope": scope}))
    for index, packages in enumerate(PACKAGES):
        configs.append((f"packages-{index}", {**base, "targetPackages": packages}))
    for index, (username, password) in enumerate(CREDENTIALS):
        configs.append((f"credentials-{index}", {**base, "username": username, "password": password}))
    for index, proxy_app in enumerate(PROXY_APPS):
        configs.append((f"proxy-app-{index}", {**base, "proxyAppPackage": proxy_app}))
    for index, enabled in enumerate([True, False, 0, 1, "true", None, [], {}]):
        configs.append((f"enabled-{index}", {**base, "enabled": enabled}))
    configs.extend(
        [
            ("wrong-types", {"enabled": "yes", "protocol": 7, "host": None, "port": "7890",
                             "username": 1, "password": [], "proxyAppPackage": {},
                             "scope": False, "targetPackages": ["com.a", 2, None, "com.b"]}),
            ("escaped-strings", {**base, "host": " 127.0.0.1 ", "username": "a\"b\\c\nd\te\u0001",
                                 "password": "p\\\"", "targetPackages": ["a\"b", "c\\d", "e\nf"]}),
            ("apps-empty", {**base, "scope": "apps", "targetPackages": []}),
            ("apps-only-proxy", {**base, "scope": "apps", "targetPackages": ["com.proxy", ""]}),
            ("apps-weird-scope", {**base, "scope": "weird", "targetPackages": []}),
            ("apps-upper", {**base, "scope": " APPS ", "targetPackages": ["com.a"]}),
            ("self-space", {**base, "proxyAppPackage": " com.proxy "}),
            ("host-ipv6", {**base, "host": "::1"}),
            ("host-mapped", {**base, "host": "::ffff:127.0.0.1"}),
            ("host-escaped", {**base, "host": "127.0.0.1\"\\"}),
            ("validate-extra", {**base, "extra": {"a": [1, 2, 3]}}),
            ("port-int-min", {**base, "port": -9223372036854775808}),
            ("port-int-max", {**base, "port": 9223372036854775807}),
            ("credentials-both-long", {**base, "username": "u" * 256, "password": "p" * 256}),
            ("credentials-unicode", {**base, "username": "\u4e2d" * 86, "password": ""}),
            ("targets-unicode", {**base, "scope": "apps", "targetPackages": ["\u5e94\u7528", "\u5e94\u7528", "a"]}),
        ]
    )
    for label, config in configs:
        for op in ("validate", "engineJson", "effectiveTargets"):
            add(f"{op}-{label}", encode_request({"op": op, "config": config}))

    validate_extras: list[tuple[str, dict]] = []
    for index, self_package in enumerate(
        [None, "", "com.proxy", " com.proxy ", "com.other", 1, True, [], {}]
    ):
        validate_extras.append((f"self-{index}", {"selfPackage": self_package}))
    for index, installed in enumerate(
        [
            None,
            [],
            ["com.proxy"],
            ["com.other"],
            ["com.other", 1, None, True, {}, "com.proxy"],
            ["com.other", "com.proxy "],
            "com.proxy",
            {"com.proxy": True},
            [["com.proxy"]],
        ]
    ):
        validate_extras.append((f"installed-{index}", {"installedPackages": installed}))
    for label, extra in validate_extras:
        add(f"validate-extra-{label}", encode_request({"op": "validate", "config": base, **extra}))
        add(
            f"validate-extra-missing-{label}",
            encode_request({"op": "validate", "config": {**base, "proxyAppPackage": "com.gone"}, **extra}),
        )

    rng = random.Random(0x2F)
    alphabet = list("abcXYZ019 .:,-_/\\\"'\t\n\r\u00a0\u3000\u4e2d\u0130\u03a3")
    for index in range(60):
        def random_text(max_length: int = 12) -> str:
            length = rng.randint(0, max_length)
            return "".join(rng.choice(alphabet) for _ in range(length))

        config = {
            "enabled": rng.choice([True, False, "true", 0, None]),
            "protocol": rng.choice(PROTOCOLS),
            "host": rng.choice(HOSTS),
            "port": rng.choice(PORTS),
            "username": random_text(300) if index % 11 == 0 else random_text(),
            "password": random_text(),
            "proxyAppPackage": rng.choice(PROXY_APPS),
            "scope": rng.choice(SCOPES),
            "targetPackages": rng.choice(PACKAGES),
        }
        request: dict[str, object] = {"op": rng.choice(["validate", "engineJson", "effectiveTargets"]), "config": config}
        if request["op"] == "validate":
            if rng.random() < 0.5:
                request["selfPackage"] = rng.choice([None, "", "com.proxy", "com.other", 3])
            if rng.random() < 0.5:
                request["installedPackages"] = rng.choice(
                    [None, [], ["com.proxy"], ["com.other"], ["com.proxy", 1], "com.proxy"]
                )
        add(f"random-{index}", encode_request(request))
    return cases


def build_jni_cases() -> list[tuple[str, str, str | None, str | None]]:
    cases: list[tuple[str, str, str | None, str | None]] = []

    def add(label: str, method: str, first: str | None, second: str | None = None) -> None:
        cases.append((label, method, first, second))

    for index, value in enumerate(VALUE_CASES):
        add(f"protocol-{index}", "normalizeProtocol", value)
        add(f"scope-{index}", "normalizeScope", value)
    add("protocol-null", "normalizeProtocol", None)
    add("scope-null", "normalizeScope", None)
    add("protocol-nul", "normalizeProtocol", "a\u0000b")
    add("scope-nul", "normalizeScope", "a\u0000pps")

    target_values = [
        "",
        "\n",
        "\n \n\t\n",
        "a\n\na\nb",
        "a\nb\n",
        "a\r\nb\r\n",
        " a \n\t\n b",
        "\u3000\ncom.a\n\u00a0\ncom.b",
        "a\n a\nb",
        "a\na\na ",
        "com.a\ncom.a",
        "a\u0000b\nc",
        "a\rb\nc\r",
        "a\n\r\nb",
        "\u0085\n\u2028\n\u2029\n\u202f\n\u205f\n\ufeffa",
        "a\nb\nc\nd\ne\nf",
        "a\tb\nc d",
        "\"\\\n\u4e2d\u0130\u03a3",
        "line1\nline1\nline2",
        "  \n  a  \n  a  \n",
    ]
    for index, value in enumerate(target_values):
        add(f"targets-{index}", "normalizeTargets", value)
    add("targets-null", "normalizeTargets", None)

    proxy_json_cases = [
        '{"enabled":true,"scope":"apps","packages":["com.a","com.b"]}',
        '{"packages":[]}',
        '{"packages":["a"]}',
        '{"packages":[null,"a",123,true,1.5,[1,"x"],{"b":2,"a":1}]}',
        '{"packages":[9223372036854775807,9223372036854775808,18446744073709551615,-9223372036854775808]}',
        '{"packages":[1e3,1e-7,1e20,1e999,-0.0,0.0,123456789012345678901234567890]}',
        '{"packages":["\\u0000","\\u0001","\\b\\f\\n\\r\\t","\\"","\\\\","/"]}',
        '{"packages":["\\u4e2d\\u6587","\\ud83d\\ude00","\\u0130"]}',
        '{"packages":["\\ud800"]}',
        '{"packages":["\\udc00"]}',
        '{"packages":["a\\ud800b"]}',
        '{"enabled":true}',
        '{"packages":"com.a"}',
        '{"packages":null}',
        '{"packages":{}}',
        '[]',
        'null',
        'not json',
        '',
        '{',
        '{"packages":["a"],}',
        '{"packages":["a"]} trailing',
        '{"packages":["a"],"packages":["b"]}',
        '{"packages":["a"],"other":{"z":1,"a":2}}',
        '{"a":1,"packages":["x"],"b":2}',
        '{"packages":["\\u0022","\\u005c"]}',
        '{"packages":[""]}',
        '{"packages":["a","a"]}',
        '{"packages":["\u4e2d\u6587"]}',
        '{"packages":["\u0130","\u03a3"]}',
        '{"packages":[false,null,[],{}]}',
    ]
    for index, value in enumerate(proxy_json_cases):
        add(f"packages-{index}", "packages", value)
    add("packages-null", "packages", None)
    add("packages-nul", "packages", '{"packages":["a\u0000b"]}')

    uid_cases = [
        "",
        "1",
        "1,2,3",
        " 1 , +2 , 001 , -1 , -0 , 0 , 1.0 , 1_0 , ,",
        "1,1,1,2,2,3",
        "9223372036854775807",
        "9223372036854775808",
        "-9223372036854775808",
        "-9223372036854775809",
        "18446744073709551615",
        "0",
        "-1",
        "+5",
        "001",
        "1.0",
        "1e3",
        "1_000",
        "\u300012\u3000,\u00a013\u00a0",
        "1\n,2\t,3\r",
        "1, 2, 3,",
        ",1,2",
        " , , ",
        "\u0130,\u03a3",
        "10001,10002,10001,0",
        "1,2,3,4,5,6,7,8,9,10",
    ]
    for index, value in enumerate(uid_cases):
        add(f"uids-{index}", "applyUids", '{"enabled":true,"scope":"apps","packages":["com.a","com.b"]}', value)
        add(f"uids-empty-doc-{index}", "applyUids", '{"packages":[]}', value)
    for index, value in enumerate(proxy_json_cases):
        add(f"uids-doc-{index}", "applyUids", value, "1,2")
    add("uids-null-json", "applyUids", None, "1")
    add("uids-null-csv", "applyUids", '{"packages":[]}', None)
    add("uids-both-null", "applyUids", None, None)
    add("uids-nul-json", "applyUids", '{"packages":["a\u0000b"]}', "1")
    return cases


def run_jni(javac: str, java: str, artifact: Path, cases: list[tuple[str, str, str | None, str | None]]) -> str:
    with tempfile.TemporaryDirectory(prefix="diting-phase2f-") as temp:
        class_dir = Path(temp)
        sources = sorted(str(path) for path in JAVA_DIR.rglob("*.java"))
        compiled = subprocess.run(
            [javac, "-d", str(class_dir), *sources],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            check=False,
        )
        if compiled.returncode != 0:
            raise SystemExit(f"javac failed:\n{compiled.stdout}\n{compiled.stderr}")
        lines = []
        for label, method, first, second in cases:
            lines.append(f"{label}\t{method}\t{b64_token(first)}\t{b64_token(second)}")
        input_text = "\n".join(lines) + "\n"
        result = subprocess.run(
            [
                java,
                "--enable-native-access=ALL-UNNAMED",
                "-cp",
                str(class_dir),
                "com.haoze.diting.proxy.OutboundProxyDiff",
                str(artifact),
            ],
            input=input_text.encode("utf-8"),
            capture_output=True,
            check=False,
        )
        if result.returncode != 0:
            raise SystemExit(
                f"jni diff failed for {artifact} (exit {result.returncode}):\n"
                f"{result.stdout.decode('utf-8', errors='replace')}\n"
                f"{result.stderr.decode('utf-8', errors='replace')}"
            )
        return result.stdout.decode("utf-8")


class CAbiLibrary:
    def __init__(self, path: Path) -> None:
        self.path = path
        self.lib = ctypes.CDLL(str(path))
        self.lib.diting_outbound_proxy_core_abi_version.restype = ctypes.c_uint32
        self.lib.diting_outbound_proxy_core_alloc.argtypes = [ctypes.c_size_t]
        self.lib.diting_outbound_proxy_core_alloc.restype = ctypes.c_void_p
        self.lib.diting_outbound_proxy_core_free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        self.lib.diting_outbound_proxy_core_free.restype = None
        self.lib.diting_outbound_proxy_core_call.argtypes = [
            ctypes.c_void_p,
            ctypes.c_size_t,
            ctypes.POINTER(ctypes.c_size_t),
        ]
        self.lib.diting_outbound_proxy_core_call.restype = ctypes.c_void_p

    def version(self) -> int:
        return int(self.lib.diting_outbound_proxy_core_abi_version())

    def alloc_probe(self) -> tuple[bool, bool]:
        zero = self.lib.diting_outbound_proxy_core_alloc(0)
        pointer = self.lib.diting_outbound_proxy_core_alloc(16)
        if pointer is None:
            return zero is None, False
        contents = ctypes.string_at(pointer, 16)
        self.lib.diting_outbound_proxy_core_free(pointer, 16)
        self.lib.diting_outbound_proxy_core_free(None, 16)
        return zero is None, contents == b"\x00" * 16

    def call(self, payload: bytes | None) -> tuple[bytes | None, int]:
        out_len = ctypes.c_size_t(0xDEADBEEF)
        if payload is None:
            pointer = self.lib.diting_outbound_proxy_core_call(None, 0, ctypes.byref(out_len))
        elif payload:
            buffer = ctypes.create_string_buffer(payload, len(payload))
            pointer = self.lib.diting_outbound_proxy_core_call(buffer, len(payload), ctypes.byref(out_len))
        else:
            buffer = ctypes.create_string_buffer(1)
            pointer = self.lib.diting_outbound_proxy_core_call(buffer, 0, ctypes.byref(out_len))
        if pointer is None:
            return None, int(out_len.value)
        length = int(out_len.value)
        data = ctypes.string_at(pointer, length)
        self.lib.diting_outbound_proxy_core_free(pointer, length)
        return data, length

    def call_without_out_len(self, payload: bytes) -> bool:
        buffer = ctypes.create_string_buffer(payload, len(payload))
        pointer = self.lib.diting_outbound_proxy_core_call(buffer, len(payload), None)
        if pointer is not None:
            self.lib.diting_outbound_proxy_core_free(pointer, 1)
            return False
        return True


def main() -> int:
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        raise SystemExit("missing javac/java")
    rust_artifact = find_library(RUST_DIR, "diting_outbound_proxy_core", rust=True)
    cpp_artifact = find_library(CPP_DIR, "diting_outbound_proxy_core", rust=False)
    if rust_artifact is None:
        raise SystemExit(f"missing Rust reference library: {RUST_DIR}/diting_outbound_proxy_core.*")
    if cpp_artifact is None:
        raise SystemExit(f"missing C++ library: {CPP_DIR}/diting_outbound_proxy_core.*")

    failures: list[str] = []
    total = 0

    c_cases = build_c_abi_cases()
    rust_c = CAbiLibrary(rust_artifact)
    cpp_c = CAbiLibrary(cpp_artifact)
    if rust_c.version() != cpp_c.version():
        failures.append(f"[c-abi] abi_version rust={rust_c.version()} cpp={cpp_c.version()}")
    total += 1
    rust_alloc = rust_c.alloc_probe()
    cpp_alloc = cpp_c.alloc_probe()
    if rust_alloc != cpp_alloc:
        failures.append(f"[c-abi] alloc/free rust={rust_alloc} cpp={cpp_alloc}")
    total += 1
    for label, payload in c_cases:
        rust_result = rust_c.call(payload)
        cpp_result = cpp_c.call(payload)
        total += 1
        if rust_result != cpp_result:
            failures.append(
                f"[c-abi] {label}\n"
                f"  rust: len={rust_result[1]} {rust_result[0]!r}\n"
                f"  cpp : len={cpp_result[1]} {cpp_result[0]!r}"
            )
            continue
        data = rust_result[0]
        if data is not None and (len(data) < 8 or data[:4] != b"DOP1" or data[4:8] != b"\x01\x00\x00\x00"):
            failures.append(f"[c-abi] {label} invalid header {data[:8]!r}")
    probe_payload = encode_request({"op": "normalizeProtocol", "value": "HTTP"})
    rust_null_out = rust_c.call_without_out_len(probe_payload)
    cpp_null_out = cpp_c.call_without_out_len(probe_payload)
    total += 1
    if rust_null_out != cpp_null_out:
        failures.append(f"[c-abi] null out_len rust={rust_null_out} cpp={cpp_null_out}")

    jni_cases = build_jni_cases()
    rust_jni = run_jni(javac, java, rust_artifact, jni_cases)
    cpp_jni = run_jni(javac, java, cpp_artifact, jni_cases)
    rust_lines = rust_jni.splitlines()
    cpp_lines = cpp_jni.splitlines()
    if len(rust_lines) != len(cpp_lines):
        failures.append(f"[jni] line count rust={len(rust_lines)} cpp={len(cpp_lines)}")
    for index in range(max(len(rust_lines), len(cpp_lines))):
        total += 1
        rust_line = rust_lines[index] if index < len(rust_lines) else "<missing>"
        cpp_line = cpp_lines[index] if index < len(cpp_lines) else "<missing>"
        if rust_line != cpp_line:
            rust_label, _, rust_value = rust_line.partition("\t")
            cpp_label, _, cpp_value = cpp_line.partition("\t")
            failures.append(
                f"[jni] line {index + 1} ({rust_label})\n"
                f"  rust: {decode_utf16_token(rust_value)}\n"
                f"  cpp : {decode_utf16_token(cpp_value)}"
            )

    if failures:
        print(f"differential phase 2f: {len(failures)}/{total} failed", file=sys.stderr)
        for failure in failures[:60]:
            print(failure, file=sys.stderr)
        if len(failures) > 60:
            print(f"... {len(failures) - 60} more", file=sys.stderr)
        return 1
    print(
        f"differential phase 2f: {total}/{total} identical "
        f"({len(c_cases) + 3} C ABI, {len(rust_lines)} JNI)"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
