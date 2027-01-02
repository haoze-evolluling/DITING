# DITING Rust 内核迁移现代 C++ 排查与可行性分析

> 基线：`main` 分支 `28c9031a`（2027-01-02）。本文为静态排查与方案评估；LOC、测试数、导出符号数均来自源码统计，本次未执行全量构建与测试。

## 1. 结论摘要

- 项目 Rust 代码由三部分组成：Android 工作区 27 个 crate（46,226 行）、开发验证 4 个 crate（4,493 行）、共享内核仓库 `DITING-Engine`（固定 rev `fb13cd5`，29 个 crate，86,014 行），合计约 136,733 行（含测试代码）。
- 运行时只有一个产物 `libditing_native.so`（arm64-v8a / x86_64，LTO，`opt-level = "s"`），其中包含隧道引擎 JNI 门面与全部 UI 侧内核。UI 侧内核分两种边界：
  - 19 个 crate 暴露 C ABI 符号（多数为 `*_abi_version` / `*_alloc` / `*_free` / `*_call`，8 字节 magic + ABI 头 + JSON body），供 Dart `dart:ffi` 调用；
  - 9 个 crate 暴露 `Java_com_haoze_*` JNI 符号（`outbound-proxy`、`rule-core`、`rule-import` 同时具备两种边界），供 Kotlin 调用。
- 自主筛选出的 3 个优先迁移功能单元：
  1. **订阅与定时调度内核**：`diting-subscription-core` + `diting-schedule-core`，2,545 行、49 个 Rust 测试、8 个 C ABI 导出。作为 C++ 工具链、JSON ABI 与 Dart FFI 的首个端到端试点。
  2. **VPN 配置与看门狗内核**：`diting-vpn-config-core`，1,284 行、29 个 Rust 测试、10 个 JNI 导出。用于打通 C++ JNI 边界，覆盖安全关键的 VPN 路由计划与看门狗状态机。
  3. **备份与恢复内核**：`diting-backup-core`，3,552 行、52 个 Rust 测试、5 个 C ABI 导出。当前体量最大、测试最充分的独立纯数据内核，直接关系用户数据完整性与凭据脱敏。
- 三个单元合计 7,381 行（约占 Android 工作区 Rust 的 16.0%）、4 个 crate、130 个 Rust 测试；不依赖异步运行时、网络、TLS、SQLite 或跨仓库内核 crate，仅依赖 `diting-ffi-core` 的通用 FFI 辅助与 `serde_json`，可在 C++ 公共层一次性替代。
- 暂不选择引擎（`diting-engine` + `DITING-Engine`）、规则内核（`diting-rule-core`）、日志内核（`diting-log-core`）与 DNS 配置内核（`diting-dns-config-core`）作为首批：它们分别受制于 tokio/hyper/rustls/smoltcp 生态、跨仓库 `diting-policy-core` 与 DTRI 字节兼容、69 个 JNI 导出面、跨仓库 `diting-config-core` 耦合，风险与工作量不在同一量级。
- 推荐技术路线：**以 C++23 为基线**（NDK 28.2 的 Clang 19 已提供 `<expected>`、`<span>`、`<format>`、`<print>`、`<ranges>` 等头文件；宿主 GCC 16.2 可用；C++26 在 NDK Clang 19 尚不完整）；CMake + NDK 构建；`nlohmann::json` 封装作为首期 JSON 层；最终链接由 NDK clang++ 主导（Rust 以 staticlib 参与），避免 Rust cdylib 的导出白名单隐藏 C++ 符号；所有 C ABI/JNI 入口 `noexcept` 并捕获全部异常；以 RAII、标准容器、边界检查、ASan/UBSan、libFuzzer 与 Rust 差分测试保障功能一致与内存安全。
- 需要确认的关键决策：最终链接方案（推荐方案 A）、JSON 库（推荐 nlohmann/json）、C++ 标准基线（推荐 C++23）、以及 `DITING-Engine` 跨仓迁移节奏。

## 2. 排查范围与现状

### 2.1 构建与运行时链路

| 环节 | 现状 |
| --- | --- |
| 原生构建 | `rust/build_android.py` 调用 `cargo build -p diting-native --release --target aarch64-linux-android / x86_64-linux-android`，由 NDK 的 API 28 clang 包装器链接，拷贝 `libditing_native.so` 到 `jniLibs/<abi>/`，用 `llvm-nm` 校验 `REQUIRED_NATIVE_EXPORTS`，并清理旧库。 |
| 聚合方式 | `diting-native` 仅依赖 `diting-engine` 与 `diting-kernels`；`diting-kernels` re-export 24 个 Android 内核以及来自 `DITING-Engine` 的 `diting-services-core`、`diting-response-core`。Rust `#[no_mangle]` 符号由同一个 cdylib 统一导出。 |
| Dart 侧 | `android/app/lib/data/db/kernel_core.dart` 的 `KernelCore` 加载 `${symbolBase}_abi_version` 并校验 ABI；调用时用 `alloc` 分配输入缓冲、调用入口、读取 8 字节头（little-endian magic + ABI）并解析 JSON body、最后用 `free` 释放。Android 固定加载 `libditing_native.so`；桌面端按 `lib<symbolBase>.so` / `<symbolBase>.dll` / `lib<symbolBase>.dylib` 查找，并支持 `DITING_<SYMBOL_BASE>_LIB` 环境变量指定路径。 |
| Kotlin 侧 | `VpnPlanNative`、`VpnWatchdogNative`、`LogNative`、`RuleIndexNative`、`RuleSnapshotNative`、`RuleImportNative`、`ProbeNative`、`OutboundProxyNative`、`NotificationNative`、`EventNative`、`Engine` 等通过 `System.loadLibrary("diting_native")` 加载并声明 `external fun`；符号名固定为 `Java_com_haoze_...`。 |
| 验证 | `rust/verify.py` 执行 `cargo fmt --check`、`cargo clippy --all-targets -- -D warnings`、`cargo test`、`DITING-Engine` 的 fmt/clippy/test；可选 `--engine`、`--dart`（Flutter 测试文件）、`--smoke`（10 组 JVM 冒烟）、`--android`。 |
| 本机工具链 | NDK 28.2.13676358（Clang 19.0.1，含 CMake toolchain、`libc++_static.a`、`libc++_shared.so`）与 NDK 27.0.12077973；宿主 `g++ 16.2.0`（MinGW UCRT）、CMake 4.4.4、Ninja；Flutter 3.50.3、JDK 21；Rust 1.100.1（host `x86_64-pc-windows-msvc`）。 |

### 2.2 Android 工作区 crate 清单（27 个，46,226 行）

> 缩写：`ffi` = `diting-ffi-core`（DITING-Engine，672 行），`json` = `serde_json`，`jni` = `jni 0.22`。LOC 含测试文件，不含 `target/`。

| crate | LOC | 测试 | 边界/导出 | 依赖 | 职责摘要 | 迁移分层 |
| --- | ---: | ---: | --- | --- | --- | --- |
| `diting-engine` | 7,569 | 96 | JNI 68 | DITING-Engine 7 个 crate、jni、json、libc | Android JNI 与 TUN 门面，封装 `diting-runtime` | 第四期 |
| `diting-rule-core` | 7,528 | 117 | C ABI 11 + JNI 11 | ffi、jni、serde、json、`diting-policy-core` | 规则解析/索引/DTRI/快照/流式解析 | **已完成（阶段 3）** |
| `diting-log-core` | 6,582 | 112 | JNI 69 | ffi、jni | 日志行、队列、统计、流量、健康、保留、抓取、崩溃、镜像 | **已完成（阶段 2e）** |
| `diting-backup-core` | 3,552 | 52 | C ABI 5 | ffi、json | 15 组备份导出与导入合并计划 | **入选③** |
| `diting-dns-config-core` | 3,143 | 52 | C ABI 7 | ffi、json、`diting-config-core` | DNS 配置文档、服务商、上游、引导 | **已完成（阶段 2d）** |
| `diting-log-query-core` | 2,498 | 37 | C ABI 4 | ffi、json | 日志 SQL 计划、行映射、派生、分类、概览 | **已完成（阶段 2b）** |
| `diting-rule-store-core` | 2,295 | 27 | C ABI 5 | ffi、json | 规则行映射、唯一键、导入计划、孤儿清理 | **已完成（阶段 3）** |
| `diting-probe-core` | 1,810 | 36 | JNI 10 | `diting-dns-wire`、jni、regex | 主机清理、DNS 查询线格式、应答解析、ping/trace 算术 | **已完成（阶段 2g）** |
| `diting-agent-core` | 1,792 | 38 | C ABI 8 | ffi、base64、serde、json、regex | AI 剪贴板识别、密钥掩码、提示词、流量摘要、API 协议 | **已完成（阶段 2b）** |
| `diting-subscription-core` | 1,400 | 21 | C ABI 4 | ffi、json、`diting-schedule-core` | 订阅 URL/镜像/模型/下载策略/健康/调度 | **入选①** |
| `diting-vpn-config-core` | 1,284 | 29 | JNI 10 | ffi、jni、json | VPN 路由计划、启动默认、看门狗 | **入选②** |
| `diting-schedule-core` | 1,145 | 28 | C ABI 4 | ffi、json | 间隔/每日/隔日/cron/窗口/暂停调度 | **入选①** |
| `diting-ip-quality-core` | 696 | 16 | C ABI 4 | ffi、json | IP 质量探测体、来源回复、分类、摘要 | **已完成（阶段 2a）** |
| `diting-rule-import-core` | 648 | 0 | C ABI 4 + JNI 1 | ffi、json、jni、rusqlite、rule-core、rule-store | 订阅导入解析 + 入库事务（bundled SQLite） | **已完成（阶段 3）** |
| `diting-outbound-proxy-core` | 590 | 10 | C ABI 4 + JNI 5 | ffi、jni、json、`diting-proxy-core` | 出站代理校验、归一化、包名→UID | **已完成（阶段 2f）** |
| `diting-netprofile-core` | 559 | 12 | C ABI 4 | ffi、json | 网络档案匹配与解析 | **已完成（阶段 2a）** |
| `diting-cleanup-core` | 422 | 8 | C ABI 4 | ffi、json | 数据清理目录、WHERE、偏好键、动作顺序 | **已完成（阶段 2a）** |
| `diting-rule-version-core` | 416 | 11 | C ABI 4 | ffi、json | 规则版本差异与记录 | **已完成（阶段 2a）** |
| `diting-recognition-core` | 368 | 9 | C ABI 4 | ffi、json | 赞助名单校验、缓存键、头像接受 | **已完成（阶段 2a）** |
| `diting-app-update-core` | 362 | 9 | C ABI 4 | ffi、json | 版本比较、Release 解析、HTTP 状态分类 | **已完成（阶段 2a）** |
| `diting-notification-core` | 344 | 9 | JNI 3 | jni、json | 通知文案、统计项、速率文本 | **已完成（阶段 2c）** |
| `diting-hit-core` | 341 | 6 | C ABI 4 | ffi、json | 命中计数器 | **已完成（阶段 2a）** |
| `diting-captive-core` | 338 | 11 | C ABI 4 | ffi、json | Captive Portal 检测评估 | **已完成（阶段 2a）** |
| `diting-leak-core` | 296 | 10 | C ABI 4 | ffi、json | DNS 泄漏检测评估 | **已完成（阶段 2a）** |
| `diting-event-core` | 215 | 3 | JNI 2 | jni、json | 自动化事件 schema | **已完成（阶段 2c）** |
| `diting-kernels` | 35 | 0 | C ABI 1 | 24 个 path 依赖 + 2 个 engine git 依赖 | 聚合 re-export | 构建胶水 |
| `diting-native` | 11 | 0 | C ABI 1 | `diting-engine`、`diting-kernels` | 最终 cdylib | 构建胶水 |

### 2.3 DITING-Engine 依赖清单（固定 rev `fb13cd5`，29 个 crate，86,014 行）

