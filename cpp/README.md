# DITING C++ 内核

本目录承载从 Rust 迁移到现代 C++（C++23）的 UI 侧内核，以及供宿主测试和 Android 最终链接使用的 CMake 构建配置。

## 已迁移模块（阶段 0 + 阶段 1 + 阶段 2a + 阶段 2b + 阶段 2c + 阶段 2d + 阶段 2e + 阶段 2f + 阶段 2g + 阶段 3 + 阶段 4.0）

| C++ 目录 | 原 Rust crate | 导出入口 |
| --- | --- | --- |
| `common/` | `diting-ffi-core` 的公共部分（FFI 头、JSON、Unicode、JNI、句柄表） | 内部公共库 |
| `kernels/schedule/` | `diting-schedule-core` | `diting_schedule_core_{abi_version,alloc,free,call}` |
| `kernels/subscription/` | `diting-subscription-core` | `diting_subscription_core_{abi_version,alloc,free,call}` |
| `kernels/vpn/` | `diting-vpn-config-core` | JNI `VpnPlanNative` / `VpnWatchdogNative` 的 10 个入口 |
| `kernels/backup/` | `diting-backup-core` | `diting_backup_core_{abi_version,alloc,free,export,import}` |
| `kernels/app_update/` | `diting-app-update-core` | `diting_app_update_core_{abi_version,alloc,free,call}` |
| `kernels/captive/` | `diting-captive-core` | `diting_captive_core_{abi_version,alloc,free,call}` |
| `kernels/leak/` | `diting-leak-core` | `diting_leak_core_{abi_version,alloc,free,call}` |
| `kernels/hit/` | `diting-hit-core` | `diting_hit_core_{abi_version,alloc,free,call}` |
| `kernels/services/` | `diting-services-core`（DITING-Engine） | `diting_services_core_{abi_version,alloc,free,call}`（`DSV1`） |
| `kernels/cleanup/` | `diting-cleanup-core` | `diting_cleanup_core_{abi_version,alloc,free,call}` |
| `kernels/recognition/` | `diting-recognition-core` | `diting_recognition_core_{abi_version,alloc,free,call}` |
| `kernels/rule_version/` | `diting-rule-version-core` | `diting_rule_version_core_{abi_version,alloc,free,call}` |
| `kernels/netprofile/` | `diting-netprofile-core` | `diting_netprofile_core_{abi_version,alloc,free,call}` |
| `kernels/ip_quality/` | `diting-ip-quality-core` | `diting_ip_quality_core_{abi_version,alloc,free,call}` |
| `kernels/log_query/` | `diting-log-query-core` | `diting_log_query_core_{abi_version,alloc,free,call}`（`DLQ1`） |
| `kernels/agent/` | `diting-agent-core` | `diting_agent_core_{abi_version,alloc,free,paste,secret,prompt,summary,api}`（`DAG1`） |
| `kernels/dns_config/` | `diting-dns-config-core` | `diting_dns_config_core_{abi_version,alloc,free,tunnel,server,providers,upstreams}`（`DDC1`，ABI 4） |
| `kernels/outbound_proxy/` | `diting-outbound-proxy-core` | `diting_outbound_proxy_core_{abi_version,alloc,free,call}`（`DOP1`，ABI 1）+ JNI `OutboundProxyNative` 的 5 个入口 |
| `kernels/notification/` | `diting-notification-core` | JNI `NotificationNative` 的 3 个入口（`statsItems` / `runningText` / `compose`） |
| `kernels/event/` | `diting-event-core` | JNI `EventNative` 的 2 个入口（`buildStateChanged` / `schemaVersion`） |
| `kernels/log/` | `diting-log-core` | JNI `LogNative` 的 69 个入口（日志行、保留策略、统计、流量、健康、归因、队列、运行时事件、抓取、存储与镜像） |
| `kernels/probe/` | `diting-probe-core` | JNI `ProbeNative` 的 10 个入口（主机清理、DNS 查询/应答、ping 摘要、trace 跳、延迟统计） |
| `kernels/rule_store/` | `diting-rule-store-core` | `diting_rule_store_core_{abi_version,alloc,free,rows,plan}`（`DRS1`，ABI 1） |
| `kernels/rule_core/` | `diting-rule-core` | `diting_rule_core_{abi_version,alloc,free,parse,stream_begin,stream_next,stream_free}` + `diting_rule_core_search_{abi_version,build,query,free_index}`（C ABI 11）+ JNI `RustRuleIndexCompiler` 2 / `RuleSnapshotNative` 2 / `RuleIndexNative` 7（共 11） |
| `kernels/rule_import/` | `diting-rule-import-core` | `diting_rule_import_core_{abi_version,alloc,free,call}`（`DRI1`，ABI 1）+ JNI `RuleImportNative.call` |

