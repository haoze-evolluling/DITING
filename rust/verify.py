#!/usr/bin/env python3
"""Verify the Rust cores end to end.

Default: formatting, clippy (warnings are errors) and the Rust test suite of every
workspace crate plus the locked DITING-Engine checkout, including the DTRI fixtures that are
byte-compared with the Kotlin/JVM reference writer.

    python rust/verify.py
    python rust/verify.py --android   # also cross-compile the merged native library and server launcher for arm64-v8a
    python rust/verify.py --desktop   # also run the desktop service suite (pure Rust, API through service)
    python rust/verify.py --engine    # also run the tunnel engine's own suite (DNS pipeline, transports, JNI contract)
    python rust/verify.py --smoke     # also load the log, rule-index, outbound-proxy, VPN-plan, VPN-watchdog, engine and notification kernels in a JVM
    python rust/verify.py --dart      # also run the Dart side of the native fast paths
    python rust/verify.py --bench     # also time the DTRI compile, the rule search and the walk
    python rust/verify.py --all

The Android runtime is `libditing_native.so`: it links the engine, the UI-side kernels and the
server runtime into one library, so there is no Go side left to compare against and no `--go` step.
`--desktop` exercises the pure-Rust
desktop backend end to end: config/DTOs, the engine facades, the DNS data plane (including the real
DoT loopback round trip), the management HTTP/WebSocket API and the service binary. `--dart` runs
the Dart side against the same libraries: the importer, the rules page, the AI
analysis assistant, the two DNS configuration documents, the backup plan, the subscription
URL/fetch/schedule rules and the IP quality sources, the outbound-proxy app configuration, the VPN
route/start plans and the revoke watchdog have no second implementation left, so those tests are
fixed expectations on the native output.
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
from pathlib import Path

RUST_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = RUST_DIR.parent
APP_DIR = PROJECT_ROOT / "android" / "app"


def run(label: str, command: list[str], cwd: Path) -> bool:
    print(f"[verify] {label}: {' '.join(command)}", flush=True)
    result = subprocess.run(command, cwd=cwd)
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


def smoke_case(name: str, crate: str, library: str, mains: list[str]) -> bool:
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
    if not run(f"smoke-build:{name}", ["cargo", "build", "-p", crate], RUST_DIR):
        return False
    source_dir = RUST_DIR / "tools" / f"{name}-smoke"
    out_dir = source_dir / "out"
    out_dir.mkdir(exist_ok=True)
    sources = sorted(str(path) for path in source_dir.rglob("*.java"))
    if not run(f"smoke-javac:{name}", [javac, "-d", str(out_dir), *sources], source_dir):
        return False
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
    if artifact is None:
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
    """Every JVM boundary check: log, rule-index, outbound-proxy, VPN, engine, tun spike and notification."""
    return (
        smoke_case("log", "diting-log-core", "diting_log_core", ["LogSmoke"])
        and smoke_case(
            "rule-index",
            "diting-rule-core",
            "diting_rule_core",
            ["RuleIndexSmoke"],
        )
        and smoke_case(
            "outbound-proxy",
            "diting-outbound-proxy-core",
            "diting_outbound_proxy_core",
            ["com.haoze.diting.proxy.OutboundProxyNative"],
        )
        and smoke_case(
            "vpn-plan",
            "diting-vpn-config-core",
            "diting_vpn_config_core",
            ["com.haoze.diting.vpn.VpnPlanNative", "com.haoze.diting.watchdog.VpnWatchdogNative"],
        )
        and smoke_case("engine", "diting-engine", "diting_engine", ["EngineSmoke"])
        and smoke_case("tun-spike", "diting-tun-spike", "diting_tun_spike", ["TunSmoke"])
        and smoke_case(
            "notification",
            "diting-notification-core",
            "diting_notification_core",
            ["com.haoze.diting.platform.NotificationNative"],
        )
    )


def main() -> int:
    parser = argparse.ArgumentParser(description="Rust 内核验证")
    parser.add_argument("--android", action="store_true", help="交叉编译 arm64-v8a 并拷入 jniLibs（合并原生库 + 服务器启动器）")
    parser.add_argument("--desktop", action="store_true", help="跑桌面服务（Go）对七个 Rust 内核的用例")
    parser.add_argument("--engine", action="store_true", help="跑隧道引擎的全部用例（DNS 管道、四种上游传输、JNI 契约）")
    parser.add_argument("--smoke", action="store_true", help="在 JVM 里加载日志、规则索引、出站代理、VPN 路由/看门狗、引擎与通知内核并走一遍 JNI 入口")
    parser.add_argument("--dart", action="store_true", help="跑 Dart 侧规则解析、入库、AI 助手、DNS 配置、备份、订阅、IP 质量与出站代理配置用例")
    parser.add_argument("--bench", action="store_true", help="跑 DTRI 编译与规则检索基准")
    parser.add_argument("--all", action="store_true", help="等于 --engine --android --desktop --dart --bench")
    args = parser.parse_args()
    if args.all:
        args.engine = args.android = args.desktop = args.dart = args.bench = True

    steps: list[tuple[str, list[str], Path]] = [
        ("fmt", ["cargo", "fmt", "--all", "--check"], RUST_DIR),
        ("clippy", ["cargo", "clippy", "--all-targets", "--", "-D", "warnings"], RUST_DIR),
        ("test", ["cargo", "test"], RUST_DIR),
    ]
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
    if args.desktop:
        steps.append(
            (
                "desktop",
                [
                    "cargo",
                    "test",
                    "--all-targets",
                    "-p",
                    "diting-desktop-api",
                    "-p",
                    "diting-desktop-core",
                    "-p",
                    "diting-desktop-dns",
                    "-p",
                    "diting-desktop-platform",
                    "-p",
                    "diting-desktop-app",
                    "-p",
                    "diting-desktop-ipc",
                    "-p",
                    "diting-desktop-sqlite",
                    "-p",
                    "diting-desktop-service",
                ],
                RUST_DIR,
            )
        )
    if args.dart:
        flutter = shutil.which("flutter")
        if flutter is None:
            print("[verify] dart: 找不到 flutter，跳过", file=sys.stderr)
        else:
            steps.append(
                (
                    "dart",
                    [
                        flutter,
                        "test",
                        "test/rule_parse_test.dart",
                        "test/agent_test.dart",
                        "test/agent_render_test.dart",
                        "test/engine_config_test.dart",
                        "test/server_mode_test.dart",
                        "test/backup_test.dart",
                        "test/rule_repository_test.dart",
                        "test/subscription_test.dart",
                        "test/subscription_update_test.dart",
                        "test/global_mirror_test.dart",
                        "test/app_update_test.dart",
                        "test/dashboard_data_test.dart",
                        "test/real_data_wiring_test.dart",
                        "test/app_requests_test.dart",
                        "test/legacy_database_test.dart",
                        "test/log_query_test.dart",
                        "test/data_cleanup_test.dart",
                        "test/recognition_members_test.dart",
                        "test/network_tools_test.dart",
                        "test/native_bridge_test.dart",
                    ],
                    APP_DIR,
                )
            )
    if args.android:
        steps.append(
            ("android", [sys.executable, str(RUST_DIR / "build_android.py"), "--abi", "arm64"], RUST_DIR)
        )
    if args.smoke and not smoke():
        print("[verify] smoke: 失败", file=sys.stderr)
        return 1
    if args.bench:
        steps.append(
            ("bench", ["cargo", "run", "--release", "--example", "dtri_bench"], RUST_DIR)
        )
        steps.append(
            ("search-bench", ["cargo", "run", "--release", "--example", "search_bench"], RUST_DIR)
        )

    failed = [label for label, command, cwd in steps if not run(label, command, cwd)]
    if failed:
        print(f"[verify] 失败步骤: {', '.join(failed)}", file=sys.stderr)
        return 1
    print(f"[verify] 全部通过（{len(steps)} 步）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