| crate | LOC | 职责/关键依赖 |
| --- | ---: | --- |
| `diting-runtime` | 28,811 | 隧道运行时、DNS 管道、MITM、代理与网络栈；tokio、hyper、hyper-util、rustls、tokio-rustls、smoltcp、async-compression、x509/der、regex 等 |
| `diting-engine-core` | 6,780 | 引擎编排、配置与日志核心；tokio、hyper-util、rustls、serde/json、diting-* 核心 |
| `diting-dns-wire` | 5,624 | DNS 线格式编解码 |
| `diting-dns-core` | 3,705 | DNS 解析管道；依赖 dns-wire、config-core、gate、go-compat |
| `diting-mitm-core` | 3,697 | HTTPS 检查过滤与主机范围 |
| `diting-policy-core` | 3,460 | 规则策略与快照；regex、serde、serde_json |
| `diting-sniffer-core` | 3,142 | 协议嗅探 |
| `diting-dns-cache-core` | 3,106 | 64 分片 LRU DNS 缓存 |
| `diting-resolver-core` | 2,755 | 解析器调度与竞速 |
| `diting-cosmetic-core` | 2,322 | 页面元素/脚本注入规则 |
| `diting-telemetry-core` | 2,058 | 遥测、日志与统计 |
| `diting-cert-core` | 1,815 | 证书生成；base64、der、ecdsa、p256、rand、sec1、sha2、x509-cert |
| `diting-upstream-core` | 1,743 | 上游传输（DoH/DoT/UDP/TCP） |
| `diting-config-core` | 1,733 | 配置文档、模式与协议枚举 |
| `diting-safebrowsing-core` | 1,682 | 安全浏览；psl、sha2 |
| `diting-proxy-core` | 1,659 | 出站拨号；base64 |
| `diting-ratelimit-core` | 1,643 | 按应用速率限制 |
| `diting-request-core` | 1,620 | HTTP 请求改写规则 |
| `diting-dns64-core` | 1,569 | DNS64 合成 |
| `diting-bootstrap-core` | 1,482 | 引导解析 |
| `diting-flow-core` | 1,097 | 连接流跟踪 |
| `diting-go-compat` | 1,088 | Go 兼容的格式化/正则辅助；regex |
| `diting-gate-core` | 950 | 放行/门控判定 |
| `diting-ffi-core` | 672 | FFI 公共辅助：`respond`/`input_at`/`HandleRegistry`/`guard` |
| `diting-connlog-core` | 566 | 连接日志 |
| `diting-name-core` | 426 | 域名工具 |
| `diting-services-core` | 388 | 服务配置（C ABI JSON，被 kernels re-export） |
| `diting-response-core` | 251 | 响应处理（C ABI JSON，被 kernels re-export） |
| `diting-payload-core` | 170 | JSON payload 读取辅助 |

### 2.4 开发验证 crate（4 个，4,493 行）

| crate | LOC | 用途 |
| --- | ---: | --- |
| `diting-corpus` | 1,428 | 跨 crate 语料与契约夹具（DNS 应答、MITM 交换、契约文档） |
| `diting-tun-spike` | 1,304 | TUN 验证与 JNI 冒烟 |
| `diting-mitm-spike` | 901 | MITM 验证（hyper/rustls/x509） |
| `diting-netstack-spike` | 860 | smoltcp 网络栈验证 |

### 2.5 依赖与风险面统计

- `rust/Cargo.lock` 含 234 个包；`DITING-Engine/Cargo.lock` 含 185 个包。
- 重依赖集中在引擎：`tokio`（full）、`hyper`（client/server、http1/http2）、`hyper-util`、`rustls 0.23` + `ring`、`tokio-rustls`、`smoltcp 0.14`、`rusqlite 0.36`（bundled）、`x509-cert`/`der`/`ecdsa`/`p256`/`sec1`/`sha2`、`async-compression`、`regex`、`base64`；UI 侧内核普遍只用 `serde_json` 与 `diting-ffi-core`。
- 工作区源码中 `unsafe` 出现 136 次、分布在 24 个文件，主要用于 FFI 边界（`from_raw_parts`、`Box::from_raw`、`HandleRegistry`、JNI 字符串/数组）。纯逻辑层的 Rust 安全优势明显；迁移到 C++ 后必须用 RAII、标准容器与边界检查承接这些手写边界。
- 边界面统计：19 个 crate 暴露 C ABI；9 个 crate 暴露 JNI（`diting-engine` 68、`diting-log-core` 69、`diting-rule-core` 11、`diting-probe-core` 10、`diting-vpn-config-core` 10、`diting-outbound-proxy-core` 5、`diting-notification-core` 3、`diting-event-core` 2、`diting-rule-import-core` 1）。
- 跨 crate 耦合：`subscription → schedule`；`rule-import → rule-core + rule-store + rusqlite`；`dns-config → diting-config-core`；`rule-core → diting-policy-core`；`probe → diting-dns-wire`；`outbound-proxy → diting-proxy-core`；`engine → 7 个 DITING-Engine crate`；`kernels → services/response`。
- `serde_json` 未启用 `preserve_order`（`cargo tree -e features -i serde_json --offline` 仅见 `default`/`std`），因此 JSON 对象按 key 字典序输出（`BTreeMap`），与 `nlohmann::json` 默认 `std::map` 顺序一致；这是后续 JSON 兼容性的重要基线。

## 3. 筛选方法与候选评分

评分维度：

1. **边界清晰**：导出符号少且契约稳定（C ABI JSON 或 JNI），调用方可零改动切换。
2. **逻辑纯度**：不涉及 async、网络、TLS、SQLite 或少量文件 I/O；纯计算/纯 JSON 变换优先。
3. **独立可迁**：除 `diting-ffi-core` 外不依赖其他 Rust crate；若有内部依赖则能作为一个整体迁移。
4. **测试保障**：Rust 单测、语料夹具、Dart 测试或 JVM 冒烟覆盖充分，便于差分验证。
5. **改造价值**：删除的 Rust 行数与依赖、性能/安全收益、对“全面替换”的铺路价值。
6. **规模与风险**：LOC、导出面数量、行为兼容难点。

| 候选 | LOC | 测试 | 边界 | 主要耦合 | 价值 | 可行性 | 结论 |
| --- | ---: | ---: | --- | --- | --- | --- | --- |
| 订阅 + 调度 | 2,545 | 49 | C ABI 8 | 仅 ffi、json；内部互依已合并 | 中高 | 高 | **入选①** |
| VPN 配置 + 看门狗 | 1,284 | 29 | JNI 10 | 仅 ffi、jni、json | 高 | 高 | **入选②** |
| 备份与恢复 | 3,552 | 52 | C ABI 5 | 仅 ffi、json | 高 | 中高 | **入选③** |
| 日志查询 | 2,498 | 37 | C ABI 4 | 仅 ffi、json | 高 | 中高 | 备选④（第二期首选） |
| 日志内核 | 6,582 | 112 | JNI 69 | ffi、jni | 很高 | 中 | 第二期 |
| 规则内核 | 7,528 | 117 | C ABI 11 + JNI 11 | `diting-policy-core`、jni | 很高 | 中低 | 第三期 |
| DNS 配置 | 3,130 | 52 | C ABI 7 | `diting-config-core` | 高 | 中 | 第三期 |
| 规则存储/导入 | 2,943 | 27 | C ABI + JNI | `rusqlite`、rule-core、rule-store | 中高 | 中低 | 第三期 |
| 探测内核 | 1,810 | 36 | JNI 10 | `diting-dns-wire`、regex | 中 | 中 | 第三期 |
| 引擎（含 DITING-Engine） | 93,583 | 96+ | JNI 68 | tokio/hyper/rustls/smoltcp 等 | 最高 | 低 | 第四期 |

**选择说明**：

- 入选①把 `diting-schedule-core` 与其唯一仓库内调用方 `diting-subscription-core` 合并为一个功能单元。`subscription-core/src/schedule.rs` 直接调用 `diting_schedule_core::evaluate`；只迁 `schedule-core` 会留下 Rust↔C++ 混合垫片，违背“彻底移除 Rust”的目标。两者合计仍是低风险纯逻辑。
- 入选②是当前最小的 JNI 内核，却完整覆盖 JNI 字符串、字节数组、句柄注册表与线程安全语义，是后续 `log-core`（69 个 JNI 导出）与引擎（68 个 JNI 导出）的必要预演。
- 入选③是当前最大的独立纯数据 crate（不含耦合内核），测试最多（52 个），且承担备份/恢复的数据完整性与凭据脱敏职责；迁移它可同时验证 JSON 序列化兼容性与文件 I/O 边界。
- `diting-log-query-core` 列为备选④：同样纯逻辑、37 个测试，但 SQL 字符串与中文 LIKE 模式需要逐字节对齐，且其调用频次高、SQLite 执行占主导，性能收益不如安全/一致性收益直接，适合紧随三个单元之后。

## 4. 入选单元①：订阅与定时调度内核

### 4.1 功能范围与调用链

- **`diting-subscription-core`**（1,400 行，21 个测试）：纯决策内核，处理 17 个 JSON op：
  - URL：`url.validate`、`url.name`、`url.lines`、`url.build`、`url.normalize`（镜像模板占位符 `{url}`、`{urlEncoded}`、`{scheme}`、`{host}`、`{path}`、`{pathAndQuery}`，并按 Java `URLEncoder` 拼写编码）；
  - 模型：`model.records`、`model.groups`、`model.items`、`prepare.add`、`prepare.edit`、`prepare.mirror`（行默认值、编辑表单、导入状态）；
  - 下载策略：`fetch.targets`、`fetch.verdict`、`fetch.headers`（镜像回退、响应判定、请求头）；
  - 健康：`health.classify`、`health.summary`；
  - 调度：`schedule.evaluate`（转发到 `diting-schedule-core`）。
- **`diting-schedule-core`**（1,145 行，28 个测试）：注入时钟的纯调度内核，处理 `schedule.evaluate` 与 `schedule.rules`：
  - 节奏：`interval`、`daily`、`every_other_day`、`cron`（5 字段解析，支持列表、范围、步长，星期 0–7 归一）、`window`（支持跨午夜）、`pause`；
  - 时间换算：Howard Hinnant 民用历算法，`split` 使用 `div_euclid`/`rem_euclid`，`epoch_ms` 饱和运算；cron 搜索上界 `366 * 24 * 60 * 5` 分钟；边界处用 `i128` 避免溢出；
  - `evaluate_rules(now_ms, document)`：遍历规则、注入 `schedule/nowMs/nowDay/records`、聚合 `due`、最小 `nextDueAt` 与 `windowActive`。
- **边界**：两 crate 各自导出 4 个 C ABI 符号：`*_abi_version`、`*_alloc`、`*_free`、`*_call`；magic 分别为 `DSC1`、`DSC2`，ABI 版本 1；响应为 8 字节头 + JSON。
- **调用方**：Dart `RustSubscriptionCore`（magic `0x31435344`，加载 `libditing_native.so` 或桌面 `diting_subscription_core` 库）与 `AutoUpdatePlan`（`android/app/lib/state/auto_update_schedule.dart`，通过 `schedule.evaluate` 计算订阅自动更新）；Rust 侧仅 `diting-subscription-core` 依赖 `diting-schedule-core`，无其他调用方。
- **测试**：Rust 单测 49 个；`diting-subscription-core/tests/corpus.rs` 读取 `tests/fixtures/url.json`、`model.json` 做表驱动校验；Dart 侧有 `subscription_test.dart`、`subscription_update_test.dart`、`subscription_health_test.dart`、`subscription_update_mode_test.dart`、`subscription_deeplink_test.dart`、`subscription_size_limit_test.dart`、`subscription_mode_import_test.dart` 以及 `app_update_test.dart` 的调度计划用例。

### 4.2 改造价值

- 一次移除 2 个 crate、2,545 行 Rust 与 8 个 C ABI 导出；消除 `subscription → schedule` 的跨 crate 依赖，之后可直接从工作区与 `diting-kernels` 删除两者。
- 作为第一个落地单元，完整验证：CMake/NDK 交叉编译、C++23 标准库、JSON 兼容层、C ABI 缓冲所有权、Dart FFI 路径、`verify.py --dart` 与桌面测试库命名/环境变量、差分测试框架与符号导出校验。后续单元可直接复用这套底座。
- 调度逻辑涉及 i64 极值、闰年、跨午夜窗口、cron 搜索边界，且当前 Rust 用 `i128`/`saturating_*` 规避溢出；C++ 若直接写有符号运算会触发 UB。迁移时以显式 `checked/saturating` 辅助函数统一处理，并配合 UBSan 与边界用例，可提升长期可维护性。
- 订阅 URL/镜像与 `URLEncoder` 兼容性面向用户输入，属于易被畸形输入触发的解析面；迁移后用 libFuzzer 覆盖，可系统性验证内存安全。

### 4.3 可行性与主要风险

- **可行性高**：无 I/O、网络、数据库、线程与异步；仅依赖 `serde_json` 与 `diting-ffi-core` 的 `respond`/`input_at` 辅助（C++ 公共层几十行即可等价实现）。
- **风险与对齐清单**：
  1. **JSON 数值语义**：Rust `Value::as_i64()` 对浮点数/超范围数返回 `None`；`payload::integer_or` 有默认值；`json!(now_ms)` 始终输出整数。C++ 封装需区分 int64/uint64/double，避免把 `1.0` 当整数或把大整数输出为浮点。
  2. **对象 key 顺序**：`serde_json` 默认 `BTreeMap` 字典序；`nlohmann::json` 默认 `std::map` 同样字典序，需保持不启用 `ordered_json`。
  3. **Unicode 语义**：Rust `trim()` 去除 Unicode 空白、`to_lowercase()`/`to_uppercase()` 为 Unicode 大小写映射；`subscription-core` 的 `model.rs`、`url.rs` 与测试均用到。C++ 不能只用 ASCII `isspace`/`tolower`，需实现 UTF-8 感知的 trim/大小写（至少覆盖 Rust 行为与测试夹具）。
  4. **整数溢出**：cron 搜索、`epoch_ms`、`saturating_*`、`i128` 除法；C++ 用 `__int128` 与饱和辅助函数，禁止裸有符号溢出。
  5. **动态 JSON 构造**：`evaluate_rules` 克隆规则对象并注入字段，需保持缺失字段/`null`/非字符串类型的跳过行为一致。
  6. **ABI 细节**：`alloc(0)` 返回 null；`free(null/0)` 无操作；无效 JSON/未知 op 返回 null 且 `out_len = 0`；`out_len == null` 时返回 null 且不写内存。