- 语言标准：C++23；JSON 使用 vendored 的 `nlohmann/json` 3.11.3（`third_party/nlohmann/json.hpp`），单元测试使用 vendored 的 `doctest` 2.4.11，SQLite 使用 vendored 的 3.49.2 单文件源码（`third_party/sqlite3/sqlite3.c/.h`，与 nlohmann 同属第三方 vendored 文件，不适用单文件 1000 行限制）。
- `third_party/sqlite3/` 以 bundled 方式编译为 `diting_sqlite3_obj`（`SQLITE_CORE`、`FOREIGN_KEYS=1`、`API_ARMOR`、`COLUMN_METADATA`、`DBSTAT_VTAB`、`FTS3`/`FTS5`/`JSON1`/`RTREE`/`STAT4`/`SOUNDEX`、`THREADSAFE=1`、`USE_URI`、`HAVE_USLEEP`/`HAVE_ISNAN`；Android 增加 `TEMP_STORE=3`，非 Windows 增加 `HAVE_LOCALTIME_R`），仅由 `diting_rule_import_core` 链接。
- Unicode 大小写/空白行为由 `tools/gen_unicode_case.py` 生成的 `common/unicode_case_tables.inc` 提供（含 Case_Ignorable 区间表，用于希腊字母 Σ 的 Final_Sigma 上下文规则），与 Rust 标准库在项目输入上的行为对齐；UTF-16 码元比较由 `common/unicode::compare_utf16` 提供。
- `common/json` 的浮点输出按 `serde_json`/ryu 规则格式化（短表示、科学计数法阈值与指数写法对齐），避免 nlohmann 默认格式与 Rust 参考输出产生字节差异；`common/json::parse` 拒绝前导 UTF-8 BOM 以对齐 `serde_json`。
- `common/jni_util::read_string` 对含孤立代理项的 Java 字符串复刻 `jni 0.22` 的 `from_utf8_lossy` 回退语义（正常字符串与代理项对行为不变）。
- `kernels/outbound_proxy/` 内联 `diting-proxy-core` 的配置归一化（`normalize_host` / `normalize_protocol` / `normalize_scope` / 凭据与端口校验）及 `diting-go-compat` 的 `go_lower` / Unicode 空白 trim；严格解析 IPv4/IPv6 并仅接受 `127/8`、IPv4-mapped `::ffff:127/8` 与 `::1`。
- `kernels/probe/` 内联 `diting-dns-wire` 的应答解析子集（`walk_name_labels` 指针上限 126、label budget 255、consumed 首次指针/零结尾，`parse_answer_records` 题头/answer 边界与 rdata 截断规则）；ping/trace 正则用等价手写扫描（SPACE/NOT_SPACE/ANY、ping optional ttl/time 优先级、trace FROM `SPACE+`/惰性 `ANY+` 回溯）；Rust `f64::from_str` 仅允许 `[0-9.]+`（含 `1.`/`.5`），用大整数精确舍入实现（含 subnormal/overflow 与 tie-to-even），`round() as i64` 复刻饱和与 NaN 语义；JNI 字符串读取失败按空串、byte[] 失败返回 null/false。
- `kernels/rule_core/` 逐项移植规则解析、域/IP 归一化、层级去重、修饰符与 hosts 解析、DTRI 编译/校验、规则搜索索引、流式解析与快照 JSON 构建；`common/ip_address` 提供 IPv4/IPv6 文本与 CIDR 解析，DTRI 与搜索 payload 保持 Rust 参考实现的字节布局。
- `kernels/rule_store/` 复刻规则行映射、唯一键谓词、应用作用域比较、导入语句计划与孤儿清理；`kernels/rule_import/` 内置与 `serde_json` 兼容的严格 JSON 解析器（含精确错误文本）、与 `rusqlite` 0.36 行为/错误文本对齐的 RAII `Connection`/`Statement`/`Transaction` 封装，以及 Windows `FormatMessageW`/POSIX 文件读写错误映射，复刻订阅导入事务、回滚、订阅状态更新与 `knownHash` 跳过逻辑。
- 所有 C ABI / JNI 边界均为 `noexcept` 并在最外层捕获全部异常；句柄表使用互斥锁保护的 `HandleRegistry`，对象在锁外析构。
- `kernels/log/` 的 JNI 载荷使用大端自描述二进制 wire（`u32` 长度前缀的字符串/字节块、`u8` tag、`i32`/`i64` 大端），与 Rust 参考实现逐字节兼容；`Traffic::take` 按日期插入顺序与包名字典序确定性输出，`runtime_event` 脱敏对非 ASCII 字段值采用安全字节扫描（不触发 Rust 参考实现的切片 panic）。
- 最终链接（方案 A）：Android 侧由 NDK `clang++` 将 Rust `diting-native` staticlib 与这里的静态库合并链接为 `libditing_native.so`，通过 `android/diting_native.map` 仅导出 `diting_*` 与 `Java_com_haoze_*`；DITING-Engine 的四个 C++23 内核（`diting-name-core`、`diting-request-core`、`diting-sniffer-core`、`diting-dns-wire`，薄 Rust 包装）由 `diting-cpp-sys` 以 `libditing_engine_cpp.a` 提供，在 whole-archive 之后链接并复用这里的 `diting_common` 公共层符号。

