#!/usr/bin/env python3
"""Differential harness for diting-log-core (phase 2e).

The Rust reference cdylib is built from the pre-migration workspace:

    cargo build -p diting-log-core

The C++ host library is built with:

    cmake --build cpp/build-host

Both libraries are exercised through the same JVM entry point,
com.haoze.diting.log.LogDiff, and their line-oriented output is compared
byte for byte (after canonicalizing the nondeterministic package order of
trafficTake, which the harness already normalizes on the Java side).
"""

from __future__ import annotations

import base64
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RUST_DIR = ROOT / "rust" / "target" / "debug"
CPP_DIR = ROOT / "cpp" / "build-host"
JAVA_DIR = ROOT / "cpp" / "tests" / "phase2e_diff"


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


def decode_line(line: str) -> str:
    if "=" not in line:
        return line
    label, value = line.split("=", 1)
    if value.startswith("b64:"):
        try:
            text = base64.b64decode(value[4:]).decode("utf-8", errors="backslashreplace")
            return f"{label}=b64[{text!r}]"
        except Exception:
            return line
    return line


def main() -> int:
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        raise SystemExit("missing javac/java")
    rust_artifact = find_library(RUST_DIR, "diting_log_core", rust=True)
    cpp_artifact = find_library(CPP_DIR, "diting_log_core", rust=False)
    if rust_artifact is None:
        raise SystemExit(f"missing Rust reference library: {RUST_DIR}/diting_log_core.*")
    if cpp_artifact is None:
        raise SystemExit(f"missing C++ library: {CPP_DIR}/diting_log_core.*")

    with tempfile.TemporaryDirectory(prefix="diting-phase2e-") as temp:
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
        outputs: list[str] = []
        for label, artifact in (("rust", rust_artifact), ("cpp", cpp_artifact)):
            result = subprocess.run(
                [
                    java,
                    "--enable-native-access=ALL-UNNAMED",
                    "-cp",
                    str(class_dir),
                    "com.haoze.diting.log.LogDiff",
                    str(artifact),
                ],
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                check=False,
            )
            if result.returncode != 0:
                raise SystemExit(
                    f"log {label} failed (exit {result.returncode}):\n"
                    f"{result.stdout}\n{result.stderr}"
                )
            outputs.append(result.stdout)
    rust_lines = outputs[0].splitlines()
    cpp_lines = outputs[1].splitlines()
    failures: list[str] = []
    if len(rust_lines) != len(cpp_lines):
        failures.append(
            f"[log] line count mismatch: rust={len(rust_lines)} cpp={len(cpp_lines)}"
        )
    for index in range(min(len(rust_lines), len(cpp_lines))):
        if rust_lines[index] != cpp_lines[index]:
            failures.append(
                f"[log] line {index + 1}\n"
                f"  rust: {decode_line(rust_lines[index])}\n"
                f"  cpp : {decode_line(cpp_lines[index])}"
            )
    total = max(len(rust_lines), len(cpp_lines))
    if failures:
        print(f"differential phase 2e: {len(failures)}/{total} failed", file=sys.stderr)
        for failure in failures[:40]:
            print(failure, file=sys.stderr)
        if len(failures) > 40:
            print(f"... {len(failures) - 40} more", file=sys.stderr)
        return 1
    print(f"differential phase 2e: {total}/{total} identical")
    return 0


if __name__ == "__main__":
    sys.exit(main())