### 4.4 C++ 设计草案

- 目录：`cpp/kernels/schedule/{civil,cron,schedule,ffi}.cpp`、`cpp/kernels/subscription/{url,model,fetch,health,schedule,ffi}.cpp`，公共层 `cpp/common/{ffi_abi,json,unicode}.{h,cpp}`。
- 值语义与错误处理：`struct UrlParts`、`struct Rule`、`struct Plan`；`std::expected<T, Error>`；`std::string_view`/`std::span` 接收借入输入；输出统一构造到 `std::string` 后拷贝进 FFI 缓冲区。
- FFI 层：`extern "C"` 精确导出 8 个符号，全部 `noexcept`，内部 `try/catch (...)` 返回 null；复用公共 `ffi_abi` 实现 magic/ABI 头、alloc/free/respond 语义。
- 每个源文件控制在 1,000 行以内（遵循仓库规则），调度与订阅各自独立静态库，最终合并链接。
- 测试：将 49 个 Rust 单测与 `url.json`/`model.json` 夹具移植为 C++ 单测；新增属性测试（时间边界、闰年、cron 极值、Unicode 空白）；差分测试对比 Rust 基线与 C++ 输出；Dart 测试原样运行。

## 5. 入选单元②：VPN 配置与看门狗内核

### 5.1 功能范围与调用链

- **`diting-vpn-config-core`**（1,284 行，29 个测试）：
  - `route`（`route.rs` 124 行 + `route/cidr.rs` 308 行 + `route/tests.rs`）：`route_plan` 计算 VPN 地址（`10.0.0.2/30`、`fd00:abcd::2/64`）、DNS（`10.0.0.1`、`fd00:abcd::1`）、MTU 1400、`blocking=true`、路由列表与排除包列表；支持 IPv6/CLAT/DNS-only/绕过私有网段；对 IPv4/IPv6 CIDR 做解析、区间合并、差集，强制 DNS 主机路由（`/32`、`/128`），按 `(bits, start)` 排序，排除包去空、去重并追加自身包与代理包。
  - `start`（`start.rs` 37 行）：`start_defaults()` 返回 VPN 启动默认 JSON，其中 `outboundProxy` 是固定的紧凑 JSON 字符串（含 `protocol`、`port` 等字段顺序）。
  - `watchdog`（`watchdog.rs` 270 行）：四阶段状态机 `Inactive/Confirming/Occupied/Released`，事件 `None/Occupied/Released/UserDisconnect`，时序常量 `GRACE_MS=2000`、`CONFIRM_WINDOW_MS=15000`、`CONFIRM_POLL_MS=1000`、`WATCH_POLL_MS=5000`、`RELEASE_DEBOUNCE_MS=3000`；另含 `should_follow`、`reclaim_allowed`、`reconnect_decision`（返回码 0 Reconnect / 1 UserDisconnect / 2 NeedsConsent / 3 GiveUp）。
  - `jni_bridge.rs`（311 行）：10 个 JNI 导出：`VpnPlanNative.routePlan`、`startDefaults`；`VpnWatchdogNative.newHandle/free/start/evaluate/stop/shouldFollow/reclaimAllowed/reconnectDecision`。
- **调用方**：Kotlin `VpnPlanNative.kt`、`VpnWatchdogNative.kt`（`System.loadLibrary("diting_native")`），被 `VpnRouteConfig.kt`、`VpnBridgeBase.kt`、`FullTunnelEngineConfig.kt` 等 VPN 服务路径调用；JVM 冒烟位于 `rust/tools/vpn-plan-smoke/`（`VpnPlanNative.java`、`VpnWatchdogNative.java`），由 `verify.py --smoke` 执行。
- **JNI 契约细节**：
  - `routePlan` 接收布尔值与 5 个由 Kotlin 以 `"\n"` 拼接的字符串，返回 JSON 字符串或 null；Rust 侧 `split('\n')` 保留空片段（包括末尾空串），空包名在排除列表里跳过。
  - `startDefaults` 返回 JSON 字符串或 null。
  - 看门狗以 `jlong` 句柄操作：`newHandle` 返回非 0 句柄（失败返回 0）；`start` 返回 `GRACE_MS` 或 -1；`evaluate` 返回 9 字节 `jbyteArray`：`[event u8][next_delay_ms big-endian i64]`，无效句柄返回 null；`stop`/`free` 幂等；`shouldFollow`/`reclaimAllowed` 返回 `jboolean`（字符串读取失败返回 false）；`reconnectDecision` 返回 `jint`（字符串读取失败返回 -1）。

### 5.2 改造价值

- 用最小规模（1,284 行、10 个 JNI 导出）打通 C++ JNI 路径，提前暴露并固化 JNI 字符串转换、局部引用、异常处理、句柄注册表与线程安全方案，为 `log-core`（69 个 JNI 导出）与 `engine`（68 个 JNI 导出）铺路。
- 安全价值高：路由计划决定 VPN 接管范围、DNS 地址与排除包，CIDR 差集/合并或强制主机路由出错会导致流量泄漏、DNS 失效或路由环路；看门狗状态机决定 VPN 重连/释放时机，误判会影响用户网络体验。
- 移除 `jni` crate 在该内核的使用与 1,284 行 Rust；测试覆盖较充分（29 个单测 + 2 组 JVM 冒烟），迁移风险可控。

### 5.3 可行性与主要风险

- **可行性高**：纯计算，JNI 只做字符串/布尔/长整型/字节数组传递，无 Java 回调、无 Android Framework 调用。
- **风险与对齐清单**：
  1. **JNI UTF-16 → UTF-8**：Rust `JString::try_to_string` 按 UTF-16 解码为 UTF-8。C++ 应使用 `GetStringLength` + `GetStringChars`（或 `GetStringRegion`）读取 UTF-16 再转换，避免 `GetStringUTFChars` 的 modified UTF-8 在非 BMP 字符、嵌入 NUL 上的差异；读取失败时返回与 Rust 一致的 null/false/-1。
  2. **JNI 异常与局部引用**：所有入口 `noexcept` 并捕获异常；若 JNI 调用失败留下 pending exception，需按 Rust `resolve` 的默认值语义清理或返回默认值；局部引用用 RAII 管理，避免局部引用表溢出。
  3. **句柄注册表语义**：句柄非 0、单调递增（回绕跳过存活项）、存活期间不复用；已释放/伪造/负数句柄解析失败但不崩溃；`remove` 后已取出的对象仍可安全执行完（`shared_ptr` 保持生命周期）；注册表锁与对象锁分离，析构不在注册表锁内进行；`free` 幂等。Rust 实现位于 `diting-ffi-core/src/registry.rs`，可作为 C++ `HandleRegistry<T>` 的规格说明。
  4. **CIDR/IP 解析与显示**：Rust `Ipv4Addr`/`Ipv6Addr` 解析严格（IPv4 前导零拒绝、IPv6 压缩形式、IPv4-mapped 形式），显示按 RFC 5952；C++ `inet_pton`/`inet_ntop` 在 IPv4-mapped IPv6、前导零等细节上可能不同，建议实现独立解析/格式化器并用 Rust 测试与差分测试对齐。
  5. **128 位运算**：IPv6 区间使用 `u128`；C++ 用 `unsigned __int128`（Clang/GCC 支持），若桌面测试需要 MSVC 则需可移植 128 位封装。当前本机宿主为 MinGW g++ 16，推荐桌面构建统一使用 Clang/GCC。
  6. **看门狗字节协议与枚举值**：`Event` 判别值顺序与 9 字节大端编码必须逐字节一致；`reconnectDecision` 返回码保持一致。
  7. **`routePlan` 输入切分**：保留空片段的 `split('\n')`；排除包 `trim()` 为 Unicode 空白语义（至少与 Rust 一致）；列表排序与去重顺序保持一致。

### 5.4 C++ 设计草案

- 目录：`cpp/kernels/vpn/{cidr,route,start,watchdog,jni_bridge}.cpp`；公共层 `cpp/common/handle_registry.h`、`cpp/common/jni_util.{h,cpp}`。
- `HandleRegistry<T>`：`std::unordered_map<uint64_t, std::shared_ptr<T>>` + `std::mutex`；`get` 在锁内复制 `shared_ptr` 后释放锁；对象级互斥用 `struct WatchdogSlot { std::mutex mutex; Watchdog watchdog; }` 或 `Locked<T>` 包装；句柄从 1 开始，跳过 0 与存活句柄。
- JNI 桥：`extern "C" JNIEXPORT ... JNICALL Java_com_haoze_diting_...` 精确符号；RAII 封装 `JString`/`jbyteArray`；`evaluate` 用 `NewByteArray` + `SetByteArrayRegion` 写入 9 字节；所有函数 `noexcept`，异常转默认值。
- 核心逻辑与 JNI 解耦，核心函数用普通 C++ 单元测试覆盖；JNI 路径复用现有 `vpn-plan-smoke` 的 Java 测试，验证符号、参数顺序与返回值。
- 文件均小于 1,000 行；`watchdog.rs` 与 `jni_bridge.rs` 各自对应独立 C++ 源文件。

## 6. 入选单元③：备份与恢复内核

### 6.1 功能范围与调用链

- **`diting-backup-core`**（3,552 行，52 个测试）：15 个备份组（`providers`、`bootstrap`、`cache`、`outbound`、`subscriptions`、`domainRules`、`rewriteDomain`、`rewriteCname`、`addressRules`、`excluded`、`blocked`、`allowlist`、`httpInspection`、`appearance`、`system`），其中 5 个组需要数据库（订阅、域名规则、重写域名、重写 CNAME、地址规则）。
  - **导出**（`diting_backup_core_export`）：根据 `nowMs`、`groups`、`fields` 构建文档 `{format:"diting-backup", version:3, exportedAt, data, selection}`，返回 `content`/`included`/`counts`/`skipped`；若传入 `outputPath` 则把同样内容（2 空格缩进 pretty JSON + 末尾换行）写入文件并返回不含 `content` 的结果；缺失路径返回 `missingOutputPath`，写入失败返回 `writeFailed` + `detail`。`outbound` 组导出时脱敏：移除 `username`/`password` 并写入 `credentialsExcluded: true`。
  - **导入**（`diting_backup_core_import`）：校验信封（空、非 JSON、根非对象、非备份格式、缺版本、版本过新、缺 data），逐组合并 `content` 与 `current` 快照，输出执行计划 `{fatal, exportedAt, outcomes[{group, added, skipped, updated, error}], writes[{field, value}], ops[...], subscriptionCount}`；支持 `onlyGroups`、`hasDatabase`、`nowMs`。导入不直接操作数据库，只生成供 Dart 执行的写入/操作计划。
  - **边界**：5 个 C ABI 导出：`diting_backup_core_abi_version`、`alloc`、`free`、`export`、`import`；magic `DBK1`，ABI 版本 2；响应为 8 字节头 + JSON。
- **调用方**：Dart `RustBackupCore`（`android/app/lib/data/backup/rust_backup_core.dart`，magic `0x314b4244`，ABI 2，入口 `export`/`import`），被 `backup_exporter.dart`、`backup_importer.dart`、`backup_import_apply.dart` 使用。
- **测试**：Rust 52 个（`export.rs` 5、`export/values/tests.rs` 13、`import/tests.rs` 25、`value.rs` 4、`groups.rs` 2、`ffi.rs` 3）；Dart 侧 `backup_test.dart`（469 行，覆盖导出内容、凭据脱敏、信封错误、导入合并/跳过/更新、订阅计数等）、`backup_chunk_encoding_test.dart`、`rule_backup_restore_test.dart`。

### 6.2 改造价值

- 体量价值最大：3,552 行、52 个测试，是当前可直接独立迁移的最大纯数据 crate；移除后可显著缩减 UI 侧 Rust 的 `serde_json` DOM 操作面积。
- 数据完整性价值：备份/恢复涉及 15 组配置与规则的去重、合并、更新、计数与信封版本校验，任何字段遗漏或顺序偏差都会造成用户配置丢失或重复；凭据脱敏与信封校验还具有隐私/安全意义。
- 能力铺垫：迁移过程会固化 C++ JSON 解析/序列化与 `serde_json` 的兼容细则（排序、整数/浮点、pretty 输出、UTF-8 转义）、文件错误映射以及大 JSON 的内存/性能基线，为 `log-query-core`、`dns-config-core` 等 JSON 密集内核提供直接经验。