## 宿主构建与测试

```powershell
# 配置（需要 CMake、Ninja（可选）、g++/clang++，JNI 头来自 JDK）
cmake -S cpp -B cpp/build-host -G Ninja -DCMAKE_BUILD_TYPE=Release -DDITING_BUILD_TESTS=ON
cmake --build cpp/build-host
cpp/build-host/diting_cpp_tests.exe      # Linux/macOS: cpp/build-host/diting_cpp_tests
```

宿主构建同时产出全部已迁移内核的测试用共享库（`diting_schedule_core`、`diting_subscription_core`、`diting_vpn_config_core`、`diting_backup_core`、`diting_services_core`，以及 `diting_app_update_core`、`diting_captive_core`、`diting_leak_core`、`diting_hit_core`、`diting_cleanup_core`、`diting_recognition_core`、`diting_rule_version_core`、`diting_netprofile_core`、`diting_ip_quality_core`、`diting_log_query_core`、`diting_agent_core`、`diting_dns_config_core`、`diting_outbound_proxy_core`、`diting_notification_core`、`diting_event_core`、`diting_log_core`、`diting_probe_core`、`diting_rule_store_core`、`diting_rule_core`、`diting_rule_import_core`），Dart 测试可通过 `DITING_DITING_<SYMBOL_BASE>_LIB` 环境变量指向它们。

## Android 构建

```powershell
python rust/build_android.py --abi arm64   # 或 --abi all
```

脚本会依次：

1. 通过 `cargo metadata` 定位 `diting-cpp-sys` 检出目录，用 NDK CMake 构建 DITING-Engine 的 `libditing_engine_cpp.a`（输出到 `rust/target/engine-cpp/<abi>-<profile>`）；
2. `cargo build -p diting-native --release --target <triple>` 生成 `libditing_native.a`（传入 `DITING_CPP_LIB_DIR` 与 `DITING_CPP_SKIP_LINK=1`，避免 Rust 静态库重复打包 C++ 目标文件）；
3. 用 NDK CMake 工具链将 `cpp/` 交叉编译为静态库；
4. 用 NDK `clang++` 完成最终链接（whole-archive 链接 Rust staticlib 与 `cpp/` 静态库，随后链接 `libditing_engine_cpp.a`）并拷贝到 `android/app/android/app/src/main/jniLibs/<abi>/libditing_native.so`；
5. 用 `llvm-nm` 校验必需导出符号。

