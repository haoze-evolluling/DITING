#!/usr/bin/env python3
"""Verify the Rust cores end to end.

Default: formatting, clippy (warnings are errors), the Rust test suite of every remaining
workspace crate plus the locked DITING-Engine checkout, and the C++ kernel build and unit tests
(schedule, subscription, VPN config, backup, the log/notification/event JNI kernels and the
C ABI kernels migrated from Rust under `cpp/`).

    python rust/verify.py
    python rust/verify.py --android   # also cross-compile the merged native library and server launcher for arm64-v8a
    python rust/verify.py --engine    # also run the tunnel engine's own suite (DNS pipeline, transports, JNI contract)
    python rust/verify.py --smoke     # also load the log, rule-core, rule-import, outbound-proxy, probe, VPN-plan, VPN-watchdog, engine, notification and event kernels in a JVM
    python rust/verify.py --dart      # also run the Dart side of the native fast paths
    python rust/verify.py --all

The Android runtime is `libditing_native.so`: it links the engine, the UI-side kernels and the
server runtime into one library, so there is no Go side left to compare against and no `--go` step.
`--dart` runs the Dart side against the same libraries: the importer, the rules page, the AI
analysis assistant, the two DNS configuration documents, the backup plan, the subscription
URL/fetch/schedule rules and the IP quality sources, the outbound-proxy app configuration, the VPN
route/start plans and the revoke watchdog have no second implementation left, so those tests are
fixed expectations on the native output.
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
from pathlib import Path

RUST_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = RUST_DIR.parent
APP_DIR = PROJECT_ROOT / "android" / "app"
CPP_DIR = PROJECT_ROOT / "cpp"
CPP_HOST_BUILD = CPP_DIR / "build-host"


def host_cpp_library(name: str) -> Path:
    if sys.platform.startswith("win"):
        return CPP_HOST_BUILD / f"{name}.dll"
    if sys.platform == "darwin":
        return CPP_HOST_BUILD / f"lib{name}.dylib"
    return CPP_HOST_BUILD / f"lib{name}.so"


def cmake_host_configure_build(build_tests: bool = True) -> bool:
    cmake = shutil.which("cmake")
    if cmake is None:
        print("[verify] cpp: 找不到 cmake", file=sys.stderr, flush=True)
        return False
    configure = [
        cmake,
        "-S",
        str(CPP_DIR),
        "-B",
        str(CPP_HOST_BUILD),
        "-DCMAKE_BUILD_TYPE=Release",
        "-DDITING_BUILD_TESTS=" + ("ON" if build_tests else "OFF"),
    ]
    if shutil.which("ninja") is not None:
        configure.extend(["-G", "Ninja"])
    if not run("cpp-configure", configure, PROJECT_ROOT):
        return False
    return run("cpp-build", [cmake, "--build", str(CPP_HOST_BUILD)], PROJECT_ROOT)


def run(label: str, command: list[str], cwd: Path, env: dict[str, str] | None = None) -> bool:
    print(f"[verify] {label}: {' '.join(command)}", flush=True)
    result = subprocess.run(command, cwd=cwd, env=env)
    if result.returncode != 0:
        print(f"[verify] {label}: 失败 (exit {result.returncode})", file=sys.stderr, flush=True)
        return False
    return True


def diting_core_root() -> Path | None:
    result = subprocess.run(
        ["cargo", "metadata", "--format-version", "1", "--locked"],
        cwd=RUST_DIR,
        capture_output=True,
        text=True,
        encoding="utf-8",
    )
    if result.returncode != 0:
        print(
            f"[verify] core: 无法解析 DITING-Engine 检出: {result.stderr.strip()}",
            file=sys.stderr,
            flush=True,
        )
        return None
    metadata = json.loads(result.stdout)
    for package in metadata.get("packages", []):
        source = str(package.get("source") or "")
        if package.get("name") == "diting-runtime" and source.startswith(
            "git+https://github.com/haoze-evolluling/DITING-Engine"
        ):
            return Path(package["manifest_path"]).parent.parent
    return None


def smoke_case(
    name: str,
    crate: str | None,
    library: str,
    mains: list[str],
    artifact: Path | None = None,
) -> bool:
    """Build one host library, compile its JVM declarations, then run the smoke main(s).

    `cargo test` cannot see the `Java_...` symbol names, so a renamed entry point or a swapped
    argument would only fail on the device. Each `tools/*-smoke` directory declares the same
    methods as its Kotlin `*Native.kt`, in the Kotlin package, and asserts one round trip per entry.
    """
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        print("[verify] smoke: 找不到 javac/java，跳过", file=sys.stderr)
        return True
    if crate is not None and not run(f"smoke-build:{name}", ["cargo", "build", "-p", crate], RUST_DIR):
        return False
    source_dir = RUST_DIR / "tools" / f"{name}-smoke"
    out_dir = source_dir / "out"
    out_dir.mkdir(exist_ok=True)
    sources = sorted(str(path) for path in source_dir.rglob("*.java"))
    if not run(f"smoke-javac:{name}", [javac, "-d", str(out_dir), *sources], source_dir):
        return False
    if artifact is None:
        artifact = next(
            (
                candidate
                for candidate in (
                    RUST_DIR / "target" / "debug" / f"{library}.dll",
                    RUST_DIR / "target" / "debug" / f"lib{library}.so",
                    RUST_DIR / "target" / "debug" / f"lib{library}.dylib",
                )
                if candidate.exists()
            ),
            None,
        )
    if artifact is None or not artifact.exists():
        print(f"[verify] smoke: 找不到宿主 {library} 产物", file=sys.stderr)
        return False
    return all(
        run(
            f"smoke-jvm:{name}:{main}",
            [java, "--enable-native-access=ALL-UNNAMED", "-cp", str(out_dir), main, str(artifact)],
            source_dir,
        )
        for main in mains
    )


def smoke() -> bool:
    """Every JVM boundary check: log, rule-core, rule-import, outbound-proxy, probe, VPN, engine, tun spike, notification and event."""
    if not cmake_host_configure_build():
        return False
    return (
        smoke_case(
            "log",
            None,
            "diting_log_core",
            ["LogSmoke"],
            artifact=host_cpp_library("diting_log_core"),
        )
        and smoke_case(
            "rule-core",
            None,
            "diting_rule_core",
            ["RuleCoreSmoke"],
            artifact=host_cpp_library("diting_rule_core"),
        )
        and smoke_case(
            "rule-import",
            None,
            "diting_rule_import_core",
            ["RuleImportSmoke"],
            artifact=host_cpp_library("diting_rule_import_core"),
        )
        and smoke_case(
            "outbound-proxy",
            None,
            "diting_outbound_proxy_core",
            ["com.haoze.diting.proxy.OutboundProxyNative"],
            artifact=host_cpp_library("diting_outbound_proxy_core"),
        )
        and smoke_case(
            "probe",
            None,
            "diting_probe_core",
            ["com.haoze.diting.net.ProbeNative"],
            artifact=host_cpp_library("diting_probe_core"),
        )
        and smoke_case(
            "vpn-plan",
            None,
            "diting_vpn_config_core",
            ["com.haoze.diting.vpn.VpnPlanNative", "com.haoze.diting.watchdog.VpnWatchdogNative"],
            artifact=host_cpp_library("diting_vpn_config_core"),
        )
        and smoke_case("engine", "diting-engine", "diting_engine", ["EngineSmoke"])
        and smoke_case("tun-spike", "diting-tun-spike", "diting_tun_spike", ["TunSmoke"])
        and smoke_case(
            "notification",
            None,
            "diting_notification_core",
            ["com.haoze.diting.platform.NotificationNative"],
            artifact=host_cpp_library("diting_notification_core"),
        )
        and smoke_case(
            "event",
            None,
            "diting_event_core",
            ["com.haoze.diting.automation.EventNative"],
            artifact=host_cpp_library("diting_event_core"),
        )
    )


def main() -> int:
    parser = argparse.ArgumentParser(description="Rust 内核验证")
    parser.add_argument("--android", action="store_true", help="交叉编译 arm64-v8a 并拷入 jniLibs（合并原生库 + 服务器启动器）")
    parser.add_argument("--engine", action="store_true", help="跑隧道引擎的全部用例（DNS 管道、四种上游传输、JNI 契约）")
    parser.add_argument("--smoke", action="store_true", help="在 JVM 里加载日志、规则核心、规则导入、出站代理、网络探针、VPN 路由/看门狗、引擎、通知与事件内核并走一遍 JNI 入口")
    parser.add_argument("--dart", action="store_true", help="跑 Dart 侧规则解析、入库、AI 助手、DNS 配置、备份、订阅、IP 质量与出站代理配置用例")
    parser.add_argument("--all", action="store_true", help="等于 --engine --android --dart")
    args = parser.parse_args()
    if args.all:
        args.engine = args.android = args.dart = True

    steps: list[tuple] = [
        ("fmt", ["cargo", "fmt", "--all", "--check"], RUST_DIR),
        ("clippy", ["cargo", "clippy", "--all-targets", "--", "-D", "warnings"], RUST_DIR),
        ("test", ["cargo", "test"], RUST_DIR),
    ]
    cmake = shutil.which("cmake")
    if cmake is None:
        print("[verify] cpp: 找不到 cmake", file=sys.stderr, flush=True)
        return 1
    cpp_configure = [
        cmake,
        "-S",
        str(CPP_DIR),
        "-B",
        str(CPP_HOST_BUILD),
        "-DCMAKE_BUILD_TYPE=Release",
        "-DDITING_BUILD_TESTS=ON",
    ]
    if shutil.which("ninja") is not None:
        cpp_configure.extend(["-G", "Ninja"])
    cpp_test_binary = CPP_HOST_BUILD / ("diting_cpp_tests.exe" if sys.platform.startswith("win") else "diting_cpp_tests")
    steps.extend(
        [
            ("cpp-configure", cpp_configure, PROJECT_ROOT),
            ("cpp-build", [cmake, "--build", str(CPP_HOST_BUILD)], PROJECT_ROOT),
            ("cpp-test", [str(cpp_test_binary)], PROJECT_ROOT),
        ]
    )
    core_root = diting_core_root()
    if core_root is None:
        print("[verify] core: 找不到 DITING-Engine 的 Cargo 检出", file=sys.stderr)
        return 1
    steps.extend(
        [
            ("core-fmt", ["cargo", "fmt", "--all", "--check"], core_root),
            ("core-clippy", ["cargo", "clippy", "--all-targets", "--", "-D", "warnings"], core_root),
            ("core-test", ["cargo", "test", "--workspace"], core_root),
        ]
    )
    if args.engine:
        steps.append(
            ("engine", ["cargo", "test", "-p", "diting-engine", "--all-targets"], RUST_DIR)
        )
    if args.dart:
        flutter = shutil.which("flutter")
        if flutter is None:
            print("[verify] dart: 找不到 flutter，跳过", file=sys.stderr)
        else:
            dart_env = dict(os.environ)
            dart_env["DITING_DITING_BACKUP_CORE_LIB"] = str(host_cpp_library("diting_backup_core"))
            dart_env["DITING_DITING_SUBSCRIPTION_CORE_LIB"] = str(
                host_cpp_library("diting_subscription_core")
            )
            for kernel in (
                "rule_store",
                "rule_import",
                "services",
                "app_update",
                "captive",
                "leak",
                "hit",
                "cleanup",
                "recognition",
                "rule_version",
                "netprofile",
                "ip_quality",
                "log_query",
                "agent",
                "dns_config",
                "outbound_proxy",
            ):
                dart_env[f"DITING_DITING_{kernel.upper()}_CORE_LIB"] = str(
                    host_cpp_library(f"diting_{kernel}_core")
                )
            steps.append(
                ("dart-native-build", ["cargo", "build", "--workspace"], RUST_DIR)
            )
            steps.append(
                (
                    "dart",
                    [
                        flutter,
                        "test",
                        "test/data/rule_parse_test.dart",
                        "test/data/agent_test.dart",
                        "test/data/agent_render_test.dart",
                        "test/state/engine_config_test.dart",
                        "test/pages/connection_rate_limit_test.dart",
                        "test/data/server_settings_bridge_test.dart",
                        "test/app/server_mode_test.dart",
                        "test/data/backup_test.dart",
                        "test/data/backup_chunk_encoding_test.dart",
                        "test/data/rule_backup_restore_test.dart",
                        "test/data/rule_repository_test.dart",
                        "test/data/subscription_test.dart",
                        "test/data/subscription_update_test.dart",
                        "test/data/subscription_health_test.dart",
                        "test/data/subscription_update_mode_test.dart",
                        "test/data/subscription_deeplink_test.dart",
                        "test/data/subscription_size_limit_test.dart",
                        "test/data/subscription_mode_import_test.dart",
                        "test/data/subscription_http_failure_test.dart",
                        "test/data/global_mirror_test.dart",
                        "test/data/app_update_test.dart",
                        "test/data/app_update_failure_test.dart",
                        "test/data/rule_version_test.dart",
                        "test/state/net_profile_test.dart",
                        "test/state/network_diagnostics_test.dart",
                        "test/data/dashboard_data_test.dart",
                        "test/data/real_data_wiring_test.dart",
                        "test/pages/app_requests_test.dart",
                        "test/data/database_recovery_test.dart",
                        "test/data/log_query_test.dart",
                        "test/data/data_cleanup_test.dart",
                        "test/domain/recognition_members_test.dart",
                        "test/data/network_tools_test.dart",
                        "test/bridge/native_bridge_test.dart",
                    ],
                    APP_DIR,
                    dart_env,
                )
            )
    if args.android:
        steps.append(
            ("android", [sys.executable, str(RUST_DIR / "build_android.py"), "--abi", "arm64"], RUST_DIR)
        )
    if args.smoke and not smoke():
        print("[verify] smoke: 失败", file=sys.stderr)
        return 1

    failed = [
        entry[0]
        for entry in steps
        if not run(entry[0], entry[1], entry[2], entry[3] if len(entry) > 3 else None)
    ]
    if failed:
        print(f"[verify] 失败步骤: {', '.join(failed)}", file=sys.stderr)
        return 1
    print(f"[verify] 全部通过（{len(steps)} 步）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