### 6.3 可行性与主要风险

- **可行性中高**：纯 JSON 变换 + 单个文件写入路径；无数据库执行、无网络、无线程、无 JNI；仅依赖 `diting-ffi-core` 与 `serde_json`。
- **风险与对齐清单**：
  1. **JSON 序列化兼容**：`serde_json` 对象 key 字典序（已确认未启用 `preserve_order`），pretty 为 2 空格缩进 + 换行；`export.rs` 测试要求写入文件内容与内联 `content` 完全一致，因此内联与落盘必须共用同一序列化函数。`nlohmann::json::dump(2)` 的缩进/空格/转义细节需与 `serde_json::to_string_pretty` 逐项对比；Dart 侧以 `jsonDecode` 解析，语义一致是底线，字节一致是加分项。
  2. **`config_signature` 的标量格式**：`value.rs` 对对象/数组/字符串以外的值使用 `Value::to_string()`（serde_json 紧凑格式），用于去重与更新判定；浮点格式（ryu 最短表示）与 `nlohmann` 可能不同，需对齐整数/浮点/布尔/null 的输出，或对这些字段使用整数/字符串并加差分测试。
  3. **Unicode 处理**：`trim()`、`to_lowercase()`/`to_uppercase()` 在 `value.rs`、`import/prefs.rs`、`import/rules.rs`、`import/settings.rs`、`export/values.rs` 多处使用；需 UTF-8 感知实现并与 Rust 行为一致（包括 `ß → SS` 这类展开）。
  4. **集合排序与去重**：`sorted_strings` 基于 `BTreeMap<String, ()>`，按 UTF-8 字节序排序并去重；C++ `std::set<std::string>` 默认比较与 Rust `String` 字节序一致，但需确认 `char` 符号比较按无符号字节语义。
  5. **错误 detail 文本**：`NotJson` 的 detail 来自 `serde_json` 错误字符串，`writeFailed` 的 detail 来自 `std::io::Error`；Dart 测试若只断言 kind/中文映射则无碍，需逐一核对测试后决定是否复刻文本。
  6. **15 组规则逻辑体量**：按 Rust 模块镜像拆分（`export.rs`/`export/values.rs`、`import.rs` + `import/{prefs,lists,rules,settings}.rs`），边移植边跑对应 Rust 测试，避免一次性重写后再排错。
  7. **内存占用**：大规则集备份会构造完整 JSON DOM；Rust 同样如此，但 C++ 需基准对比峰值内存，必要时对大列表采用预留/移动语义或后续流式优化。

### 6.4 C++ 设计草案

- 目录：`cpp/kernels/backup/{groups,value,export,export_values,import,import_prefs,import_lists,import_rules,import_settings,ffi}.cpp`；每个文件对应 Rust 模块，控制在 1,000 行以内。
- JSON 层：`nlohmann::json` + `diting::json` 封装（严格 UTF-8 解析、`as_i64` 语义、`trim`/大小写辅助、pretty 序列化）；错误用 `std::expected` 表达。
- 文件 I/O：`std::ofstream` 以二进制/UTF-8 写入，使用 `std::error_code` 映射 `missingOutputPath`/`writeFailed`；内联与落盘共用 `serialize()`。
- FFI：导出 5 个符号，保持 `DBK1` + ABI 2；缓冲区分配/释放与 `*_alloc`/`*_free` 对称；所有入口 `noexcept`。
- 测试：移植 52 个 Rust 单测；Dart `backup_test.dart` 等原样运行；新增导出→导入往返、幂等性、随机文档差分测试；大备份性能/内存基准对比 Rust。

## 7. 未入选重点单元及原因

- **`diting-log-query-core`（2,498 行，37 测试，C ABI 4）**：纯逻辑且测试充分，是第二期首选。暂不列入首批的原因是 SQL 计划字符串与中文 LIKE 模式需要逐字节对齐，且核心耗时在 SQLite 执行，C++ 收益主要是安全/一致性而非直接性能；在 JSON 兼容层与差分框架经前三个单元验证后迁移更稳妥。
- **`diting-log-core`（6,582 行，112 测试，JNI 69）**：价值很高且无 SQLite/网络依赖，但 69 个 JNI 导出、7 个句柄注册表、队列/统计/流量/健康/抓取/崩溃/镜像多个子域，规模较大。应在 VPN 单元验证 JNI 方案后拆分迁移。
- **`diting-rule-core`（7,528 行，117 测试，C ABI 11 + JNI 11）**：规则解析、DTRI 二进制索引、快照、流式解析，且依赖 `diting-policy-core`（3,460 行）与 Kotlin/JVM 参考写入器 `rust/tools/dtri-reference/DTRIReference.java` 的字节级兼容；需要与共享内核仓库协同，列为第三期。
- **`diting-dns-config-core`（3,130 行，52 测试）**：依赖 `diting-config-core` 的 `mode`/`protocol` 与配置模型，单独迁移需跨仓或复制类型，列为第三期。
- **`diting-probe-core`（1,810 行，36 测试，JNI 10）**：依赖 `diting-dns-wire`（5,624 行）的线格式与解析，列为第三期。
- **`diting-rule-store-core`（2,295 行）与 `diting-rule-import-core`（648 行，bundled `rusqlite`）**：前者是纯计划但 SQL/行映射细节多，后者依赖 rule-core/rule-store 与 SQLite 事务，适合在规则核心与 SQLite C API 方案确定后一起迁移。
- **`diting-engine` + `DITING-Engine`（7,569 + 86,014 行，JNI 68）**：最终目标的主体，但涉及 tokio 异步运行时、hyper HTTP/1+2、rustls/ring TLS、smoltcp 用户态 TCP/IP、x509/p256 证书、async-compression 等生态替代，属于独立的大型架构项目，必须最后做，并需与共享该仓库的桌面端协调。

## 8. 面向全面替换的分阶段路线图

```mermaid
flowchart LR
  P0["阶段 0<br/>C++23/CMake/链接方案<br/>JSON 与 FFI 公共层<br/>差分测试底座"] --> P1["阶段 1（本次入选）<br/>① 订阅+调度<br/>② VPN 配置+看门狗<br/>③ 备份与恢复"]
  P1 --> P2["阶段 2<br/>其余小 C ABI 内核<br/>日志查询/规则存储/日志内核<br/>通知/事件"]
  P2 --> P3["阶段 3<br/>耦合内核<br/>DNS 配置/探测/规则核心<br/>规则导入与 SQLite"]
  P3 --> P4["阶段 4<br/>数据面引擎<br/>diting-engine + DITING-Engine"]
  P4 --> P5["阶段 5<br/>移除 cargo/rustc 与<br/>DITING-Engine 依赖<br/>仅保留 libditing_native.so"]
```

- **阶段 0：底座与构建改造**（建议 3–5 人日）
  - 建立 `cpp/` 目录、CMake 工程与 NDK toolchain 配置；固定 C++23 与告警/加固编译选项；验证 `libc++_static` 链接进单一 `.so` 的体积与兼容性。
  - 实现公共层：`ffi_abi`（magic/ABI 头、alloc/free/respond）、`json` 封装、`unicode`、`handle_registry`、`jni_util`。
  - 落地方案 A 的链接链路：Rust `diting-native` 改为 `staticlib`（或新增 staticlib 目标），CMake/NDK clang++ 最终链接 `libditing_native.so`；用 version script/`--export-dynamic-symbol` 列出全部 `diting_*` 与 `Java_com_haoze_*` 导出；`build_android.py` 与 `verify.py` 增加 C++ 构建与符号校验步骤。
  - 先用一个最小 C++ ABI 符号打通 `libditing_native.so` → Dart `KernelCore` / JVM 冒烟，确认导出与加载无误。
  - 搭建差分测试与 fuzz 骨架：保留 Rust 参考库作为测试 oracle（仅测试/CI 使用，不进入发布路径），统一请求语料与规范化 JSON 比较器。
- **阶段 1：三个入选单元**（建议 2–4 周，按 ① → ② → ③ 顺序）
  - ① 订阅+调度：验证 C ABI/JSON/Dart 路径；删除 `diting-subscription-core`、`diting-schedule-core` 及 `diting-kernels` 中的引用。
  - ② VPN 配置+看门狗：验证 JNI 路径与 `verify.py --smoke`；删除 `diting-vpn-config-core`。
  - ③ 备份与恢复：验证大 JSON/文件 I/O 与 Dart 备份测试；删除 `diting-backup-core`。
  - 每个单元完成标准：Rust 单测全部移植并通过、Dart 相关测试通过、JVM 冒烟通过、差分/fuzz 无差异、`llvm-nm` 导出校验通过、arm64-v8a 与 x86_64 构建通过、无 ASan/UBSan 报告。
- **阶段 2：其余纯逻辑内核**（建议 4–8 周）
  - 先迁小体量 C ABI 内核：`app-update`、`captive`、`leak`、`hit`、`cleanup`、`recognition`、`rule-version`、`netprofile`、`ip-quality`、`agent`、`outbound-proxy`（注意 `diting-proxy-core` 依赖）、`log-query`。
  - 再迁 `rule-store-core` 与 `log-core`（按子域拆分：行/队列/统计/流量/健康/抓取/崩溃/镜像），复用 `HandleRegistry` 与 JNI 工具；`notification-core`、`event-core` 体量小，可穿插完成。
- **阶段 3：耦合内核与规则核心**（建议 8–16 周，视跨仓协调而定）
  - `diting-config-core` + `dns-config-core`；`diting-dns-wire` + `probe-core`；`diting-policy-core` + `rule-core`（保持 DTRI 与 Kotlin 参考写入器字节一致，运行 `dtri_golden` 与 `diting-corpus` 契约）；`rule-import-core` 用 SQLite C API（或轻量 RAII 封装）替换 bundled `rusqlite`。
  - 完成后 UI 侧 Rust 仅剩 `diting-engine` 门面与少量共享依赖。
- **阶段 4：数据面引擎**（多个月，独立立项）
  - 在 C++ 侧重建/替换：异步运行时（C++20/23 协程 + Asio 或自研 epoll 调度）、HTTP/1.1+HTTP/2（llhttp/nghttp2 或 Boost.Beast）、TLS 与证书（BoringSSL/OpenSSL 替换 rustls/ring/x509-cert/p256/der）、用户态 TCP/IP（lwIP 或自研替换 smoltcp）、压缩（zlib/zstd 替换 async-compression）、正则（RE2/自研替换 regex）、JSON 与日志/遥测。
  - 保持 68 个 JNI 入口与既有 Dart/Kotlin 契约；先迁移独立子模块（DNS 线格式、策略、缓存、代理、证书、MITM 过滤），再替换 runtime 与网络栈。
  - `DITING-Engine` 同时被桌面端使用，需决定：在 `DITING-Engine` 仓库内逐步引入 C++ 核心（两端共用），或新建独立 C++ 核心仓库；Android 侧只消费其产物。
- **阶段 5：收尾与退出标准**
  - `build_android.py`、`verify.py`、Gradle/APK 流程不再调用 `cargo`/`rustc`；删除 `rust/` 工作区、`Cargo.lock`、`DITING-Engine` git 依赖与所有 Rust 测试工具（保留等价 C++ 测试）。
  - 仅打包 `libditing_native.so`（加系统/Flutter 库）；导出符号与 `REQUIRED_NATIVE_EXPORTS` 对齐。
  - 全部 Dart 测试、JVM 冒烟、引擎契约/全隧道/MITM/传输/限速等测试在 C++ 实现上通过；差分测试与 fuzz 语料纳入 CI；ASan/UBSan（及设备侧 ASan/HWASan 可选）无报告。
  - 性能与体积基线：关键路径（DNS 解析、规则匹配、日志写入、调度、路由计划、备份）对比 Rust 基线无显著回退；APK 体积与运行时内存不超过约定预算（建议在阶段 0 冻结基线数据）。

## 9. 现代 C++ 标准、构建与内存安全规范

### 9.1 标准与编译器

- **基线：C++23（`-std=c++23`）**。依据：NDK 28.2 的 Clang 19.0.1 已提供 `<expected>`、`<span>`、`<format>`、`<print>`、`<ranges>`、`<bit>`、`<atomic>`、`<shared_mutex>` 等头文件，并带 `libc++_static.a`/`libc++_shared.so`；宿主 GCC 16.2 支持 C++23。C++26 在 GCC 16 仅部分可用，在 NDK Clang 19 尚不完整，不宜作为生产基线；后续升级 NDK（Clang 20/21+）后再评估 C++26 特性（如静态反射、契约、`std::execution`）。
- 可选能力用特性测试宏门控（`__cpp_lib_expected`、`__cpp_lib_format` 等）；Android API 28 与 `minSdk` 对齐。
- 编译选项建议：`-std=c++23 -fPIC -fvisibility=hidden -Wall -Wextra -Wpedantic -Werror -Wconversion -Wsign-conversion -Wshadow -Wnon-virtual-dtor -fstack-protector-strong -D_FORTIFY_SOURCE=2`；release 使用 `-Os -flto`（对齐 Rust `opt-level = "s"`、`lto = true`、`codegen-units = 1`、`strip = "symbols"`）。
- 内部保留异常与 RTTI（JSON 库与标准库需要），但**所有 C ABI/JNI 入口必须 `noexcept` 并在入口捕获全部异常**，等价于 Rust 的 `catch_unwind`/`resolve` 默认值语义；热点解析路径优先使用不抛异常的 API 与 `std::expected`。

