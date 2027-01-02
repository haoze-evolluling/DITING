#!/usr/bin/env python3
"""Cross-compile the native artifacts for Android and drop them into the Flutter app's jniLibs.

One library is built per ABI:

* `libditing_native.so` — the merged native library, produced by the NDK clang++ final link
  (CMake + Ninja cross-build, scheme A). The Rust side is compiled to a staticlib (`diting-native`:
  the tunnel engine's JNI facade and the remaining Rust UI kernels); the migrated UI kernels
  (schedule, subscription, VPN config, backup, log, notification and event) are built from `cpp/`
  as CMake static libraries.
  Both archives are linked together with a version script that exports only `diting_*` and
  `Java_com_haoze_*` symbols.

The merged library also carries the tunnel engine behind express and normal modes: lifecycle and
JNI facade, the DNS pipeline with its four upstream transports, TUN + transparent netstack, the
direct / SOCKS5 / HTTP CONNECT egress and the MITM relay. It **links** the engine-side kernels
statically (policy, DNS cache and
messages, resolver scheduling, upstream transport, bootstrap, gate, connlog, proxy, cert, MITM
filter, cosmetic injection, sniffer, request rules, config, telemetry), so none of them ships as
its own `.so` any more - they are regular Rust dependencies instead of `dlopen`'d libraries.
The DITING-Engine C++23 kernels (name, request, sniffer and DNS wire) are built from the
`diting-cpp-sys` git checkout as `libditing_engine_cpp.a` and linked after the whole-archive block,
so their shared common-layer symbols resolve to this repository's `diting_common` archive.

The remaining Rust UI-side kernels below are linked by the `diting-kernels` umbrella into the same
`libditing_native.so` (the names below are their former per-kernel `.so` names); the migrated
rule-store, rule-core and rule-import kernels are C++ CMake static libraries under `cpp/kernels/`
linked directly. Each keeps its own C ABI / JNI entry points, and Dart/Kotlin load every one of them
from that single merged library.

* `libditing_rule_core.so` - the rule core the Dart/Kotlin callers load (C++ implementation under
  `cpp/kernels/rule_core/`: rule parsing, rule search, the DTRI writer, the
  `applyRuleSnapshot` document builder and the JNI entry points for the compiler, snapshot and
  index helpers).
* `libditing_probe_core.so` - the network-diagnostics kernel the app's JNI probes call (C++
  implementation under `cpp/kernels/probe/`: host text cleanup, the A/AAAA query wire, the inlined
  answer walk, `ping` / `traceroute` output parsing and the latency arithmetic).
* `libditing_log_core.so` - the log and statistics kernel the app's JNI `LogNative` calls
  (C++ implementation under `cpp/kernels/log/`: the `dns_log` / `http_request_log` /
  `dns_race_log` / `bootstrap_log` row classification with its log-mode filter, the retention
  windows, the notification counters and transfer rates, the per-UID traffic buckets, the
  write-health counters, the crash-buffer selection, the two attribution LRUs and the writer
  queues with their flush/overflow/backoff policy).
* `libditing_agent_core.so` - the AI-assistant kernel the Flutter app loads over `dart:ffi` (the
  four-step clipboard recogniser, the legacy key masks, the two analysis prompts, the log-table
  traffic summary with its rendered section, and the OpenAI-compatible endpoint / request /
  response layer).
* `libditing_dns_config_core.so` - the DNS configuration kernel the Flutter app loads over
  `dart:ffi` (the two engine documents with their mode selection, provider pick, cache presets,
  block/dynamic clamps and bootstrap rows, plus `user_providers_json`, `custom_upstreams` and
  `bootstrap_custom_json`).
* `libditing_backup_core.so` - the backup kernel the Flutter app loads over `dart:ffi` (the
  fifteen groups, the document envelope, every merge / dedupe / counter of an import, and the plan
  the app then stores).
* `libditing_rule_store_core.so` - the rule-table kernel the Flutter app loads over `dart:ffi` (C++
  implementation under `cpp/kernels/rule_store/`: row to rule mapping, every unique-key predicate,
  the per-app scope comparisons, the import statement plan and the orphan sweep).
* `libditing_rule_import_core.so` - the subscription-import kernel (C++ implementation under
  `cpp/kernels/rule_import/`: parses the fetched document, builds the rule-store plan and executes
  it against the rules database in one transaction, so rule rows never cross a boundary as JSON;
  SQLite is vendored under `cpp/third_party/sqlite3/`). On Android the app enters it through JNI
  (`Java_com_haoze_diting_rule_RuleImportNative_call`) from the `:ruleimport` process: bundled
  SQLite and the main process's Android SQLite are different implementations that only coordinate
  through cross-process file locks, so the writer must not share a process with sqflite. Desktop
  unit tests still load it over `dart:ffi`.
* `libditing_subscription_core.so` - the subscription kernel the Flutter app loads over `dart:ffi`
  (URL/mirror rules with the Java `URLEncoder` spelling, row defaults and the two edit forms, the
  download attempt/fallback/response policy, and the auto-update schedule).
* `libditing_log_query_core.so` - the log-query kernel the Flutter app loads over `dart:ffi` (the
  SQL plans for every dashboard/statistics/traffic read, row mapping, classification and
  aggregation, and the full overview snapshot).
* `libditing_cleanup_core.so` - the data-cleanup catalog the Flutter app loads over `dart:ffi`
  (every table, source table, WHERE clause, preference key and the `allData` action order).
* `libditing_app_update_core.so` - the release-checking kernel the Flutter app loads over
  `dart:ffi` (version comparison, `releases/latest` parsing, APK asset preference and HTTP status
  classification).
* `libditing_recognition_core.so` - the member-list kernel the Flutter app loads over `dart:ffi`
  (document validation, cache keys/endpoints/limits and avatar acceptance).
* `libditing_ip_quality_core.so` - the IP-quality kernel the Flutter app loads over `dart:ffi`
  (egress-IP probe bodies, the three public source replies, the type classifier and the report
  summary).
* `libditing_outbound_proxy_core.so` - the outbound-proxy configuration kernel the Flutter app
  loads over `dart:ffi` and Kotlin calls through JNI (C++ implementation under
  `cpp/kernels/outbound_proxy/`: engine validation rules, the app package / installed / target
  checks, the engine JSON, stored-field normalization and `packages` → `uids`).
* `libditing_vpn_config_core.so` - the VPN plan and watchdog kernel Kotlin calls through JNI
  (normal/express TUN addresses, DNS, bypass-LAN and resolver-hijack routes, IPv6 decision,
  MTU/blocking, the excluded-package union, the start defaults, and the onRevoke confirmation /
  occupied / release phases with their debounce and reconnect decision).
* `libditing_notification_core.so` - the foreground-notification kernel Kotlin calls through JNI
  (the ordered detail items with their legacy speed fallback, the custom/default/fallback running
  text, the localized label lookup, US-grouped counts and the `↑ 1.5 MB/s` rate text).
* `libditing_event_core.so` - the automation event kernel Kotlin calls through JNI (the frozen
  `state_changed` envelope with sorted keys, work-mode folding, timestamp clamping and schema
  validation).

Each of these is the only implementation of its decisions: a missing library is a hard error, not a
second code path. Without the engine nothing starts at all. Without the rule index a rule import
throws and the tunnel refuses to start; without the log kernel the request log tables stay empty
(the writers refuse to guess a row) and the notification counters read zero; without the probe
kernel every Ping / traceroute / custom-resolver / DNS-latency panel reports the kernel as
unavailable; without the AI kernel, the DNS-config kernel, the backup kernel, the rule-store
kernel, the subscription kernel, the log-query kernel, the cleanup kernel, the update-check kernel,
the recognition kernel, the IP-quality kernel, the outbound-proxy config kernel, the VPN plan
kernel, the notification kernel or the event kernel the matching screen throws instead of drifting
from the format the native side writes. Answers and the tunnel stay untouched in those cases.

Run this before every APK build (build_apk.bat does it for you):

    python rust/build_android.py              # arm64-v8a + x86_64, release
    python rust/build_android.py --abi arm64  # phones only
    python rust/build_android.py --debug      # quicker build, slower at runtime

The NDK is located from ANDROID_NDK_HOME / ANDROID_NDK_ROOT, else from `sdk.dir` in
`android/local.properties` plus the newest installed `ndk/<version>`. The linker is the NDK's
API-level clang wrapper for Android API 28, which matches `minSdk` in the app's build.gradle.kts.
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
JNI_LIBS_DIR = PROJECT_ROOT / "android" / "app" / "android" / "app" / "src" / "main" / "jniLibs"
NATIVE_LIBRARY = "libditing_native.so"
ANDROID_API = 28
REQUIRED_NATIVE_EXPORTS = (
    "diting_native_abi_version",
    "Java_com_haoze_diting_engine_Engine_nativeNew",
    "Java_com_haoze_diting_log_LogNative_attrClear",
    "Java_com_haoze_diting_log_LogNative_attrFree",
    "Java_com_haoze_diting_log_LogNative_attrNew",
    "Java_com_haoze_diting_log_LogNative_attrPackageLookup",
    "Java_com_haoze_diting_log_LogNative_attrPackageStore",
    "Java_com_haoze_diting_log_LogNative_attrUidLookup",
    "Java_com_haoze_diting_log_LogNative_attrUidStore",
    "Java_com_haoze_diting_log_LogNative_bootstrapRow",
    "Java_com_haoze_diting_log_LogNative_bootstrapRows",
    "Java_com_haoze_diting_log_LogNative_bootstrapRowsSubmit",
    "Java_com_haoze_diting_log_LogNative_captureLine",
    "Java_com_haoze_diting_log_LogNative_capturePlan",
    "Java_com_haoze_diting_log_LogNative_captureSessionFree",
    "Java_com_haoze_diting_log_LogNative_captureSessionNew",
    "Java_com_haoze_diting_log_LogNative_crashSelect",
    "Java_com_haoze_diting_log_LogNative_dnsBatch",
    "Java_com_haoze_diting_log_LogNative_dnsBatchSubmit",
    "Java_com_haoze_diting_log_LogNative_healthDropped",
    "Java_com_haoze_diting_log_LogNative_healthFree",
    "Java_com_haoze_diting_log_LogNative_healthNew",
    "Java_com_haoze_diting_log_LogNative_healthOpenFailure",
    "Java_com_haoze_diting_log_LogNative_healthSnapshot",
    "Java_com_haoze_diting_log_LogNative_healthWarn",
    "Java_com_haoze_diting_log_LogNative_httpEvent",
    "Java_com_haoze_diting_log_LogNative_httpEvents",
    "Java_com_haoze_diting_log_LogNative_mirrorLayout",
    "Java_com_haoze_diting_log_LogNative_mirrorRows",
    "Java_com_haoze_diting_log_LogNative_queueBackoff",
    "Java_com_haoze_diting_log_LogNative_queueClose",
    "Java_com_haoze_diting_log_LogNative_queueFree",
    "Java_com_haoze_diting_log_LogNative_queueInBackoff",
    "Java_com_haoze_diting_log_LogNative_queueIsClosed",
    "Java_com_haoze_diting_log_LogNative_queueLatchMissing",
    "Java_com_haoze_diting_log_LogNative_queueMarkClosed",
    "Java_com_haoze_diting_log_LogNative_queueMissingLatched",
    "Java_com_haoze_diting_log_LogNative_queueNew",
    "Java_com_haoze_diting_log_LogNative_queuePendingLen",
    "Java_com_haoze_diting_log_LogNative_queueRequeue",
    "Java_com_haoze_diting_log_LogNative_queueResetBackoff",
    "Java_com_haoze_diting_log_LogNative_queueRetryWait",
    "Java_com_haoze_diting_log_LogNative_queueSubmit",
    "Java_com_haoze_diting_log_LogNative_queueSubmitMany",
    "Java_com_haoze_diting_log_LogNative_queueTake",
    "Java_com_haoze_diting_log_LogNative_raceRow",
    "Java_com_haoze_diting_log_LogNative_raceRows",
    "Java_com_haoze_diting_log_LogNative_raceRowsSubmit",
    "Java_com_haoze_diting_log_LogNative_rateSnapshot",
    "Java_com_haoze_diting_log_LogNative_rateTick",
    "Java_com_haoze_diting_log_LogNative_retentionPlan",
    "Java_com_haoze_diting_log_LogNative_runtimeEventFree",
    "Java_com_haoze_diting_log_LogNative_runtimeEventLine",
    "Java_com_haoze_diting_log_LogNative_runtimeEventNew",
    "Java_com_haoze_diting_log_LogNative_runtimeEventSetLevel",
    "Java_com_haoze_diting_log_LogNative_statsFree",
    "Java_com_haoze_diting_log_LogNative_statsNew",
    "Java_com_haoze_diting_log_LogNative_statsRateReset",
    "Java_com_haoze_diting_log_LogNative_statsRequestReset",
    "Java_com_haoze_diting_log_LogNative_statsSnapshot",
    "Java_com_haoze_diting_log_LogNative_storeDocument",
    "Java_com_haoze_diting_log_LogNative_storeIndex",
    "Java_com_haoze_diting_log_LogNative_trafficBackoff",
    "Java_com_haoze_diting_log_LogNative_trafficClear",
    "Java_com_haoze_diting_log_LogNative_trafficFree",
    "Java_com_haoze_diting_log_LogNative_trafficInBackoff",
    "Java_com_haoze_diting_log_LogNative_trafficNew",
    "Java_com_haoze_diting_log_LogNative_trafficOnTick",
    "Java_com_haoze_diting_log_LogNative_trafficRequeue",
    "Java_com_haoze_diting_log_LogNative_trafficResetBackoff",
    "Java_com_haoze_diting_log_LogNative_trafficTake",
    "diting_agent_core_abi_version",
    "diting_agent_core_paste",
    "diting_agent_core_secret",
    "diting_agent_core_prompt",
    "diting_agent_core_summary",
    "diting_agent_core_api",
    "diting_dns_config_core_abi_version",
    "diting_dns_config_core_alloc",
    "diting_dns_config_core_free",
    "diting_dns_config_core_tunnel",
    "diting_dns_config_core_server",
    "diting_dns_config_core_providers",
    "diting_dns_config_core_upstreams",
    "diting_outbound_proxy_core_abi_version",
    "diting_outbound_proxy_core_alloc",
    "diting_outbound_proxy_core_free",
    "diting_outbound_proxy_core_call",
    "Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeProtocol",
    "Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeScope",
    "Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeTargets",
    "Java_com_haoze_diting_proxy_OutboundProxyNative_packages",
    "Java_com_haoze_diting_proxy_OutboundProxyNative_applyUids",
    "Java_com_haoze_diting_net_ProbeNative_sanitizeHost",
    "Java_com_haoze_diting_net_ProbeNative_isIpLiteral",
    "Java_com_haoze_diting_net_ProbeNative_traceResponseLine",
    "Java_com_haoze_diting_net_ProbeNative_dohEndpoint",
    "Java_com_haoze_diting_net_ProbeNative_buildDnsQuery",
    "Java_com_haoze_diting_net_ProbeNative_dnsResponseSucceeded",
    "Java_com_haoze_diting_net_ProbeNative_parseDnsServerReply",
    "Java_com_haoze_diting_net_ProbeNative_pingSummary",
    "Java_com_haoze_diting_net_ProbeNative_latencyStats",
    "Java_com_haoze_diting_net_ProbeNative_traceHop",
    "diting_dns_abi_version",
    "diting_services_core_abi_version",
    "diting_services_core_alloc",
    "diting_services_core_free",
    "diting_services_core_call",
    "diting_rule_store_core_abi_version",
    "diting_rule_store_core_alloc",
    "diting_rule_store_core_free",
    "diting_rule_store_core_rows",
    "diting_rule_store_core_plan",
    "diting_rule_core_abi_version",
    "diting_rule_core_alloc",
    "diting_rule_core_free",
    "diting_rule_core_parse",
    "diting_rule_core_stream_begin",
    "diting_rule_core_stream_next",
    "diting_rule_core_stream_free",
    "diting_rule_core_search_abi_version",
    "diting_rule_core_search_build",
    "diting_rule_core_search_query",
    "diting_rule_core_search_free_index",
    "Java_com_haoze_diting_core_rule_RustRuleIndexCompiler_compile",
    "Java_com_haoze_diting_core_rule_RustRuleIndexCompiler_compileFile",
    "Java_com_haoze_diting_core_rule_RuleSnapshotNative_build",
    "Java_com_haoze_diting_core_rule_RuleSnapshotNative_buildFile",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_paths",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_dtriValidate",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_snapshotPlan",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_triePaths",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_appAllowlist",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_ruleFingerprint",
    "Java_com_haoze_diting_core_rule_RuleIndexNative_rewriteRules",
    "diting_rule_import_core_abi_version",
    "diting_rule_import_core_alloc",
    "diting_rule_import_core_free",
    "diting_rule_import_core_call",
    "Java_com_haoze_diting_rule_RuleImportNative_call",
    "diting_schedule_core_abi_version",
    "diting_schedule_core_call",
    "diting_subscription_core_abi_version",
    "diting_subscription_core_call",
    "diting_backup_core_abi_version",
    "diting_backup_core_export",
    "diting_backup_core_import",
    "diting_app_update_core_abi_version",
    "diting_app_update_core_call",
    "diting_captive_core_abi_version",
    "diting_captive_core_call",
    "diting_leak_core_abi_version",
    "diting_leak_core_call",
    "diting_hit_core_abi_version",
    "diting_hit_core_call",
    "diting_cleanup_core_abi_version",
    "diting_cleanup_core_call",
    "diting_recognition_core_abi_version",
    "diting_recognition_core_call",
    "diting_rule_version_core_abi_version",
    "diting_rule_version_core_call",
    "diting_netprofile_core_abi_version",
    "diting_netprofile_core_call",
    "diting_ip_quality_core_abi_version",
    "diting_ip_quality_core_call",
    "diting_log_query_core_abi_version",
    "diting_log_query_core_call",
    "Java_com_haoze_diting_vpn_VpnPlanNative_routePlan",
    "Java_com_haoze_diting_vpn_VpnPlanNative_startDefaults",
    "Java_com_haoze_diting_watchdog_VpnWatchdogNative_newHandle",
    "Java_com_haoze_diting_watchdog_VpnWatchdogNative_evaluate",
    "Java_com_haoze_diting_platform_NotificationNative_statsItems",
    "Java_com_haoze_diting_platform_NotificationNative_runningText",
    "Java_com_haoze_diting_platform_NotificationNative_compose",
    "Java_com_haoze_diting_automation_EventNative_buildStateChanged",
    "Java_com_haoze_diting_automation_EventNative_schemaVersion",
)

TARGETS = {
    "arm64": ("arm64-v8a", "aarch64-linux-android"),
    "x86_64": ("x86_64", "x86_64-linux-android"),
}

CPP_DIR = PROJECT_ROOT / "cpp"
VERSION_SCRIPT = CPP_DIR / "android" / "diting_native.map"
CPP_ARCHIVES = (
    "diting_common",
    "diting_services_core",
    "diting_log_core",
    "diting_schedule_core",
    "diting_subscription_core",
    "diting_vpn_config_core",
    "diting_backup_core",
    "diting_app_update_core",
    "diting_captive_core",
    "diting_leak_core",
    "diting_hit_core",
    "diting_cleanup_core",
    "diting_recognition_core",
    "diting_rule_version_core",
    "diting_netprofile_core",
    "diting_ip_quality_core",
    "diting_log_query_core",
    "diting_agent_core",
    "diting_dns_config_core",
    "diting_outbound_proxy_core",
    "diting_probe_core",
    "diting_rule_store_core",
    "diting_rule_core",
    "diting_rule_import_core",
    "diting_notification_core",
    "diting_event_core",
)


def log(message: str) -> None:
    print(f"[rust-native] {message}", flush=True)


def fail(message: str) -> int:
    print(f"[rust-native] 错误: {message}", file=sys.stderr, flush=True)
    return 1


def find_ndk() -> Path | None:
    for variable in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT"):
        value = os.environ.get(variable)
        if value and Path(value).is_dir():
            return Path(value)

    local_properties = PROJECT_ROOT / "android" / "local.properties"
    sdk_dir: Path | None = None
    if local_properties.is_file():
        for line in local_properties.read_text(encoding="utf-8").splitlines():
            if line.strip().startswith("sdk.dir="):
                sdk_dir = Path(line.split("=", 1)[1].replace("\\\\", "\\").strip())
    if sdk_dir is None:
        sdk_dir = Path(os.environ.get("ANDROID_SDK_ROOT", "")) or None
    if sdk_dir is None or not sdk_dir.is_dir():
        return None

    versions = sorted((sdk_dir / "ndk").glob("*"), key=lambda path: path.name)
    return versions[-1] if versions else None


def host_tag() -> str | None:
    if sys.platform.startswith("win"):
        return "windows-x86_64"
    if sys.platform.startswith("darwin"):
        return "darwin-x86_64"
    if sys.platform.startswith("linux"):
        return "linux-x86_64"
    return None


def verify_exports(artifact: Path, ndk: Path) -> bool:
    host = host_tag()
    if host is None:
        return False
    nm = ndk / "toolchains" / "llvm" / "prebuilt" / host / "bin" / "llvm-nm"
    if sys.platform.startswith("win"):
        nm = nm.with_suffix(".exe")
    if not nm.is_file():
        log(f"找不到 llvm-nm，跳过导出校验: {nm}")
        return True
    result = subprocess.run(
        [str(nm), "-D", "--defined-only", str(artifact)],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=False,
    )
    if result.returncode != 0:
        log(f"llvm-nm 读取失败: {result.stderr.strip()}")
        return False
    exported = {
        line.split()[-1]
        for line in result.stdout.splitlines()
        if len(line.split()) >= 3
    }
    missing = [symbol for symbol in REQUIRED_NATIVE_EXPORTS if symbol not in exported]
    if missing:
        log(f"合并库缺少导出符号: {', '.join(missing)}")
        return False
    log(f"导出校验通过（{len(exported)} 个动态符号）")
    return True


def ensure_target(triple: str) -> bool:
    installed = subprocess.run(
        ["rustup", "target", "list", "--installed"],
        capture_output=True,
        text=True,
        check=False,
    )
    if triple in installed.stdout.split():
        return True
    log(f"安装 Rust 目标 {triple}")
    added = subprocess.run(["rustup", "target", "add", triple], check=False)
    return added.returncode == 0


def ndk_binary(ndk: Path, host: str, name: str) -> Path:
    binary = ndk / "toolchains" / "llvm" / "prebuilt" / host / "bin" / name
    if sys.platform.startswith("win") and not binary.suffix:
        binary = binary.with_suffix(".cmd")
    return binary


def build_cpp(abi: str, abi_dir: str, ndk: Path, profile: str) -> list[Path] | None:
    cmake = shutil.which("cmake")
    if cmake is None:
        log("找不到 cmake")
        return None
    build_dir = CPP_DIR / "build-android" / abi
    toolchain = ndk / "build" / "cmake" / "android.toolchain.cmake"
    configure = [
        cmake,
        "-S",
        str(CPP_DIR),
        "-B",
        str(build_dir),
        f"-DCMAKE_TOOLCHAIN_FILE={toolchain}",
        f"-DANDROID_ABI={abi_dir}",
        f"-DANDROID_PLATFORM=android-{ANDROID_API}",
        "-DCMAKE_BUILD_TYPE=Release" if profile == "release" else "-DCMAKE_BUILD_TYPE=Debug",
        "-DDITING_BUILD_TESTS=OFF",
    ]
    if shutil.which("ninja") is not None:
        configure.extend(["-G", "Ninja"])
    log(f"配置 C++ 内核 {abi} ({abi_dir})")
    if subprocess.run(configure, check=False).returncode != 0:
        return None
    if subprocess.run([cmake, "--build", str(build_dir)], check=False).returncode != 0:
        return None
    archives = [build_dir / f"lib{name}.a" for name in CPP_ARCHIVES]
    missing = [str(archive) for archive in archives if not archive.is_file()]
    if missing:
        log(f"C++ 静态库缺失: {', '.join(missing)}")
        return None
    return archives


def engine_cpp_source() -> Path | None:
    metadata = subprocess.run(
        [
            "cargo",
            "metadata",
            "--format-version",
            "1",
            "--manifest-path",
            str(RUST_DIR / "Cargo.toml"),
        ],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=False,
    )
    if metadata.returncode != 0:
        log(f"cargo metadata 失败: {metadata.stderr.strip()}")
        return None
    try:
        packages = json.loads(metadata.stdout)["packages"]
    except (ValueError, KeyError) as error:
        log(f"cargo metadata 解析失败: {error}")
        return None
    for package in packages:
        if package.get("name") == "diting-cpp-sys":
            return Path(package["manifest_path"]).parent.parent / "cpp"
    log("未找到 diting-cpp-sys 依赖")
    return None


def build_engine_cpp(abi: str, abi_dir: str, ndk: Path, profile: str) -> Path | None:
    source = engine_cpp_source()
    if source is None or not source.is_dir():
        log(f"找不到 DITING-Engine C++ 源码: {source}")
        return None
    cmake = shutil.which("cmake")
    if cmake is None:
        log("找不到 cmake")
        return None
    build_dir = RUST_DIR / "target" / "engine-cpp" / f"{abi}-{profile}"
    marker = build_dir / ".source"
    if marker.is_file() and marker.read_text(encoding="utf-8").strip() != str(source):
        shutil.rmtree(build_dir, ignore_errors=True)
    toolchain = ndk / "build" / "cmake" / "android.toolchain.cmake"
    configure = [
        cmake,
        "-S",
        str(source),
        "-B",
        str(build_dir),
        f"-DCMAKE_TOOLCHAIN_FILE={toolchain}",
        f"-DANDROID_ABI={abi_dir}",
        f"-DANDROID_PLATFORM=android-{ANDROID_API}",
        "-DCMAKE_BUILD_TYPE=Release" if profile == "release" else "-DCMAKE_BUILD_TYPE=Debug",
        "-DDITING_BUILD_TESTS=OFF",
        "-DDITING_BUILD_SHARED=OFF",
    ]
    if shutil.which("ninja") is not None:
        configure.extend(["-G", "Ninja"])
    log(f"配置 DITING-Engine C++ 内核 {abi} ({abi_dir})")
    if subprocess.run(configure, check=False).returncode != 0:
        return None
    build_dir.mkdir(parents=True, exist_ok=True)
    marker.write_text(str(source), encoding="utf-8")
    build = [cmake, "--build", str(build_dir), "--target", "diting_engine_cpp"]
    if subprocess.run(build, check=False).returncode != 0:
        return None
    archive = build_dir / "libditing_engine_cpp.a"
    if not archive.is_file():
        archive = build_dir / "Release" / "libditing_engine_cpp.a"
    if not archive.is_file():
        log(f"DITING-Engine C++ 静态库缺失: {build_dir}")
        return None
    return archive


def link_native(abi: str, abi_dir: str, triple: str, ndk: Path, profile: str,
                rust_archive: Path, cpp_archives: list[Path],
                engine_archive: Path) -> Path | None:
    host = host_tag()
    if host is None:
        return None
    clangxx = ndk_binary(ndk, host, f"{triple}{ANDROID_API}-clang++")
    if not clangxx.is_file():
        log(f"找不到 NDK C++ 链接器 {clangxx}")
        return None
    build_dir = CPP_DIR / "build-android" / abi
    output = build_dir / NATIVE_LIBRARY
    command = [
        str(clangxx),
        "-shared",
        "-o",
        str(output),
        f"-Wl,-soname,{NATIVE_LIBRARY}",
        "-Wl,--whole-archive",
        str(rust_archive),
        *[str(archive) for archive in cpp_archives],
        "-Wl,--no-whole-archive",
        str(engine_archive),
        f"-Wl,--version-script={VERSION_SCRIPT}",
        "-Wl,--gc-sections",
        "-Wl,--strip-all",
        "-Wl,-z,max-page-size=16384",
        "-static-libstdc++",
        "-ldl",
        "-lm",
        "-llog",
    ]
    log(f"链接 {NATIVE_LIBRARY} ({abi}, {triple}, {profile})")
    if subprocess.run(command, check=False).returncode != 0:
        return None
    if not output.is_file():
        log(f"链接产物缺失: {output}")
        return None
    return output


def build(abi: str, ndk: Path, profile: str) -> Path | None:
    abi_dir, triple = TARGETS[abi]
    if not ensure_target(triple):
        log(f"无法安装目标 {triple}，跳过 {abi}")
        return None

    host = host_tag()
    if host is None:
        log("不支持的主机平台")
        return None
    clang = ndk_binary(ndk, host, f"{triple}{ANDROID_API}-clang")
    if not clang.is_file():
        log(f"找不到 NDK 链接器 {clang}")
        return None

    llvm_ar = ndk_binary(ndk, host, "llvm-ar")
    if not llvm_ar.is_file():
        llvm_ar = llvm_ar.with_suffix(".exe")

    engine_archive = build_engine_cpp(abi, abi_dir, ndk, profile)
    if engine_archive is None:
        return None

    environment = dict(os.environ)
    environment[f"CARGO_TARGET_{triple.upper().replace('-', '_')}_LINKER"] = str(clang)
    environment[f"CC_{triple.replace('-', '_')}"] = str(clang)
    environment[f"AR_{triple.replace('-', '_')}"] = str(llvm_ar)
    environment["DITING_CPP_LIB_DIR"] = str(engine_archive.parent)
    environment["DITING_CPP_SKIP_LINK"] = "1"
    environment["ANDROID_NDK_HOME"] = str(ndk)
    environment["ANDROID_NDK_ROOT"] = str(ndk)
    command = [
        "cargo",
        "build",
        "-p",
        "diting-native",
        "--manifest-path",
        str(RUST_DIR / "Cargo.toml"),
        "--target",
        triple,
    ]
    if profile == "release":
        command.append("--release")

    log(f"编译 Rust 静态库 {abi} ({triple}, {profile})")
    built = subprocess.run(command, env=environment, check=False)
    if built.returncode != 0:
        return None
    rust_archive = RUST_DIR / "target" / triple / profile / "libditing_native.a"
    if not rust_archive.is_file():
        log(f"Rust 静态库缺失: {rust_archive}")
        return None

    cpp_archives = build_cpp(abi, abi_dir, ndk, profile)
    if cpp_archives is None:
        return None
    native_artifact = link_native(
        abi, abi_dir, triple, ndk, profile, rust_archive, cpp_archives, engine_archive
    )
    if native_artifact is None:
        return None

    destination = JNI_LIBS_DIR / abi_dir
    destination.mkdir(parents=True, exist_ok=True)
    shutil.copy2(native_artifact, destination / NATIVE_LIBRARY)
    log(f"{native_artifact.name} -> {destination / NATIVE_LIBRARY}")
    if not verify_exports(destination / NATIVE_LIBRARY, ndk):
        return None
    for stale_name in ("libditing_engine.so", "libditing_kernels.so", "libditing_server.so"):
        stale = destination / stale_name
        if stale.exists():
            stale.unlink()
            log(f"删除过期库 {stale}")
    for stale in destination.glob("libditing_*_core.so"):
        if stale.name != NATIVE_LIBRARY:
            stale.unlink()
            log(f"删除过期库 {stale}")
    return destination


def main() -> int:
    parser = argparse.ArgumentParser(
        description="为 Android 构建合并原生库"
    )
    parser.add_argument(
        "--abi",
        choices=["all", "arm64", "x86_64"],
        default="all",
        help="目标 ABI，默认 all（arm64-v8a + x86_64）",
    )
    parser.add_argument("--debug", action="store_true", help="构建 debug 版本")
    arguments = parser.parse_args()

    ndk = find_ndk()
    if ndk is None:
        return fail("找不到 Android NDK：设置 ANDROID_NDK_HOME，或在 android/local.properties 写 sdk.dir")

    profile = "debug" if arguments.debug else "release"
    selected = list(TARGETS) if arguments.abi == "all" else [arguments.abi]
    log(f"NDK: {ndk}")

    failed = [abi for abi in selected if build(abi, ndk, profile) is None]
    if failed:
        return fail(f"以下 ABI 构建失败: {', '.join(failed)}")
    log("完成")
    return 0


if __name__ == "__main__":
    sys.exit(main())
