#!/usr/bin/env python3
"""Differential harness for the diting-services-core C ABI kernel (phase 4.0).

The Rust reference cdylib is the pre-migration `diting_kernels` library built from
the commit before this migration (or `diting_services_core.dll` built from the
pinned DITING-Engine revision). Point `DITING_SERVICES_RUST_LIB` at it, or place it
at `rust/target/debug/diting_kernels.dll`.

The C++ host library is built with:

    cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=ON
    cmake --build cpp/build-host
"""

from __future__ import annotations

import ctypes
import json
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
PREFIX = "diting_services_core"


class Library:
    def __init__(self, path: Path) -> None:
        self.lib = ctypes.CDLL(str(path))
        abi = getattr(self.lib, PREFIX + "_abi_version")
        abi.restype = ctypes.c_uint32
        abi.argtypes = []
        self.abi_version = abi()
        alloc = getattr(self.lib, PREFIX + "_alloc")
        alloc.restype = ctypes.c_void_p
        alloc.argtypes = [ctypes.c_size_t]
        free = getattr(self.lib, PREFIX + "_free")
        free.restype = None
        free.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        self.alloc = alloc
        self.free = free
        self.callfn = getattr(self.lib, PREFIX + "_call")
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


def main() -> int:
    reference = Path(os.environ.get("DITING_SERVICES_RUST_LIB", RUST_DIR / "diting_kernels.dll"))
    cpp_path = CPP_DIR / "diting_services_core.dll"
    if not reference.exists():
        raise SystemExit(f"missing Rust reference library: {reference}")
    if not cpp_path.exists():
        raise SystemExit(f"missing C++ library: {cpp_path}")
    rust = Library(reference)
    cpp = Library(cpp_path)
    if rust.abi_version != cpp.abi_version:
        raise SystemExit(f"ABI mismatch: {rust.abi_version} vs {cpp.abi_version}")

    failures: list[str] = []
    total = 0

    def compare_raw(payload: bytes | None, label: str) -> None:
        nonlocal total
        total += 1
        left = rust.call(payload)
        right = cpp.call(payload)
        if left != right:
            failures.append(f"{label}\n  rust: {left!r:.400}\n  cpp : {right!r:.400}")

    def compare_request(request: object, label: str = "") -> None:
        payload = json.dumps(request, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        compare_raw(payload, label or repr(request)[:120])

    service_ids = [
        "facebook", "instagram", "twitter", "reddit", "tiktok", "weibo",
        "youtube", "netflix", "twitch", "bilibili", "whatsapp", "telegram",
        "discord", "steam", "epicgames", "doubleclick", "googlesyndication",
    ]
    compare_request({"op": "services.catalog"})
    for service_id in service_ids:
        for kind in ("block", "allow", "ALLOW", "", "other", 7, None):
            compare_request({"op": "services.expand", "serviceIds": [service_id], "kind": kind})
    compare_request({"op": "services.expand"})
    compare_request({"op": "services.expand", "serviceIds": []})
    compare_request({"op": "services.expand", "serviceIds": service_ids, "kind": "block"})
    compare_request({"op": "services.expand", "serviceIds": service_ids, "kind": "allow"})
    compare_request({"op": "services.expand", "serviceIds": ["nope", "youtube", "nope", "youtube"]})
    compare_request({"op": "services.expand", "serviceIds": ["steam", "steam"]})
    compare_request({"op": "services.expand", "serviceIds": [1, None, True, "youtube", [], {}]})
    compare_request({"op": "services.expand", "serviceIds": "youtube"})
    compare_request({"op": "services.expand", "serviceIds": None})
    compare_request({"op": "services.expand", "serviceIds": ["YOUTUBE", " youtube", "youtube "]})
    compare_request({"op": "services.catalog", "serviceIds": ["youtube"]})
    compare_request({"op": "nope"})
    compare_request({"op": None})
    compare_request({"op": 7})
    compare_request({"serviceIds": ["youtube"]})
    compare_request({})
    compare_request([])
    compare_request("services.catalog")
    compare_request(None)

    for label, raw in [
        ("empty", b""),
        ("not-json", b"not json"),
        ("truncated", b'{"op":"services.expand"'),
        ("trailing", b'{"op":"services.catalog"}x'),
        ("bom", b"\xef\xbb\xbf{\"op\":\"services.catalog\"}"),
        ("nul", b'{"op":"services.catalog"}\x00'),
        ("invalid-utf8", b'{"op":"services.catalog","x":"\xff"}'),
    ]:
        compare_raw(raw, label)

    if failures:
        print(f"services differential: {len(failures)}/{total} failures", file=sys.stderr)
        for failure in failures[:20]:
            print(failure, file=sys.stderr)
        return 1
    print(f"services differential: {total}/{total} identical")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