### 9.2 构建与链接方案

| 方案 | 做法 | 优点 | 缺点 |
| --- | --- | --- | --- |
| **A（推荐）CMake/NDK clang++ 主导最终链接** | Rust 以 `staticlib` 编译剩余内核；CMake 编译 C++ 静态库；NDK clang++ 链接 `libditing_native.so`，用 version script 或 `--export-dynamic-symbol` 列出全部 `diting_*`/`Java_com_haoze_*` 导出，`--gc-sections` + LTO + `-Os` | 彻底规避 Rust cdylib 导出白名单问题；Rust 占比降到 0 时无需再改架构；符号与 LTO 可控；`llvm-nm` 校验直接复用 | 阶段 0 需改 `build_android.py`/`verify.py` 与链接脚本；需处理 Rust staticlib 的链接依赖与裁剪 |
| B（过渡最快）cargo 继续最终链接 | `diting-native` 保持 cdylib，通过 `build.rs`/`RUSTFLAGS` 链接 C++ 静态库，并为每个 C++ 导出加 `--export-dynamic-symbol` 等参数 | 现有 `build_android.py` 主流程改动小 | Rust cdylib 在 Android/Linux 使用 version script 限制导出符号，C++ 符号默认被隐藏，需要逐符号维护导出参数，脆弱且最终仍要切到 A |
| C（隔离最快）独立 C++ `.so` | C++ 内核编译为 `libditing_kernels_cpp.so`，Dart/Kotlin 额外加载 | Rust/C++ 完全解耦、可并行构建 | 违背当前“单一合并库 + 单一 LTO”设计；APK 多一个 `.so`；Dart `KernelCore`、Kotlin `System.loadLibrary`、`verify.py`/`build_android.py` 均需改动；不推荐长期使用 |

推荐 **方案 A**，并在阶段 0 用一个最小导出符号做链接/加载验证。桌面测试库需保持 `KernelCore` 可发现的命名（如 `diting_subscription_core.dll` / `libditing_subscription_core.so`），或通过 `DITING_<SYMBOL_BASE>_LIB` 环境变量注入路径。

### 9.3 公共基础设施设计

- `cpp/common/ffi_abi`：统一实现 8 字节头（little-endian magic + ABI）、`respond`（成功写入长度与缓冲区、失败写 0 并返回 null、`out_len == null` 返回 null）、`alloc`/`free`（`alloc(0)` 返回 null、`free(null/0)` 无操作）。缓冲区建议用 `std::malloc`/`std::free` 或 `new[]`/`delete[]` 配对，必须与对应 `*_free` 一致；由于 Dart 传入精确长度，`free(ptr, size)` 按原长度释放即可。
- `cpp/common/json`：封装 `nlohmann::json`，提供与 `serde_json` 对齐的辅助：严格 UTF-8 解析、无尾随非空白数据、对象字典序、`as_i64` 严格整数判定、整数/浮点输出区分、2 空格 pretty + 可选末尾换行、Unicode 感知 `trim`/大小写（UTF-8 解码 + 必要映射表；必要时后续替换为 ICU 或专用库）。
- `cpp/common/handle_registry`：模板化 `HandleRegistry<T>`，语义对齐 `diting-ffi-core/src/registry.rs`（非 0 句柄、回绕跳过、存活不复用、`shared_ptr` 延长生命周期、锁外析构、异常安全）。
- `cpp/common/jni_util`：RAII 封装 `JString`/`jbyteArray`/局部引用，UTF-16↔UTF-8 转换，异常检查与清理，统一默认返回值。
- `cpp/common/unicode`：UTF-8 编解码、Unicode 空白 trim、大小写映射（至少覆盖 Rust 标准库在项目输入上的行为，并用差分测试锁定）。

### 9.4 内存安全与未定义行为防护

- 所有权：禁止裸 `new`/`delete` 与拥有型裸指针；使用 `std::unique_ptr`/`std::shared_ptr`、`std::string`、`std::vector`、`std::map`/`std::unordered_map`；非拥有视图用 `std::string_view`/`std::span`，并保证生命周期不超过被引用对象。
- 边界与错误：对外部输入做长度/范围/UTF-8 校验；优先 `std::expected<T, Error>`；容器访问在需要时用 `.at()` 或显式检查；禁止将异常抛出 C ABI/JNI 边界。
- 整数与位运算：有符号溢出是 UB；实现 `sat_add`/`sat_sub`/`checked_add`/`checked_mul`，调度与 CIDR 使用 `__int128`/`unsigned __int128`（或可移植封装）；移位、对齐、别名遵循标准；必要时用 `std::bit_cast`。
- 并发：C ABI 内核保持无全局可变状态；JNI 内核的注册表用互斥锁保护，对象锁与注册表锁分离；静态对象使用函数局部静态或进程生命周期单例，避免卸载顺序问题。
- 静态与动态检查：`clang-tidy`（`bugprone-*`、`cppcoreguidelines-*`、`cert-*`）；宿主测试启用 `-fsanitize=address,undefined`（Windows MinGW 下 ASan 支持有限，建议在 Linux CI/容器执行 sanitizer 与 fuzz）；libFuzzer 覆盖 URL、CIDR、cron、JSON 信封与 op 分发；并发压力测试覆盖 `HandleRegistry`。
- JNI 专项：UTF-16 读取与转换、局部引用 RAII、`ExceptionCheck`/`ExceptionClear`、字节数组批量拷贝、失败路径返回与 Rust 一致的默认值。

### 9.5 测试、差分与性能验证

- **单元测试**：每个 C++ 模块对应移植 Rust 单测（49 + 29 + 52 = 130 个）；测试框架可选 GoogleTest/Catch2/doctest，优先 vendored 单头文件或离线可用方案。
- **契约测试**：Dart 测试与 JVM 冒烟原样运行，不修改断言；桌面通过环境变量或输出目录指向 C++ 库；Android 通过 `libditing_native.so` 验证。
- **差分测试**：过渡期在测试构建中保留 Rust 参考库；同一请求语料分别调用 Rust 与 C++，比较规范化 JSON（键排序、数值类型严格相等；能字节一致时优先字节比较）；语料来自 Rust 单测、Dart 夹具、边界值生成（i64 极值、闰年、跨午夜、Unicode 空白、非法 UTF-8、空/截断 JSON、超长字符串）与随机 op 序列。
- **Fuzz**：libFuzzer + ASan/UBSan 长跑；解析器类输入（URL、CIDR、cron、JSON 信封）优先。
- **性能与内存**：在阶段 0 冻结 Rust 基线（调度评估、路由计划、备份导出/导入、JSON 解析/序列化、库体积、冷启动）；C++ 版本逐项对比，关注 JSON 边界拷贝与 DOM 内存峰值；不达标时再引入 RapidJSON/simdjson 或流式处理。
- **符号与打包校验**：沿用 `llvm-nm` 校验必需导出；检查 APK 只包含预期 `.so`；`verify.py` 保留统一入口，逐步用 C++ 步骤替换 Rust 步骤。

## 10. 关键决策点与备选方案

以下方向需要确认后再进入实施（阶段 0 与阶段 1）：

1. **最终链接方案**
   - **方案 A（推荐）**：CMake/NDK clang++ 最终链接 Rust staticlib + C++ 静态库，version script 统一导出。长期最干净，避免 Rust cdylib 隐藏 C++ 符号；代价是阶段 0 需要改构建与验证脚本。
   - 方案 B：cargo 继续最终链接，`build.rs` 链接 C++ 静态库并逐符号导出。短期改动小，但导出参数脆弱，最终仍需迁移到 A。
   - 方案 C：C++ 独立 `.so`。隔离最快，但破坏单一合并库设计、增加 APK 体积与加载复杂度，不推荐作为长期方案。
2. **JSON 库**
   - **nlohmann/json（推荐首期）**：单头文件、动态 DOM 与 `serde_json::Value` 接近、`std::map` 顺序天然匹配、解析/序列化行为可控；体积与速度一般，但三个单元不在 JSON 吞吐瓶颈上。
   - RapidJSON：更快更小，但 DOM API 更繁琐、数值/UTF-8 细节需更多封装；可作为后续热点替换。
   - simdjson + 独立序列化库：解析最快，但只读 DOM、需额外序列化库，适合日志查询等热点，首期复杂度不划算。
   - glaze：现代反射风格、性能好，但生态与动态 JSON 语义匹配度需验证，适合作为中期优化选项。
3. **C++ 标准基线**
   - **C++23（推荐）**：NDK 28 Clang 19 与宿主 GCC 16 均完整支持核心与常用库特性，稳妥且现代。
   - C++26：宿主 GCC 16 部分可用，但 NDK Clang 19 不完整；除非立即升级 NDK 到 Clang 20/21+ 并验证 libc++，否则不建议作为基线。
   - C++20：最保守，但放弃 `<expected>`、`<print>`、`<ranges>` 等已可用能力，没有必要。
4. **共享内核 `DITING-Engine` 的迁移节奏**
   - **先 Android 专用 crate（推荐）**：本仓库内 27 个 crate 先逐步迁完，`DITING-Engine` 保持现状；风险最低，不阻塞当前仓库进展。
   - 同步迁移共享内核：在 `DITING-Engine` 仓库内引入 C++ 核心并与桌面端共用，或新建独立 C++ 核心仓库；需要跨仓库/跨端协调，建议在阶段 3 前单独立项评估。
5. **过渡期是否保留运行时双实现**
   - **仅测试/CI 使用 Rust oracle（推荐）**：生产只保留一个实现，符合现有“每个内核只有一个实现、缺失即硬错误”的设计原则；差分测试只在测试构建中链接 Rust 参考库。
   - 运行时构建开关切换 Rust/C++：便于灰度与回滚，但会产生两套实现与发布风险，且与现有设计原则冲突，不建议。

## 11. 数据口径

- LOC：`wc -l` 统计 `*.rs`，含测试文件，排除 `target/`；Android 工作区合计 46,226 行，开发验证 4,493 行，`DITING-Engine` rev `fb13cd5` 合计 86,014 行。
- 测试数：统计 `#[test]` 与 `#[tokio::test]`；C ABI 导出：`pub (unsafe) extern "C" fn`；JNI 导出：唯一 `Java_com_haoze_*` 符号。
- 依赖统计：根 `rust/Cargo.lock` 234 个包；`DITING-Engine/Cargo.lock` 185 个包；`serde_json` 特性通过 `cargo tree -e features -i serde_json --offline` 确认仅启用 `default`/`std`。
- 工具链实测：NDK 28.2.13676358 Clang 19.0.1、宿主 g++ 16.2.0、CMake 4.4.4、Flutter 3.50.3、Rust 1.100.1。
- 本次为静态排查，未运行 `cargo test`、`flutter test` 或 APK 构建；实施前应在阶段 0 复跑基线并记录性能/体积/内存数据。

## 12. 阶段 0 + 阶段 1 实施记录（已完成）

按已确认决策（方案 A：CMake/NDK clang++ 最终链接；nlohmann/json；C++23；先迁完本仓库 Android crate 再评估 DITING-Engine）完成三个入选功能单元的迁移：

### 12.1 落地内容

- **公共层**（`cpp/common/`）：`unicode`（UTF-8 校验/解码、Unicode 空白 trim、大小写映射表）、`json`（严格 UTF-8 解析、serde_json 兼容紧凑/pretty 输出、整数/浮点严格相等）、`ffi_abi`（8 字节头 + `alloc`/`free`/`respond`）、`handle_registry`、`jni_util`。
- **调度内核**（`cpp/kernels/schedule/`）：`civil`、`cron`、`schedule` 与 C ABI `diting_schedule_core_*`。
- **订阅内核**（`cpp/kernels/subscription/`）：`url`、`model`、`fetch`、`health`、`schedule` 包装与 C ABI `diting_subscription_core_*`。
- **VPN 配置内核**（`cpp/kernels/vpn/`）：`cidr`、`route`、`start`、`watchdog` 与 10 个 JNI 入口（`VpnPlanNative`、`VpnWatchdogNative`）。
- **备份内核**（`cpp/kernels/backup/`）：`groups`、`value`、`export`/`export_values`、`import`/`import_lists`/`import_prefs`/`import_rules`/`import_settings` 与 C ABI `diting_backup_core_*`。
- **构建与集成**：`cpp/CMakeLists.txt`、`cpp/android/diting_native.map`；`rust/build_android.py` 改为 Rust staticlib + C++ 静态库由 NDK `clang++` 最终链接；`rust/verify.py` 增加 C++ 构建/单测步骤，VPN 冒烟与 Dart 备份/订阅测试切换到 C++ 宿主库。
- **移除的 Rust crate**：`diting-schedule-core`、`diting-subscription-core`、`diting-vpn-config-core`、`diting-backup-core`，并同步清理 `rust/Cargo.toml`、`diting-kernels` 依赖与 re-export；`diting-native` 改为 `staticlib`。