## 验证

- `python rust/verify.py`：Rust 工作区检查 + C++ 宿主构建与单元测试。
- `python rust/verify.py --smoke`：JVM 冒烟；VPN、规则核心、规则导入、出站代理、网络探针、通知、事件与日志内核冒烟直接加载 C++ 宿主库。
- `python rust/verify.py --dart`：Flutter 测试，已迁移内核的测试通过环境变量指向 C++ 宿主库。
- `python cpp/tests/differential.py`：阶段 1 差分脚本，逐字节比较 C++ 与 Rust 参考 cdylib 的输出（需要先按脚本注释构建 Rust 参考库；迁移完成后仅作为历史 oracle 工具保留）。
- `python cpp/tests/differential_services.py`：阶段 4.0 差分脚本，覆盖 `diting-services-core` 的 146 组 JSON/FFI 边界请求（需要迁移前提交构建的 Rust 参考库 `diting_kernels.dll`，或通过 `DITING_SERVICES_RUST_LIB` 指向 `diting_services_core.dll`）。
- `python cpp/tests/differential_small.py`：阶段 2a 差分脚本，覆盖 9 个小 C ABI 内核的 487 组请求与 FFI 边界（同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase2b.py`：阶段 2b 差分脚本，覆盖 `diting-log-query-core` 与 `diting-agent-core` 的 726 组 JSON/二进制 wire 请求与 FFI 边界（同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase2c.py`：阶段 2c 差分脚本，通过 JVM 对 `diting-notification-core` 与 `diting-event-core` 的 859 组 JNI 调用与 Rust 参考 DLL 输出比对（同样需要迁移前的 Rust 参考 DLL；`event` 的时间戳按调用窗口校验后归一化）。
- `python cpp/tests/differential_phase2d.py`：阶段 2d 差分脚本，直接通过 `ctypes` 对 `diting-dns-config-core` 的 `DDC1` 二进制 wire FFI 做逐字节比对，覆盖 tunnel/server 文档生成、providers/upstreams 全部操作、截断与尾部垃圾、边界值及 800 组确定性变异/随机载荷（共 2,959 组；辅助载荷构造在 `cpp/tests/phase2d_diff_support.py`；同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase2e.py`：阶段 2e 差分脚本，通过 JVM 对 `diting-log-core` 的 69 个 JNI 入口做 1,609 组调用与 Rust 参考 DLL 输出比对（覆盖日志行分类、保留策略、统计/速率、流量、健康、归因、队列、运行时事件、抓取、存储与镜像；`trafficTake` 包名顺序按字典序规范化；同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase2f.py`：阶段 2f 差分脚本，通过 `ctypes` 对 `diting-outbound-proxy-core` 的 `DOP1` C ABI（675 组）与 JVM 对 5 个 JNI 入口（213 组）做 888 组调用与 Rust 参考 DLL 输出比对（覆盖 IP 合法/非法形式、Go 风格 lower/trim、Unicode 空白、畸形 JSON/BOM/孤立代理项、UID 解析边界、配置字段类型回退、校验顺序与 FFI 边界；同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase2g.py`：阶段 2g 差分脚本，通过 JVM 对 `diting-probe-core` 的 10 个 `ProbeNative` JNI 入口做 9,003 组调用与 Rust 参考 DLL 输出逐字节比对（覆盖主机清理/IP 判定、DNS 查询线格式、应答解析含压缩指针/循环/边界与畸形 wire、ping/trace 正则与数值解析 fuzz、latency 任意 f64 bits/NaN/Inf；同样需要迁移前的 Rust 参考 DLL）。
- `python cpp/tests/differential_phase3.py`：阶段 3 差分脚本，按 store → core → import 顺序覆盖 `diting-rule-store-core`（`DRS1` C ABI）、`diting-rule-core`（C ABI parse/stream/search + 11 个 JNI 入口）与 `diting-rule-import-core`（`DRI1` C ABI + `RuleImportNative` JNI，并比较执行后 SQLite 逻辑表内容与结果文件），共 1,206 组检查；同样需要迁移前的 Rust 参考 DLL。
