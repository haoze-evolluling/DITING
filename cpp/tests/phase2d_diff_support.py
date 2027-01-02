"""Shared payload builders and ctypes loader for phase 2d differential."""
from __future__ import annotations

import ctypes
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
NONE_LEN = 0xFFFFFFFF
ENTRIES = ("tunnel", "server", "providers", "upstreams")


def find_library(directory: Path, name: str, rust: bool) -> Path | None:
    if rust:
        candidates = [directory / f"{name}.dll", directory / f"lib{name}.so", directory / f"lib{name}.dylib"]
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


def w_u8(value: int) -> bytes:
    return struct.pack("<B", value & 0xFF)


def w_u32(value: int) -> bytes:
    return struct.pack("<I", value & 0xFFFFFFFF)


def w_i32(value: int) -> bytes:
    return struct.pack("<i", value)


def raw_bytes(value: str | bytes) -> bytes:
    return value if isinstance(value, bytes) else value.encode("utf-8")


def w_str(value: str | bytes) -> bytes:
    data = raw_bytes(value)
    return w_u32(len(data)) + data


def w_opt(value: str | bytes | None) -> bytes:
    return w_u32(NONE_LEN) if value is None else w_str(value)


def w_strs(values: list[str] | tuple[str, ...]) -> bytes:
    return w_u32(len(values)) + b"".join(w_str(value) for value in values)


def w_providers(rows: list[tuple[str, str, str, str, str, int]]) -> bytes:
    out = w_u32(len(rows))
    for row in rows:
        out += w_str(row[0]) + w_str(row[1]) + w_str(row[2]) + w_str(row[3]) + w_str(row[4]) + w_i32(row[5])
    return out


def w_bootstrap(rows: list[tuple[str, str, str]]) -> bytes:
    out = w_u32(len(rows))
    for row in rows:
        out += w_str(row[0]) + w_str(row[1]) + w_str(row[2])
    return out


def w_upstreams(rows: list[tuple[str, str, str, str, int]]) -> bytes:
    out = w_u32(len(rows))
    for row in rows:
        out += w_str(row[0]) + w_str(row[1]) + w_str(row[2]) + w_str(row[3]) + w_i32(row[4])
    return out


def w_bootstrap_rows(rows: list[tuple[str, str, str, int]]) -> bytes:
    out = w_u32(len(rows))
    for row in rows:
        out += w_str(row[0]) + w_str(row[1]) + w_str(row[2]) + w_u8(row[3])
    return out


DEFAULT_PROVIDERS = [
    ("preset_alidns_dns", "阿里云", "DNS", "", "223.5.5.5", 53),
    ("preset_dnspod_dns", "腾讯云", "DNS", "", "119.29.29.29", 53),
    ("preset_cloudflare_doh", "Cloudflare", "DOH", "https://cloudflare-dns.com/dns-query", "", 53),
]
DEFAULT_BOOTSTRAP = [
    ("preset_alidns", "阿里云", "223.5.5.5"),
    ("preset_dnspod", "腾讯云", "119.29.29.29"),
    ("preset_volcengine", "火山", "180.184.1.1"),
]
DEFAULT_UPSTREAMS = [
    ("preset_alidns_dns", "阿里云", "DNS", "223.5.5.5", 53),
    ("preset_cloudflare_doh", "Cloudflare", "DOH", "https://cloudflare-dns.com/dns-query", 443),
]


def tunnel_payload(
    *,
    flags: int = 0x13,
    connection_flags: int = 0,
    mode: str = "single",
    selected: str = "preset_alidns_dns",
    smart: tuple[str, ...] = (),
    parallel: tuple[str, ...] = (),
    primary: tuple[str, ...] = (),
    user_providers: str | bytes | None = None,
    bootstrap_preset_ids: tuple[str, ...] = ("preset_alidns",),
    bootstrap_custom: str | bytes | None = None,
    block: str = "nxdomain",
    ttl: int = 130,
    threshold: int = 5,
    window: int = 60,
    nxdomain: int = 300,
    conn_rate: int = 50,
    conn_burst: int = 100,
    providers: list[tuple[str, str, str, str, str, int]] | None = None,
    bootstrap: list[tuple[str, str, str]] | None = None,
    trailing: bytes = b"",
) -> bytes:
    payload = w_u8(flags) + w_u8(connection_flags)
    payload += w_str(mode) + w_str(selected)
    payload += w_strs(smart) + w_strs(parallel) + w_strs(primary)
    payload += w_opt(user_providers)
    payload += w_strs(bootstrap_preset_ids) + w_opt(bootstrap_custom)
    payload += w_str(block)
    payload += w_i32(ttl) + w_i32(threshold) + w_i32(window) + w_i32(nxdomain)
    payload += w_i32(conn_rate) + w_i32(conn_burst)
    payload += w_providers(DEFAULT_PROVIDERS if providers is None else providers)
    payload += w_bootstrap(DEFAULT_BOOTSTRAP if bootstrap is None else bootstrap)
    return payload + trailing