### 12.2 验证结果

- **C++ 单元测试**：移植原 Rust 130 个测试语义（124 个 doctest 用例、1397 个断言）全部通过。
- **差分测试**：`cpp/tests/differential.py` 对 1722 组请求（调度、订阅夹具全量、备份导出/导入与畸形信封/分组载荷）逐字节比较 C++ 与 Rust 参考 cdylib 输出，全部一致（`writeFailed` 仅比较错误码，`detail` 为平台本地化文本）；VPN JNI 差分覆盖 4035 条路由计划与 3628 条看门狗/决策输出，全部一致。
- **JVM 冒烟**：`VpnPlanNative` 13 项、`VpnWatchdogNative` 29 项检查通过；JVM 差分输出与 Rust 参考库逐行一致。
- **Dart 测试**：备份、订阅相关 12 个 Flutter 测试文件（90 个用例）在 C++ 宿主库上全部通过。
- **Android**：arm64-v8a 的 `libditing_native.so` 通过 CMake + NDK `clang++` 最终链接并完成导出符号校验（497 个动态符号，全部为 `diting_*` 或 `Java_com_haoze_*`，16KB 页对齐）；剥离调试信息后体积 8.98 MB（迁移前 Rust cdylib 为 8.25 MB，增量约 0.73 MB 来自 C++ 内核与静态 libc++）。

### 12.3 后续评估

本仓库剩余 Rust Android crate 与 `DITING-Engine` 共享内核按原路线图继续评估；`cpp/tests/differential.py` 仅作为历史 oracle 工具保留，生产路径只保留 C++ 单一实现。

## 10. 实施进展（2027-01-02）

### 10.1 已完成

- 阶段 0：C++23 / CMake / NDK 最终链接方案 A、公共层（`ffi_abi`、`json`、`unicode`、`handle_registry`、`jni_util`）与差分底座。
- 阶段 1：`diting-schedule-core`、`diting-subscription-core`、`diting-vpn-config-core`、`diting-backup-core`（4 个 crate，7,381 行、130 个 Rust 测试）已迁移并从 Rust 工作区删除。
- 阶段 2a：以下 9 个低耦合纯 C ABI 内核（3,798 行、92 个 Rust 测试、36 个 C ABI 导出）已迁移并从 Rust 工作区删除：
  - `diting-app-update-core` → `cpp/kernels/app_update/`（magic `DUP1`）
  - `diting-captive-core` → `cpp/kernels/captive/`（magic `DCP1`）
  - `diting-leak-core` → `cpp/kernels/leak/`（magic `DLK1`）
  - `diting-hit-core` → `cpp/kernels/hit/`（magic `DHC1`）
  - `diting-cleanup-core` → `cpp/kernels/cleanup/`（magic `DCL1`）
  - `diting-recognition-core` → `cpp/kernels/recognition/`（magic `DRM1`）
  - `diting-rule-version-core` → `cpp/kernels/rule_version/`（magic `DRV1`）
  - `diting-netprofile-core` → `cpp/kernels/netprofile/`（magic `DNP1`）
  - `diting-ip-quality-core` → `cpp/kernels/ip_quality/`（magic `DIQ1`）
