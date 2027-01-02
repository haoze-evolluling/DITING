#!/usr/bin/env python3
"""Differential harness for the phase 3 rule kernels.

Compares the Rust reference cdylibs (rule-store, rule-core, rule-import)
against the C++ host libraries through the C ABI and the Android JNI entry
points.  The C++ host libraries are built with:

    cmake --build cpp/build-host

Each JVM runs with a single library so identically named JNI exports never
collide.  The rule-import checks also compare the resulting SQLite database
state and output files.
"""

from __future__ import annotations

import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from phase3_diff_support import (
    CPP_DIR,
    RUST_DIR,
    Differential,
    compile_java,
    find_library,
)
import phase3_rule_core_diff
import phase3_rule_import_diff
import phase3_rule_store_diff


def require_library(name: str, rust: bool) -> Path:
    directory = RUST_DIR if rust else CPP_DIR
    path = find_library(directory, name, rust)
    if path is None:
        kind = "Rust reference" if rust else "C++ host"
        raise SystemExit(f"missing {kind} library {name} under {directory}")
    return path


def main() -> int:
    diff = Differential()
    rust_store = require_library("diting_rule_store_core", True)
    rust_core = require_library("diting_rule_core", True)
    rust_import = require_library("diting_rule_import_core", True)
    cpp_store = require_library("diting_rule_store_core", False)
    cpp_core = require_library("diting_rule_core", False)
    cpp_import = require_library("diting_rule_import_core", False)

    print(f"rule-store  rust={rust_store} cpp={cpp_store}")
    phase3_rule_store_diff.run(diff, rust_store, cpp_store)

    with tempfile.TemporaryDirectory(prefix="diting-phase3-classes-") as temp:
        class_dir = Path(temp)
        compile_java(class_dir)

        print(f"rule-core   rust={rust_core} cpp={cpp_core}")
        phase3_rule_core_diff.run_c_abi(diff, rust_core, cpp_core)
        phase3_rule_core_diff.run_jni(diff, class_dir, rust_core, cpp_core)

        print(f"rule-import rust={rust_import} cpp={cpp_import}")
        phase3_rule_import_diff.run_c_abi(diff, rust_import, cpp_import)
        phase3_rule_import_diff.run_jni(diff, class_dir, rust_import, cpp_import)

    for failure in diff.failures:
        print(f"FAIL {failure}")
    print(f"phase3 differential: {diff.total} checks, {len(diff.failures)} failures")
    return 1 if diff.failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