def server_payload(
    *,
    flags: int = 0x02,
    mode: str = "single",
    selected: str = "preset_alidns_dns",
    smart: tuple[str, ...] = (),
    parallel: tuple[str, ...] = (),
    primary: tuple[str, ...] = (),
    port: int = 1053,
    cache_preset: str = "balanced",
    block: str = "nxdomain",
    threshold: int = 5,
    window: int = 60,
    nxdomain: int = 300,
    custom_upstreams: str | bytes | None = None,
    rate: int = 0,
    burst: int = 0,
    ipv4_prefix: int = 0,
    ipv6_prefix: int = 0,
    exempt: str | bytes = "",
    upstreams: list[tuple[str, str, str, str, int]] | None = None,
    trailing: bytes = b"",
) -> bytes:
    payload = w_u8(flags)
    payload += w_str(mode) + w_str(selected)
    payload += w_strs(smart) + w_strs(parallel) + w_strs(primary)
    payload += w_i32(port) + w_str(cache_preset) + w_str(block)
    payload += w_i32(threshold) + w_i32(window) + w_i32(nxdomain)
    payload += w_opt(custom_upstreams)
    payload += w_i32(rate) + w_i32(burst) + w_i32(ipv4_prefix) + w_i32(ipv6_prefix)
    payload += w_str(exempt)
    payload += w_upstreams(DEFAULT_UPSTREAMS if upstreams is None else upstreams)
    return payload + trailing


def providers_payload(op: int, body: bytes = b"") -> bytes:
    return w_u8(op) + body


def upstreams_payload(op: int, body: bytes = b"") -> bytes:
    return w_u8(op) + body


class Kernel:
    def __init__(self, path: Path) -> None:
        self.path = path
        self.lib = ctypes.CDLL(str(path))
        self.lib.diting_dns_config_core_abi_version.restype = ctypes.c_uint32
        self.lib.diting_dns_config_core_alloc.argtypes = [ctypes.c_size_t]
        self.lib.diting_dns_config_core_alloc.restype = ctypes.c_void_p
        self.lib.diting_dns_config_core_free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        self.lib.diting_dns_config_core_free.restype = None
        for entry in ENTRIES:
            fn = getattr(self.lib, f"diting_dns_config_core_{entry}")
            fn.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.POINTER(ctypes.c_size_t)]
            fn.restype = ctypes.c_void_p

    def invoke(self, entry: str, payload: bytes | None) -> tuple[bytes | None, int]:
        fn = getattr(self.lib, f"diting_dns_config_core_{entry}")
        out_len = ctypes.c_size_t(0xDEADBEEF)
        if payload is None:
            pointer = fn(None, 0, ctypes.byref(out_len))
        elif len(payload) == 0:
            dummy = ctypes.create_string_buffer(b"x", 1)
            pointer = fn(ctypes.cast(dummy, ctypes.c_void_p), 0, ctypes.byref(out_len))
        else:
            buffer = ctypes.create_string_buffer(payload, len(payload))
            pointer = fn(ctypes.cast(buffer, ctypes.c_void_p), len(payload), ctypes.byref(out_len))
        if not pointer:
            return None, out_len.value
        raw = ctypes.string_at(pointer, out_len.value)
        self.lib.diting_dns_config_core_free(ctypes.c_void_p(pointer), out_len.value)
        return raw, out_len.value


class Differential:
    def __init__(self, rust: Kernel, cpp: Kernel) -> None:
        self.rust = rust
        self.cpp = cpp
        self.total = 0
        self.failures: list[str] = []

    def compare(self, label: str, entry: str, payload: bytes | None) -> None:
        self.total += 1
        expected = self.rust.invoke(entry, payload)
        actual = self.cpp.invoke(entry, payload)
        if expected == actual:
            return
        detail = (
            f"[{label}] entry={entry} payload_len={None if payload is None else len(payload)}\n"
            f"  payload={None if payload is None else payload[:160].hex()}\n"
            f"  rust: len={len(expected[0]) if expected[0] is not None else None} out={expected[1]} "
            f"hex={None if expected[0] is None else expected[0][:160].hex()}\n"
            f"  cpp : len={len(actual[0]) if actual[0] is not None else None} out={actual[1]} "
            f"hex={None if actual[0] is None else actual[0][:160].hex()}"
        )
        if expected[0] is not None and actual[0] is not None and expected[0] != actual[0]:
            for index, (left, right) in enumerate(zip(expected[0], actual[0])):
                if left != right:
                    detail += f"\n  first diff at byte {index}: rust={left:02x} cpp={right:02x}"
                    break
        self.failures.append(detail)


def check_headers(compare: Differential, label: str, payload: bytes, entries: tuple[str, ...]) -> None:
    for entry in entries:
        compare.compare(label, entry, payload)
        compare.compare(f"{label}:null", entry, None)
        compare.compare(f"{label}:empty", entry, b"")