- `cpp/common/json` 新增 `error_message()`（serde_json 风格错误文本，供 `recognition` 的非法 JSON 错误详情使用）。
- 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 9 个静态库/宿主共享库/测试源；`rust/build_android.py` 的 `CPP_ARCHIVES` 与 `REQUIRED_NATIVE_EXPORTS` 已包含 9 个内核；`rust/verify.py --dart` 增加 9 个 `DITING_DITING_*_CORE_LIB` 环境变量与 4 个相关 Dart 测试文件；`rust/Cargo.toml`、`Cargo.lock`、`diting-kernels` 清单与 `lib.rs` 已清理。
- 阶段 2b：`diting-log-query-core`（2,498 行、37 个 Rust 测试、C ABI 4，magic `DLQ1`，入口 `call`）→ `cpp/kernels/log_query/`；`diting-agent-core`（1,792 行、38 个 Rust 测试、C ABI 8，magic `DAG1`，入口 `paste`/`secret`/`prompt`/`summary`/`api`）→ `cpp/kernels/agent/`。两者已从 Rust 工作区与 `diting-kernels` 删除。
- 阶段 2b 公共层增强：`common/json` 的浮点输出改为按 `serde_json`/ryu 规则格式化（短表示、科学计数法阈值与指数写法）；`common/unicode` 增加 `compare_utf16`（UTF-16 码元排序）与基于 Case_Ignorable 区间表的希腊字母 Σ Final_Sigma 规则；`tools/gen_unicode_case.py` 同步生成 `kCaseIgnorableRanges`。
- 阶段 2b 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_log_query_core` / `diting_agent_core` 静态库、宿主共享库与测试源；`rust/build_android.py` 的 `CPP_ARCHIVES` 与 `REQUIRED_NATIVE_EXPORTS` 已包含两内核及其入口；`rust/verify.py --dart` 增加两个 `DITING_DITING_*_CORE_LIB` 环境变量。
- 阶段 2c：`diting-notification-core`（344 行、9 个 Rust 测试、JNI 3：`statsItems` / `runningText` / `compose`）→ `cpp/kernels/notification/`；`diting-event-core`（215 行、3 个 Rust 测试、JNI 2：`buildStateChanged` / `schemaVersion`）→ `cpp/kernels/event/`。两者已从 Rust 工作区与 `diting-kernels` 删除。
- 阶段 2c 语义细节：通知标签 JSON 的非字符串值使用 `json::dump`（对齐 serde_json 紧凑格式，null 视为空串），标签与条目空白判定使用 `unicode::trim`；统计数字使用 `uint64_t` 绝对值避免 `i64::MIN` 溢出，速率文本按 f64 四舍五入（`std::round`）对齐 Rust `round`。事件内核保持 `diting.event/1` 固定键序（`data`/`event`/`schema`/`source`/`ts`，`data` 内按字典序），负时间戳钳制为 0；JNI `now_ms()` 使用 `std::chrono::system_clock` 毫秒并钳制非负，对齐 Rust `SystemTime::now()` 失败回退 0；`validate()` 返回 `std::expected<void, std::string_view>` 并保留全部错误文本。
- 阶段 2c 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_notification_core` / `diting_event_core` 静态库、宿主共享库与 `notification_test.cpp` / `event_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 与 `REQUIRED_NATIVE_EXPORTS` 增加两内核及 5 个 JNI 导出；`rust/verify.py --smoke` 的通知冒烟改为加载 C++ 宿主库并新增事件冒烟（`rust/tools/event-smoke/EventNative.java`）；`cpp/tests/differential_phase2c.py` 通过 JVM 对两个内核做 JNI 差分；`.gitignore` 增加 `rust/tools/event-smoke/out/`。
- 阶段 2d：`diting-dns-config-core`（3,143 行、52 个 Rust 测试、C ABI 7，magic `DDC1`，ABI 4，入口 `tunnel` / `server` / `providers` / `upstreams`）→ `cpp/kernels/dns_config/`；已从 Rust 工作区与 `diting-kernels` 删除。
- 阶段 2d 语义细节：仅内联 `diting-config-core` 的 `Protocol` 枚举与 4 个模式常量，不移植完整配置内核；文档序列化按 Rust 结构体字段顺序手写紧凑 JSON（键序、Unicode/控制字符转义与 `serde_json` 字节一致）；tunnel/server 文档的模式选择、竞速回退、服务商/上游反向查找与去重覆盖、缓存预设与负缓存 TTL、各字段钳制、bootstrap 过滤与自定义行合并均逐项对齐；providers 的 `port as i32` 回绕与上游 `i32::try_from` 回退默认端口差异、`split_address` 边界、`https://` 主机校验与 IPv6 解析（含内嵌 IPv4、`%zone`、括号剥离）均复刻 Rust 行为；二进制 wire 为小端 `u8/bool/u32/i32/string/opt_string/strings`（`0xFFFFFFFF` 表示 None），Reader 校验 UTF-8 并拒绝截断，畸形/未知 op 返回空。
- 阶段 2d 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_dns_config_core` 静态库、宿主共享库与 `dns_config_test.cpp` / `dns_config_ffi_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 与 `REQUIRED_NATIVE_EXPORTS` 增加该内核及 7 个 C ABI 导出；`rust/verify.py --dart` 增加 `DITING_DITING_DNS_CONFIG_CORE_LIB` 与 `connection_rate_limit_test.dart` / `server_settings_bridge_test.dart`；`cpp/tests/differential_phase2d.py`（辅助 `phase2d_diff_support.py`）通过 `ctypes` 对 `DDC1` 二进制 FFI 做逐字节差分。
- 阶段 2e：`diting-log-core`（6,582 行、112 个 Rust 测试、JNI 69）→ `cpp/kernels/log/`；已从 Rust 工作区与 `diting-kernels` 删除。C++ 内核按子域拆分为 `payload`/`row`/`retention`/`crash`/`stats`/`health`/`queue`/`attr`/`traffic`/`capture`/`mirror`/`store`/`runtime_event`，经 `api_*` 与 `jni_*` 暴露全部 69 个 `Java_com_haoze_diting_log_LogNative_*` 入口，7 个句柄注册表（stats/traffic/health/attr/queue/session/gate）与 Rust 参考实现一致地使用互斥锁保护、句柄不重用并在锁外析构。
- 阶段 2e 语义细节：JNI 载荷为大端自描述二进制 wire（`u32` 长度前缀字符串/字节块、`u8` tag、`i32`/`i64` 大端，文本字段校验 UTF-8，二进制块保留任意字节，Reader 拒绝截断与尾随字节）；DNS/HTTP/竞速/引导行按日志模式与过滤规则分类并同步更新请求统计；`retentionPlan` 对存储天数钳制并计算回绕截断时间；`crashSelect` 按包名与崩溃块标记筛选；`trafficOnTick` 按 UID/字节过滤、按日期与包名聚合、超 8MB 丢弃最旧日期；`healthDropped`/`healthOpenFailure`/`healthWarn` 使用 60 秒告警窗口与抑制计数；`attrUidLookup`/`attrPackageLookup` 复刻 10s/2s TTL 与 1024/256 容量 LRU；队列实现批量/单行提交、溢出去旧、退避翻倍、缺失表闩锁与关闭语义；`runtimeEventLine` 复刻时间裁剪、级别过滤、敏感字段脱敏、240 字符截断、24 字段上限与 1024 条去重表及清理；`capturePlan`/`captureLine` 复刻 logcat 尝试顺序与 UTF-16 码元计费（2MB 轮转）；`storeIndex`/`storeDocument` 复刻 `.log` 过滤、稳定倒序与导出文档头；`mirrorLayout`/`mirrorRows` 复刻固定布局与行投影。
- 阶段 2e 已知可接受差异：Rust 参考实现的 `runtime_event::redact`（`mask_bearer`/`mask_key_values`）对含非 ASCII 且字节长度足够的字段值做字节切片会 panic，JNI 保护后返回 null；C++ 采用按 Unicode 码点推进的安全扫描，不 panic 且输出脱敏文本（差分语料使用 ASCII 字段值，C++ 单测覆盖非 ASCII 安全行为）。`Traffic::take` 的包名顺序在 Rust 侧依赖 `HashMap` 迭代顺序（非确定），C++ 使用 `std::map` 按字典序确定性输出，差分通过 `canonicalTrafficTake` 规范化包顺序。`retentionPlan` 在极端负 `now` 下 Rust debug 构建会因有符号减法溢出 panic，C++ 使用回绕语义；差分避开极端负值。`queueNew` 对非法设置 tag 与 `runtimeEventNew`/`runtimeEventSetLevel` 对非法级别 tag 的回退行为均与 Rust JNI 对齐（分别返回 0 与回退 `Info`）。
- 阶段 2e 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_log_core` 静态库、宿主共享库与 `log_rows_test.cpp` / `log_state_test.cpp` / `log_runtime_test.cpp` / `log_queue_test.cpp` / `log_api_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 增加 `diting_log_core`，`REQUIRED_NATIVE_EXPORTS` 增加全部 69 个 `Java_com_haoze_diting_log_LogNative_*` 导出；`rust/verify.py --smoke` 的日志冒烟改为加载 C++ 宿主库；`cpp/tests/differential_phase2e.py` 与 `cpp/tests/phase2e_diff/`（Java JNI 差分工具，完整声明 69 个 native 方法）对全部 JNI 入口做差分。
- 阶段 2f：`diting-outbound-proxy-core`（590 行、10 个 Rust 测试、C ABI 4 + JNI 5，magic `DOP1`，ABI 1，入口 `call`）→ `cpp/kernels/outbound_proxy/`；已从 Rust 工作区与 `diting-kernels` 删除。`handle_operation` 实现 `validate` / `engineJson` / `effectiveTargets` / `normalizeProtocol` / `normalizeScope` 五个操作，JNI 暴露 `OutboundProxyNative` 的 `normalizeProtocol` / `normalizeScope` / `normalizeTargets` / `packages` / `applyUids` 五个入口。
- 阶段 2f 语义细节：内联 `diting-proxy-core` 的 5 个配置归一化函数（`normalize_host` / `normalize_protocol` / `normalize_scope` / `valid_credentials` / `valid_port`）与 `diting-go-compat` 的 `go_lower` / Unicode 空白 trim，不移植完整 `diting-proxy-core`；`normalize_host` 严格解析 IPv4/IPv6（拒绝前导零、端口后缀、zone、多 `::`、超 8 组等），仅接受 `127/8`、IPv4-mapped `::ffff:127/8` 与 `::1`，并输出规范点分或 `::1`；`go_lower` 对 ASCII 直接转小写、非 ASCII 逐码点取 Rust `to_lowercase().next()` 且特判 `U+0130` → `i`；`filter_targets` 按 `\n` 切分、跳过 Unicode 空白行、按原始行去重并保留 `\r`；`packages_of` 对字符串原样、null 视为空串、其他值使用 `json::dump` 并以 `\n` 连接；`apply_uids` 删除 `packages`、按 `,` 切分并 trim 后严格解析 `i64`（支持前导 `+`/`-`，拒绝下划线/小数/溢出）、仅保留 `> 0` 去重保序、插入 `uids` 后按 `std::map` 字典序紧凑输出；`AppConfig::from_value` 对非对象/字段类型错误逐项回退默认值；JNI `applyUids` 在解析失败时回退原始 `proxy_json`，null 字符串返回 null。
- 阶段 2f 公共层增强：`common/json::parse` 拒绝前导 UTF-8 BOM（对齐 `serde_json`）；`common/jni_util::read_string` 对含孤立代理项的 Java 字符串复刻 `jni 0.22` 的 `from_utf8_lossy` 回退语义（正常字符串与合法代理项对行为不变），C ABI/JNI 差分语料已覆盖 BOM、孤立/反转代理项、代理项与 NUL 混用等边界。
- 阶段 2f 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_outbound_proxy_core` 静态库、宿主共享库与 `outbound_proxy_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 增加 `diting_outbound_proxy_core`，`REQUIRED_NATIVE_EXPORTS` 增加 4 个 C ABI 导出与 5 个 `Java_com_haoze_diting_proxy_OutboundProxyNative_*` 导出；`rust/verify.py --smoke` 的 outbound-proxy 冒烟改为加载 C++ 宿主库，`--dart` 增加 `DITING_DITING_OUTBOUND_PROXY_CORE_LIB`；`cpp/tests/differential_phase2f.py` 与 `cpp/tests/phase2f_diff/`（Java JNI 差分工具）同时覆盖 `DOP1` C ABI 与 5 个 JNI 入口。
- 阶段 2g：`diting-probe-core`（1,655 行源码、1,810 行含测试、36 个 Rust 测试、JNI 10）→ `cpp/kernels/probe/`；已从 Rust 工作区与 `diting-kernels` 删除。C++ 内核拆分为 `host`/`payload`/`dns`/`ping`/`trace`/`patterns`/`api`/`jni_bridge`，暴露 `ProbeNative` 全部 10 个 JNI 入口（`sanitizeHost` / `isIpLiteral` / `dohEndpoint` / `buildDnsQuery` / `dnsResponseSucceeded` / `parseDnsServerReply` / `pingSummary` / `latencyStats` / `traceHop` / `traceResponseLine`），无 C ABI 导出。
- 阶段 2g 语义细节：内联 `diting-dns-wire` 的 `walk_name_labels`/`parse_answer_records` 所需子集（指针最多 126、label budget 255 每 label 减 `len+1`、consumed 为首次指针/零结尾位置、question 跳过 4 字节、answer header 10 字节与 rdata 边界），不移植完整 `diting-dns-wire`；ping/trace 的 regex 用等价手写扫描替换（SPACE/NOT_SPACE/ANY、ping optional ttl/time 优先级、trace FROM `SPACE+`/惰性 `ANY+` 回溯）；`f64::from_str` 仅接受 `[0-9.]+`（允许 `1.`/`.5`，拒绝多点与无数字），以手写大整数精确舍入实现（保留最多 800 位有效数字并带 sticky 位，支持 subnormal、tie-to-even 与溢出/下溢）避免 NDK libc++ 缺少浮点 `std::from_chars`；`round() as i64` 复刻 Rust 饱和与 NaN 语义；JNI 字符串读取失败（含 null）按空串、`byte[]` 读取失败返回 null/false。
- 阶段 2g 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_probe_core` 静态库、宿主共享库与 `probe_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 增加 `diting_probe_core`，`REQUIRED_NATIVE_EXPORTS` 增加 10 个 `Java_com_haoze_diting_net_ProbeNative_*` 导出；`rust/verify.py --smoke` 增加 probe 冒烟并直接加载 C++ 宿主库；`cpp/tests/differential_phase2g.py` 与 `cpp/tests/phase2g_diff/`（Java JNI 差分工具）覆盖全部 10 个 JNI 入口；`.gitignore` 增加 `rust/tools/probe-smoke/out/`。
- 阶段 3：`diting-rule-store-core`（2,295 行、27 个 Rust 测试、C ABI 5，magic `DRS1`，ABI 1，入口 `rows`/`plan`）→ `cpp/kernels/rule_store/`；`diting-rule-core`（7,528 行、117 个 Rust 测试、C ABI 11 + JNI 11）→ `cpp/kernels/rule_core/`；`diting-rule-import-core`（648 行、0 个 Rust 测试、C ABI 4 + JNI 1，magic `DRI1`，ABI 1，入口 `call`）→ `cpp/kernels/rule_import/`。三个 crate 已从 Rust 工作区与 `diting-kernels` 删除；`diting-rule-core` 的 3 个 Rust benchmark example 随 crate 删除，`rust/verify.py --bench` 同步移除。
- 阶段 3 语义细节：`rule_store` 复刻规则行映射、唯一键谓词、应用作用域比较、导入语句批次计划与孤儿清理；`rule_core` 逐项移植规则解析、域/IP 归一化、层级去重、修饰符与 hosts 解析、DTRI 编译/校验、规则搜索索引、流式解析、快照 JSON 构建与 JNI 11 个入口（`RustRuleIndexCompiler` 2 / `RuleSnapshotNative` 2 / `RuleIndexNative` 7），DTRI 与搜索 payload 保持 Rust 参考实现的字节布局；`common/ip_address` 新增 IPv4/IPv6 文本与 CIDR 解析，`common/unicode` 新增 `to_lower_char` 以对齐 Rust `char::to_lowercase` 语义。
- 阶段 3 SQLite 与 JSON/IO 边界：`cpp/third_party/sqlite3/` 引入 vendored SQLite 3.49.2（单文件 C 源码，与 `third_party/nlohmann/json.hpp` 同属第三方 vendored 文件，不适用单文件 1000 行限制），以 bundled 方式编译为 `diting_sqlite3_obj`（`SQLITE_CORE`、`FOREIGN_KEYS=1`、`API_ARMOR`、`COLUMN_METADATA`、`DBSTAT_VTAB`、`FTS3`/`FTS5`/`JSON1`/`RTREE`/`STAT4`/`SOUNDEX`、`THREADSAFE=1`、`USE_URI`、`HAVE_USLEEP`/`HAVE_ISNAN`；Android `TEMP_STORE=3`；非 Windows `HAVE_LOCALTIME_R`），仅由 `diting_rule_import_core` 链接；`rule_import` 内置与 `serde_json` 1.0.154 兼容的严格 JSON 解析器与精确错误文本、与 `rusqlite` 0.36 行为/错误文本对齐的 RAII `Connection`/`Statement`/`Transaction` 封装、Windows `FormatMessageW`/POSIX 文件读写错误映射，复刻订阅导入事务、回滚、订阅状态更新、`knownHash` 跳过与结果文件写入逻辑。
- 阶段 3 构建与验证链路已同步：`cpp/CMakeLists.txt` 增加 `diting_sqlite3_obj`、`diting_rule_store_core` / `diting_rule_core` / `diting_rule_import_core` 静态库与宿主共享库，以及 `rule_store_test.cpp` / `rule_core_test.cpp` / `rule_import_test.cpp`；`rust/build_android.py` 的 `CPP_ARCHIVES` 增加三个规则内核，`REQUIRED_NATIVE_EXPORTS` 增加 20 个 C ABI 与 12 个 JNI 导出；`rust/verify.py --smoke` 的规则索引冒烟改为加载 C++ 宿主库并扩展为 `rule-core-smoke`（11 个 JNI 入口），新增 `rule-import-smoke`；`rust/verify.py --dart` 增加 `DITING_DITING_RULE_STORE_CORE_LIB` 与 `DITING_DITING_RULE_IMPORT_CORE_LIB`；`cpp/tests/differential_phase3.py` 与 `cpp/tests/phase3_diff/` 覆盖 store/core/import 的 C ABI 与 JNI 差分；`.gitignore` 同步 smoke 输出目录。

### 10.2 验证结果

