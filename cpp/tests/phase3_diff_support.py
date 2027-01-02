#!/usr/bin/env python3
"""Shared helpers for the phase 3 rule-kernel differential harness."""

from __future__ import annotations

import base64
import struct
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
JAVA_DIR = Path(__file__).resolve().parent / "phase3_diff"
FIXTURE_DIR = ROOT / "cpp" / "tests" / "fixtures" / "rule_core"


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
    return next((path for path in candidates if path.exists()), None)


class Differential:
    def __init__(self) -> None:
        self.total = 0
        self.failures: list[str] = []

    def check(self, label: str, left: object, right: object) -> None:
        self.total += 1
        if left == right:
            return
        if isinstance(left, bytes) and isinstance(right, bytes):
            index = next(
                (i for i, (a, b) in enumerate(zip(left, right)) if a != b),
                min(len(left), len(right)),
            )
            self.failures.append(
                f"{label}: bytes differ at {index}\n"
                f"  rust: {left[max(0, index - 24):index + 80]!r}\n"
                f"  cpp : {right[max(0, index - 24):index + 80]!r}"
            )
            return
        self.failures.append(
            f"{label}\n  rust: {str(left)[:700]}\n  cpp : {str(right)[:700]}"
        )


def compile_java(class_dir: Path) -> None:
    class_dir.mkdir(parents=True, exist_ok=True)
    sources = sorted(str(path) for path in JAVA_DIR.rglob("*.java"))
    compiled = subprocess.run(
        ["javac", "-d", str(class_dir), *sources],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=False,
    )
    if compiled.returncode != 0:
        raise SystemExit(f"javac failed:\n{compiled.stdout}\n{compiled.stderr}")


def run_java_lines(
    class_dir: Path, artifact: Path, lines: list[str], cwd: Path | None = None
) -> list[str]:
    result = subprocess.run(
        [
            "java",
            "--enable-native-access=ALL-UNNAMED",
            "-cp",
            str(class_dir),
            "com.haoze.diting.phase3.Phase3Diff",
            str(artifact),
        ],
        input=("\n".join(lines) + "\n").encode("utf-8"),
        capture_output=True,
        check=False,
        cwd=None if cwd is None else str(cwd),
    )
    if result.returncode != 0:
        raise SystemExit(
            f"Phase3Diff failed for {artifact}:\n"
            f"{result.stdout.decode('utf-8', 'replace')}\n"
            f"{result.stderr.decode('utf-8', 'replace')}"
        )
    return result.stdout.decode("utf-8", "replace").splitlines()


def run_java_cases(
    class_dir: Path, artifact: Path, cases: list[tuple[str, str, list[str]]]
) -> list[str]:
    lines = [f"{label}\t{method}\t" + "\t".join(tokens) for label, method, tokens in cases]
    return run_java_lines(class_dir, artifact, lines)


def b64(data: bytes) -> str:
    return base64.b64encode(data).decode("ascii")


def tok_bytes(data: bytes | None) -> str:
    return "null" if data is None else b64(data)


def be_u8(value: int) -> bytes:
    return bytes([value & 0xFF])


def be_u32(value: int) -> bytes:
    return struct.pack(">I", value & 0xFFFFFFFF)


def be_i64(value: int) -> bytes:
    return struct.pack(">q", value)


def be_str(value: str | bytes) -> bytes:
    raw = value.encode("utf-8") if isinstance(value, str) else value
    return be_u32(len(raw)) + raw


def be_opt(value: str | bytes | None) -> bytes:
    return be_u32(0xFFFFFFFF) if value is None else be_str(value)


def le_u32(value: int) -> bytes:
    return struct.pack("<I", value & 0xFFFFFFFF)


def le_text(value: str | bytes) -> bytes:
    raw = value.encode("utf-8") if isinstance(value, str) else value
    return le_u32(len(raw)) + raw


def le_opt(value: str | bytes | None) -> bytes:
    return le_u32(0xFFFFFFFF) if value is None else le_text(value)


def pack_dtri(rules: list[dict]) -> bytes:
    out = bytearray(be_u32(len(rules)))
    for rule in rules:
        out += be_str(rule["pattern"]) + be_str(rule["source"]) + be_u8(rule.get("flags", 0))
        out += (
            be_opt(rule.get("app_scope"))
            + be_opt(rule.get("denyallow"))
            + be_opt(rule.get("dns_type"))
        )
    return bytes(out)


def pack_snapshot(
    flags: int,
    paths: list[str | bytes | None],
    allowlist: list[tuple[str | bytes, list[str | bytes]]],
    rows_lists: list[list[dict]],
    version: int = 1,
) -> bytes:
    out = bytearray([version, flags])
    for path in paths:
        out += le_opt(path)
    out += le_u32(len(allowlist))
    for package, domains in allowlist:
        out += le_text(package) + le_u32(len(domains))
        for domain in domains:
            out += le_text(domain)
    for rows in rows_lists:
        out += le_u32(len(rows))
        for row in rows:
            out += le_text(row["pattern"]) + le_text(row["source"]) + be_u8(row.get("flags", 0))
            out += (
                le_opt(row.get("app_scope"))
                + le_opt(row.get("denyallow"))
                + le_opt(row.get("dns_type"))
            )
    return bytes(out)


def pack_validate(header: bytes, length: int) -> bytes:
    return be_str(header) + be_i64(length)


def pack_trie(directory_ok: int, entries: list[tuple[str | bytes, int, int]]) -> bytes:
    out = bytearray(be_u8(directory_ok) + be_u32(len(entries)))
    for path, exists, length in entries:
        out += be_str(path) + be_u8(exists) + be_i64(length)
    return bytes(out)


def pack_allowlist(packages: list[tuple[str | bytes, list[str | bytes]]]) -> bytes:
    out = bytearray(be_u32(len(packages)))
    for package, domains in packages:
        out += be_str(package) + be_u32(len(domains))
        for domain in domains:
            out += be_str(domain)
    return bytes(out)


def pack_fingerprint(parts: list[tuple[str | bytes, tuple[int, int, int] | None]]) -> bytes:
    out = bytearray(be_u32(len(parts)))
    for table, counts in parts:
        out += be_str(table)
        if counts is None:
            out += be_u8(0)
        else:
            out += be_u8(1) + be_i64(counts[0]) + be_i64(counts[1]) + be_i64(counts[2])
    return bytes(out)


def pack_rewrite(rows: list[tuple[str | bytes, str | bytes]]) -> bytes:
    out = bytearray(be_u32(len(rows)))
    for pattern, target in rows:
        out += be_str(pattern) + be_str(target)
    return bytes(out)


def temp_classes_dir() -> tempfile.TemporaryDirectory:
    return tempfile.TemporaryDirectory(prefix="diting-phase3-java-")
