#!/usr/bin/env python3
"""Differential harness for diting-notification-core and diting-event-core (phase 2c).

The Rust reference cdylibs are built from the pre-migration workspace:

    cargo build -p diting-notification-core -p diting-event-core

The C++ host libraries are built with:

    cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=OFF
    cmake --build cpp/build-host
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
JAVA_DIR = ROOT / "cpp" / "tests" / "phase2c_diff"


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
    if value == "<null>":
        return f"{label}=<null>"
    try:
        text = base64.b64decode(value).decode("utf-8", errors="backslashreplace")
    except Exception:
        text = value
    return f"{label}={text!r}"


def run_case(
    name: str,
    main: str,
    rust_artifact: Path,
    cpp_artifact: Path,
    class_dir: Path,
) -> tuple[int, list[str]]:
    java = shutil.which("java")
    if java is None:
        raise SystemExit("missing java")
    outputs: list[str] = []
    for label, artifact in (("rust", rust_artifact), ("cpp", cpp_artifact)):
        result = subprocess.run(
            [
                java,
                "--enable-native-access=ALL-UNNAMED",
                "-cp",
                str(class_dir),
                main,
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
                f"{name} {label} failed (exit {result.returncode}):\n"
                f"{result.stdout}\n{result.stderr}"
            )
        outputs.append(result.stdout)
    rust_lines = outputs[0].splitlines()
    cpp_lines = outputs[1].splitlines()
    failures: list[str] = []
    if len(rust_lines) != len(cpp_lines):
        failures.append(
            f"[{name}] line count mismatch: rust={len(rust_lines)} cpp={len(cpp_lines)}"
        )
    for index in range(min(len(rust_lines), len(cpp_lines))):
        if rust_lines[index] != cpp_lines[index]:
            failures.append(
                f"[{name}] line {index + 1}\n"
                f"  rust: {decode_line(rust_lines[index])}\n"
                f"  cpp : {decode_line(cpp_lines[index])}"
            )
    return max(len(rust_lines), len(cpp_lines)), failures


def main() -> int:
    javac = shutil.which("javac")
    if javac is None:
        raise SystemExit("missing javac")
    cases = [
        (
            "notification",
            "com.haoze.diting.platform.NotificationNative",
            "diting_notification_core",
        ),
        ("event", "com.haoze.diting.automation.EventNative", "diting_event_core"),
    ]
    artifacts = []
    for _, _, library in cases:
        rust_artifact = find_library(RUST_DIR, library, rust=True)
        cpp_artifact = find_library(CPP_DIR, library, rust=False)
        if rust_artifact is None:
            raise SystemExit(f"missing Rust reference library: {RUST_DIR}/{library}.*")
        if cpp_artifact is None:
            raise SystemExit(f"missing C++ library: {CPP_DIR}/{library}.*")
        artifacts.append((rust_artifact, cpp_artifact))

    with tempfile.TemporaryDirectory(prefix="diting-phase2c-") as temp:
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
        total = 0
        failures: list[str] = []
        for (name, main, _), (rust_artifact, cpp_artifact) in zip(cases, artifacts):
            count, case_failures = run_case(
                name, main, rust_artifact, cpp_artifact, class_dir
            )
            total += count
            failures.extend(case_failures)

    if failures:
        print(f"differential phase 2c: {len(failures)}/{total} failed", file=sys.stderr)
        for failure in failures[:40]:
            print(failure, file=sys.stderr)
        if len(failures) > 40:
            print(f"... {len(failures) - 40} more", file=sys.stderr)
        return 1
    print(f"differential phase 2c: {total}/{total} identical")
    return 0


if __name__ == "__main__":
    sys.exit(main())