- 阶段 2a：C++ 单元测试 235 个 doctest 用例、2,069 个断言全部通过；`cpp/tests/differential_small.py` 9 个内核共 487/487 组请求与迁移前 Rust 参考 cdylib 输出逐字节一致（`recognition` 非法 JSON 的错误详情按 `ok=false` 与前缀归一化；`ip-quality` 的未知 `ipType` 同票平局在 Rust 侧依赖 `HashMap` 迭代顺序，测试语料避免该非确定情形）；Flutter 定向测试 8 个文件、102 个用例通过；Android arm64-v8a 497 个动态符号、16KB 页对齐、剥离后 8.93 MB；删除 9 个 crate 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2b：C++ 单元测试增至 316 个 doctest 用例、2,651 个断言全部通过（移植 `log-query` 37 个与 `agent` 38 个 Rust 测试语义，并补充 overview 与 FFI 边界用例）。
- 阶段 2b 差分测试：新增 `cpp/tests/differential_phase2b.py`，覆盖全部 SQL 计划、rows/derive/classify、overview、剪贴板识别、密钥掩码、提示词、流量摘要、API 端点/请求体/响应解析与二进制 wire 畸形载荷，726/726 组与迁移前 Rust 参考 cdylib 输出逐字节一致。`log-query` 的 overview 订阅拦截列表在命中数并列时 Rust 侧依赖 `HashMap` 迭代顺序（非确定），C++ 采用确定性 id 升序；差分语料避开该并列情形。
- 阶段 2b Flutter 定向测试：8 个测试文件、86 个用例在 C++ 宿主库上通过（`agent_test.dart`、`agent_render_test.dart`、`log_query_test.dart`、`dashboard_data_test.dart`、`real_data_wiring_test.dart`、`request_log_export_test.dart`、`request_feed_paging_test.dart`、`traffic_page_test.dart`）。
- 阶段 2b Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，导出校验通过，16KB 页对齐，剥离后 9.05 MB（9,053,952 字节）。
- 阶段 2b Rust 工作区：删除两个 crate 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2c：C++ 单元测试增至 334 个 doctest 用例、2,833 个断言全部通过（移植 `notification` 9 个与 `event` 3 个 Rust 测试语义，并补充 Unicode 空白、非字符串标签、`i64` 极值、速率舍入、完整 schema 校验错误文本等用例）。
- 阶段 2c 差分测试：新增 `cpp/tests/differential_phase2c.py`，通过 JVM 对 `diting-notification-core` 与 `diting-event-core` 的 859 组 JNI 调用（含 null 字符串、非 BMP/嵌入 NUL、Unicode 空白、非字符串/畸形标签、速率边界、事件模式折叠与时间戳范围校验后归一化）与迁移前 Rust 参考 DLL 输出逐字节一致，859/859 通过。
- 阶段 2c JVM 冒烟：`NotificationNative` 20 项、`EventNative` 11 项检查在 Rust 参考库与 C++ 宿主库上均通过。
- 阶段 2c Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，导出校验通过，16KB 页对齐，剥离后 9.05 MB（9,051,064 字节）。
- 阶段 2c Rust 工作区：删除两个 crate 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2d：C++ 单元测试增至 395 个 doctest 用例、3,351 个断言全部通过（移植 `dns-config` 全部 52 个 Rust 测试并补充端口回绕、JSON 转义、IPv6 边界、精确文档字段顺序与 FFI 边界用例）。
- 阶段 2d 差分测试：新增 `cpp/tests/differential_phase2d.py`，通过 `ctypes` 对 `diting-dns-config-core` 的 2,959 组 `DDC1` 二进制 wire 请求（tunnel/server 文档、providers/upstreams 全部操作、全前缀截断、尾部垃圾、边界值、非法 UTF-8/JSON 与 800 组确定性变异/随机载荷）与迁移前 Rust 参考 DLL 逐字节比较，2,959/2,959 一致。
- 阶段 2d Flutter 定向测试：`engine_config_test.dart`、`connection_rate_limit_test.dart`、`app_layer_test.dart`、`server_settings_bridge_test.dart` 共 4 个文件、47 个用例在 C++ 宿主库（`DITING_DITING_DNS_CONFIG_CORE_LIB`）上通过。
- 阶段 2d Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，导出校验通过，16KB 页对齐，剥离后 8.67 MB（9,090,680 字节）。
- 阶段 2d Rust 工作区：删除 `diting-dns-config-core` 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2e：C++ 单元测试增至 520 个 doctest 用例、22,180 个断言全部通过（移植 `diting-log-core` 全部 112 个 Rust 测试语义，并补充 Unicode 空白/大小写、畸形载荷与全前缀截断、非法 UTF-8、无效标签、句柄伪造/释放后访问与边界值用例，新增 125 个用例、18,829 个断言）。
- 阶段 2e 差分测试：新增 `cpp/tests/differential_phase2e.py` 与 `cpp/tests/phase2e_diff/`（Java JNI 工具，完整声明 69 个 native 方法），通过 JVM 对全部 69 个 `LogNative` 入口执行 1,609 组调用（覆盖 DNS/HTTP/竞速/引导行分类、保留策略、崩溃块筛选、统计与速率、流量桶/重排/丢弃、健康告警、归因 LRU、队列提交/取出/重排/退避/闩锁/关闭、运行时事件过滤/脱敏/去重/清理、抓取计划与 UTF-16 计费、存储索引/导出文档、镜像布局/投影，以及 null/伪造/释放句柄、非法 UTF-8、截断/尾随载荷与非法 tag），与迁移前 Rust 参考 DLL 输出逐字节比较，1,609/1,609 一致（`trafficTake` 包名顺序经 `canonicalTrafficTake` 规范化为字典序；已知可接受差异见 10.1）。
- 阶段 2e JVM 冒烟：`LogSmoke`（含 `RuntimeSmoke`）236 项检查在迁移前 Rust 参考库与 C++ 宿主库上均通过；`rust/verify.py --smoke` 的日志冒烟改为直接加载 C++ 宿主库。
- 阶段 2e Flutter 定向测试：`diting-log-core` 为纯 JNI 内核、无 Dart FFI 路径，本次未改动 Dart/Flutter 代码，未重跑。
- 阶段 2e Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，全部为 `diting_*` 或 `Java_com_haoze_*`（其中 `Java_com_haoze_diting_log_LogNative_*` 69 个），导出校验通过，16KB 页对齐（LOAD 对齐 0x4000），剥离后 8.72 MB（9,145,976 字节）。
- 阶段 2e Rust 工作区：删除 `diting-log-core` 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2f：C++ 单元测试增至 538 个 doctest 用例、22,374 个断言全部通过（移植 `outbound-proxy` 全部 10 个 Rust 测试语义，并补充 `go_lower`/`U+0130`/`Σ`、IP 合法/非法形式、CRLF 与 Unicode 空白行、非字符串 `packages` 元素、UID 符号/溢出/去重/键序、操作分发、C ABI 边界与 BOM 拒绝等用例，新增 18 个用例、194 个断言）。
- 阶段 2f 差分测试：新增 `cpp/tests/differential_phase2f.py` 与 `cpp/tests/phase2f_diff/`（Java JNI 工具），通过 `ctypes` 对 `DOP1` C ABI（4 个导出、675 组）与 JVM 对 5 个 JNI 入口（213 组）执行共 888 组调用，覆盖 IP 合法/非法形式、Go 风格 lower/trim、Unicode 空白、畸形 JSON/BOM/孤立与反转代理项/代理项与 NUL 混用、UID 解析边界、配置字段类型回退、校验顺序与 FFI 边界，与迁移前 Rust 参考 DLL 输出逐字节比较，888/888 一致（C ABI 675 + JNI 213）。
- 阶段 2f JVM 冒烟：`OutboundProxyNative` 10 项检查在迁移前 Rust 参考库与 C++ 宿主库上均通过；`rust/verify.py --smoke` 的 outbound-proxy 冒烟改为直接加载 C++ 宿主库。
- 阶段 2f Flutter 定向测试：`test/bridge/native_bridge_test.dart` 1 个文件、45 个用例在 C++ 宿主库（`DITING_DITING_OUTBOUND_PROXY_CORE_LIB`）上通过。
- 阶段 2f Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，全部为 `diting_*` 或 `Java_com_haoze_*`（包含 `diting_outbound_proxy_core_{abi_version,alloc,free,call}` 与 5 个 `Java_com_haoze_diting_proxy_OutboundProxyNative_*`），导出校验通过，16KB 页对齐（LOAD 对齐 0x4000），剥离后 8.72 MB（9,141,584 字节）。
- 阶段 2f Rust 工作区：删除 `diting-outbound-proxy-core` 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 2g：C++ 单元测试增至 553 个 doctest 用例、22,905 个断言全部通过（移植 `diting-probe-core` 全部 36 个 Rust 测试语义，并补充 host/DNS/ping/trace/payload/JNI 边界、精确浮点舍入与 subnormal 等用例，新增 15 个用例、531 个断言）。
- 阶段 2g 差分测试：新增 `cpp/tests/differential_phase2g.py` 与 `cpp/tests/phase2g_diff/`（Java JNI 工具），通过 JVM 对全部 10 个 `ProbeNative` 入口执行 9,003 组调用，覆盖主机清理与 IP 判定、DNS 查询线格式、应答解析（压缩指针/循环/边界与畸形 wire）、ping/trace 正则与数值解析 fuzz、latency 任意 f64 bits/NaN/Inf、null 与孤立代理项等，与迁移前 Rust 参考 DLL 输出逐字节比较，9,003/9,003 一致（全部为 JNI）。
- 阶段 2g JVM 冒烟：`ProbeNative` 51 项检查在迁移前 Rust 参考库与 C++ 宿主库上均通过；`rust/verify.py --smoke` 的 probe 冒烟项已改为直接加载 C++ 宿主库，并通过 `verify.smoke_case('probe', ...)` 定向验证。
- 阶段 2g Flutter 定向测试：`diting-probe-core` 为纯 JNI 内核、无 Dart FFI 路径，本次未改动 Dart/Flutter 代码，未重跑。
- 阶段 2g Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，全部为 `diting_*` 或 `Java_com_haoze_*`（包含 10 个 `Java_com_haoze_diting_net_ProbeNative_*`），导出校验通过，16KB 页对齐（LOAD 对齐 `0x4000`），剥离后 8.71 MB（9,130,688 字节）。
- 阶段 2g Rust 工作区：删除 `diting-probe-core` 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 3：C++ 单元测试增至 591 个 doctest 用例、23,246 个断言全部通过（新增 38 个用例、341 个断言：`rule_store_test.cpp` 28/241、`rule_core_test.cpp` 5/23、`rule_import_test.cpp` 5/77；覆盖规则行映射/唯一键/批次计划、解析/DTRI/搜索/流式/快照、订阅导入事务/回滚/订阅状态与错误边界）。
- 阶段 3 差分测试：新增 `cpp/tests/differential_phase3.py`、`cpp/tests/phase3_diff/`（Java JNI 差分工具）、`cpp/tests/phase3_diff_support.py` 与三个模块脚本，按 store → core → import 顺序执行 1,206 组检查，与迁移前 Rust 参考 DLL 输出逐字节比较，0 failures；覆盖 `diting-rule-store-core` 的 `DRS1` C ABI、`diting-rule-core` 的 C ABI（parse/stream/search）与全部 11 个 JNI 入口（含 781 组调用、文件 IO 与畸形 payload）、`diting-rule-import-core` 的 `DRI1` C ABI 与 `RuleImportNative` JNI（同时比较执行后 SQLite 逻辑表内容、结果文件、触发器中止、订阅列类型错误、损坏数据库与畸形 JSON）。
- 阶段 3 JVM 冒烟：`RuleCoreSmoke`（11 个 JNI 入口，76 项检查）与 `RuleImportSmoke`（4 项检查）在迁移前 Rust 参考 DLL 与 C++ 宿主 DLL 上均通过；`rust/verify.py --smoke` 的全部冒烟项（含规则核心/规则导入）通过。
- 阶段 3 Flutter 定向测试：本阶段未改动 Dart/Flutter 源码，`verify.py --dart` 已同步新增 `DITING_DITING_RULE_STORE_CORE_LIB` 与 `DITING_DITING_RULE_IMPORT_CORE_LIB` 环境变量，未重跑 Flutter 测试。
- 阶段 3 Android arm64-v8a：`python rust/build_android.py --abi arm64` 成功；`libditing_native.so` 497 个动态符号，全部为 `diting_*` 或 `Java_com_haoze_*`（包含规则内核 20 个 C ABI 与 12 个 JNI 导出），导出校验通过，16KB 页对齐（LOAD 对齐 `0x4000`），剥离后 9.50 MB（9,957,680 字节；阶段 2g 为 9,130,688 字节，增加约 0.79 MB 来自 vendored SQLite 与三个规则内核）。
- 阶段 3 Rust 工作区：删除 `diting-rule-store-core`、`diting-rule-core`、`diting-rule-import-core` 后 `cargo check --workspace` 与 `cargo fmt --all --check` 通过。

### 10.3 剩余与下一步

- 阶段 4.0（2027-01-02，提交 `8d3850cb`）：`diting-services-core`（DITING-Engine，303 行生产代码、9 测试、`DSV1` JSON ABI）迁移到 `cpp/kernels/services/`（`services.cpp` / `ffi.cpp` / `services.hpp`），复用 `common/json` 与 `diting_small_c_api_kernel`；C++ 单测 598 用例 / 23,321 断言全部通过（新增 7 用例 / 75 断言）；新增 `cpp/tests/differential_services.py`，146/146 组与迁移前 Rust 参考 DLL 逐字节一致；`common/json::parse` 增加 NUL 拒绝以对齐 `serde_json`；删除 `diting-kernels` 与 `diting_kernels_abi_version` 导出要求，`verify.py --dart` 增加 `DITING_DITING_SERVICES_CORE_LIB`；`python rust/build_android.py --abi arm64` 成功，496 个动态符号、导出校验通过；`cargo check --workspace` 与 `cargo fmt --all --check` 通过。
- 阶段 4.1（2027-01-02，DITING-Engine 提交 `88c8d41`、`85ff590`、`dd65e1f`、`c932ce1`）：DITING-Engine 的 `diting-name-core`、`diting-request-core`、`diting-sniffer-core`、`diting-dns-wire` 完成 C++23 实现与薄 Rust 包装（C++ doctest 143 用例 / 9,760 断言，四组差分合计 88,956 组全部一致）；Android 侧 `diting-engine` 的 Engine 依赖 rev 更新为 `c932ce16b94d6ad9a81251bdeb7a8bfeecbb5420`；`rust/build_android.py` 通过 `cargo metadata` 定位 `diting-cpp-sys` 源码并用 NDK CMake 构建 `libditing_engine_cpp.a`（输出到 `rust/target/engine-cpp/<abi>-<profile>`），设置 `DITING_CPP_LIB_DIR` 与 `DITING_CPP_SKIP_LINK=1` 避免 Rust 静态库重复打包 C++ 目标文件，并在 `--no-whole-archive` 之后链接 Engine 静态库以复用 Android 的 `diting_common` 公共层；`python rust/build_android.py --abi arm64` 成功，`libditing_native.so` 501 个动态符号（新增 5 个 `diting_cpp_*` 包装入口）、导出校验通过、16KB 页对齐（`0x4000`）、剥离后 10,192,072 字节；`cargo check --workspace`、`cargo fmt --all --check`、`cargo clippy --workspace --all-targets -- -D warnings`、`cargo test -p diting-engine --all-targets` 与 `EngineSmoke`（80 项检查，宿主 `diting_engine.dll`）均通过。
- 剩余 `rust/crates/android/` 2 个 crate（1 个功能 crate + 构建胶水）：`diting-engine`、`diting-native`；`rust/crates/dev/` 4 个开发验证 crate；外部固定 rev `c932ce16` 的 `DITING-Engine`（含四个 C++23 内核与薄包装）。
- 下一批建议：Android `kernels/probe/` 复用 Engine `diting_dns_wire` 去重、薄包装性能评估，以及 `diting-policy-core` 等第二批单元；`diting-engine` 与 runtime 暂保留 Rust。
