# DITING 项目排查记录 · Bug 与性能 / 内存问题

> 排查范围：Android 客户端（Flutter UI / Dart 状态与数据层 / Kotlin 系统集成 / Rust 工作区）。
> 约束：当前阶段只读排查，不修改任何代码、配置和依赖；仅维护本排查文档。
> 基线：`flutter analyze --no-pub` 通过（No issues found，20.0s）；工作区初始 `git status` 干净。
> 说明：每条记录包含文件位置、问题描述、判断依据、影响、修复建议、修复可能波及的功能、验证状态。未实际运行验证的结论统一标记为“待验证”，并注明依据类型（静态代码核对 / 静态对比度计算等）。
> 本文件记录 Bug 与性能/内存问题（PERF-01 ~ PERF-45）；UI 设计一致性问题见 [research-01.md](research-01.md)，已核查项与后续计划见 [research-03.md](research-03.md)。
> 核验（2026-12-29）：逐条静态核对源码、资源与依赖版本，PERF-01 ~ PERF-45 的问题本身均成立；其中 PERF-02、PERF-08、PERF-11、PERF-17、PERF-19、PERF-25、PERF-32、PERF-33、PERF-37、PERF-40、PERF-45 存在个别数据、引用或表述偏差（PERF-40 的判断依据“无 DELETE/清理”不准确），已在对应条目末尾以“核验标注”说明。

## 二、Bug 与性能 / 内存问题

### PERF-01 连接监控页 2 秒轮询未受页面可见性/前后台控制

- **文件位置**：`android/app/lib/pages/network/connection_monitor_page.dart:34-48`、`:59`、`:65`
- **问题描述**：`_ConnectionMonitorPageState.initState` 在 post-frame 回调中启动 `Timer.periodic(const Duration(seconds: 2), (_) => _refresh())`，`dispose` 才取消；未使用项目已有的 `ActivePollingMixin` / `PageVisibilityMixin` / `WidgetsBindingObserver`。页面被其它路由覆盖或应用退到后台时，定时器仍每 2 秒调用 `flowViewProvider.notifier.refresh()`（经 MethodChannel 取快照并更新状态）。
- **判断依据**：静态代码核对；同项目 `HomePage`、`TrafficPage`、`LogsPage`、`ServerHomePage` 均使用 `PageVisibilityMixin` 或 `ActivePollingMixin` 在不可见/后台时停止轮询（`widgets/active_polling.dart:15-160`、`ui/page_visibility.dart:19`）。
- **影响**：后台/被覆盖时仍持续触发原生桥接调用、JSON 解析、状态更新与潜在重建，增加 CPU 唤醒与电量消耗；与项目现有轮询规范不一致。
- **修复建议**：让 `_ConnectionMonitorPageState` 混入 `ActivePollingMixin`（实现 `pollInterval` 与 `poll`）或 `PageVisibilityMixin` + `WidgetsBindingObserver`，仅在页面可见且前台时启动 2 秒轮询，不可见/后台时 `stopPolling`，恢复时立即刷新一次；保留手动刷新按钮行为。
- **修复可能波及的功能**：实时连接列表、应用洞察、连接地图、手动刷新、页面切换后的数据新鲜度。
- **回归测试**：进入连接监控页观察 2 秒刷新；切到其它页面再返回，确认轮询恢复且数据立即刷新；退到后台 30 秒再回前台，确认无重复定时器、无内存增长；手动刷新仍可用。
- **验证状态**：待验证（静态代码核对；未做真机耗电/帧率测量）。

### PERF-02 连接流数据在 Dart 侧只增不减，且每次访问都复制并排序

- **文件位置**
  - `android/app/lib/state/flow_providers.dart:31-56`（`FlowViewState.rows`、`FlowViewNotifier.refresh`）
  - `android/app/lib/data/native/flow_bridge.dart:40`（`FlowRow.key` 含 `srcPort`）
  - 消费方：`android/app/lib/pages/network/connection_monitor_page.dart:65`、`:99-100`
- **问题描述**：
  1. `FlowViewNotifier.refresh` 每次把快照中的行合并进 `Map<String, FlowRow>`，只增不删；`FlowRow.key` 为 `protocol|srcIp:srcPort|dstIp:dstPort|uid`，包含临时源端口，长时间运行会不断产生新 key，旧连接行没有淘汰逻辑。
  2. `FlowViewState.rows` getter 每次调用都 `rowsMap.values.toList()..sort(...)`；`ConnectionMonitorPage.build`、`appReportsProvider`、`connectionMapProvider` 各自调用 `.rows`，一次状态更新至少触发 3 次全量复制+排序。
  3. `refresh` 没有 in-flight 保护；若原生快照耗时超过 2 秒，多个轮询会并发执行，并可能用旧 `sinceSeq` 的结果覆盖新状态。
- **判断依据**：静态代码核对 + 原生实现核对。`refresh` 中 `map = Map.from(state.rowsMap)` 后仅写入不删除；`rows` getter 无缓存；`ConnectionMonitorPage` 的定时器无重入保护。已核对本地 cargo checkout 的 DITING-Engine（rev `0594374`）`diting-flow-core/src/session.rs`：`FlowTable` 容量 `DEFAULT_CAPACITY = 1024`，满时按 `last_seen_ms` 淘汰最旧会话，`prune_idle` 也会清理非 Active/空闲会话；`collect_since` 只克隆 `seq > since_seq` 的会话，`flow_snapshot_json` 再按 `limit` 截断。因此原生侧有界，但 Dart 侧 `rowsMap` 不会随原生淘汰而删除旧 key；`full: true`（页面初始化/手动刷新）会以快照重建 map（limit 500），但页面长时间停留期间增量刷新仍会累积。
- **影响**：长时间开启连接监控后 `rowsMap` 可能持续增长（内存占用上升）；每次 2 秒刷新触发多次 500 行级排序与列表复制，造成不必要的 CPU/GC 压力；并发刷新可能造成数据回退或闪烁；`full: true` 时原生 `collect_since(0)` 会克隆最多 1024 个会话并序列化，再截断到 500。
- **修复建议**：
  1. 在 `FlowViewState` 中缓存排序后的 `List<FlowRow>`（或按 `lastSeenMs` 维护有序结构），`rows` getter 直接返回缓存，避免重复排序。
  2. 明确原生快照语义：原生只返回 `seq > since` 的会话且会淘汰旧会话，因此 Dart 侧应在每次增量刷新后按 `lastSeenMs`/TTL 淘汰超过阈值的旧行，或定期用 `full: true` 重建；也可让原生返回已淘汰 key/closed 标记以便精确删除。
  3. 为 `refresh` 增加 `_inFlight` 保护或合并请求，避免并发覆盖；`FlowViewBridge` 单线程 executor 已串行化原生调用，但 Dart 侧仍可能用旧 `nextSeq` 覆盖新状态。
  4. 让 `appReportsProvider`/`connectionMapProvider` 复用同一份已排序列表，避免重复调用 `.rows`。
  5. 原生 `collect_since` 可考虑只克隆/序列化截断后的前 `limit` 个会话（当前先全量克隆再截断），降低 `full` 刷新时的瞬时分配。
- **修复可能波及的功能**：实时连接列表、应用洞察统计、连接地图分组、连接关闭后的行消失时机。
- **回归测试**：开启连接监控并持续产生新连接（切换应用/访问不同域名），观察旧连接是否按预期消失、内存是否稳定；对比修复前后 `rows` 顺序与统计结果一致；模拟慢速原生响应，确认无重复刷新/数据回退。
- **验证状态**：待验证（静态代码核对；已核对 DITING-Engine `diting-flow-core/src/session.rs` 的容量/淘汰逻辑，未真机测量内存）。
- **核验标注（2026-12-29）**：问题属实。表述更正：`full: true` 时原生 `flow_snapshot_json` 先 `collect_since(0)` 克隆最多 1024 个会话，再经 `OwnedSnapshot::from_collected` 按 `limit` 截断到 500 后才 `to_json` 序列化（`diting-runtime/src/engine/flows.rs:37-48`、`diting-flow-core/src/session.rs:178-195`），并非“先序列化再截断”。其余核对无误（`FlowTable` 容量 1024、按 `last_seen_ms` 淘汰、`prune_idle`、`collect_since` 过滤 `seq > since_seq` 均与 rev `0594374` 一致）。

### PERF-03 出站代理页 1 秒定时器在空闲时仍持续运行

- **文件位置**：`android/app/lib/pages/hub/network/outbound_proxy_pages.dart:41-58`
- **问题描述**：`_OutboundProxyPageState.initState` 无条件启动 `Timer.periodic(const Duration(seconds: 1), (_) => _tick())`；`_tick` 仅在 `config.enabled && config.status == 'connecting'` 时 `_bump()`，其余时间空转。页面不可见/后台时定时器也不会停止。
- **判断依据**：静态代码核对；`_tick` 在非 connecting 状态直接 return，但定时器仍每秒唤醒。
- **影响**：空闲时每秒一次无意义唤醒；后台时持续运行；属于低到中等耗电/CPU 开销。
- **修复建议**：改为按需启动：在配置加载/保存后若 `status == 'connecting'` 才启动 1 秒定时器，状态离开 connecting 或页面不可见/后台时取消；或复用 `ActivePollingMixin` 并在 `poll` 内判断状态。保留现有 `_bump()` 触发逻辑。
- **修复可能波及的功能**：出站代理连接中状态刷新、代理配置保存/校验、应用分流页。
- **回归测试**：开启出站代理并使其处于 connecting，确认状态每秒刷新；连接成功/失败后确认定时器停止；切页/后台再返回确认状态正确且无重复定时器。
- **验证状态**：待验证（静态代码核对）。

### PERF-04 拦截暂停页倒计时定时器未受可见性控制

- **文件位置**：`android/app/lib/pages/rules/block_pause_page.dart:30-60`
- **问题描述**：暂停生效时启动 1 秒 `Timer.periodic` 并 `setState(() {})` 刷新倒计时；未在页面被覆盖或应用后台时暂停，`dispose` 才取消。
- **判断依据**：静态代码核对；同项目 `ServerHomePage` 的 `_LiveUptime` 使用 `PageVisibilityMixin` 控制 1 秒 ticker（`pages/server/server_home_status.dart:221-252`）。
- **影响**：页面不可见/后台时仍每秒重建页面，增加无意义 CPU 唤醒；长时间停留在暂停页时耗电更明显。
- **修复建议**：混入 `PageVisibilityMixin` 或 `ActivePollingMixin`，仅在可见且前台时运行 1 秒 ticker；不可见时取消，恢复时立即 `setState` 一次刷新剩余时间；暂停结束仍按现有逻辑停止。
- **修复可能波及的功能**：拦截暂停倒计时显示、暂停到期自动恢复、手动取消暂停。
- **回归测试**：开启 1 分钟暂停，观察倒计时每秒更新；切到其它页面/后台 10 秒再返回，确认剩余时间正确且只有一个定时器；到期后自动恢复并停止 ticker。
- **验证状态**：待验证（静态代码核对）。

### PERF-05 运行日志录制状态卡 2 秒轮询未受可见性控制

- **文件位置**：`android/app/lib/pages/hub/troubleshooting/troubleshooting_status_cards.dart:26-70`
- **问题描述**：`RecordingSettingsCard` 在 `capturing == true` 时启动 2 秒 `Timer.periodic` 调用 `_refreshStatus()`（经原生桥读取状态）；仅监听 `AppLifecycleState.resumed` 做一次强制刷新，未在页面被覆盖或后台时停止轮询。
- **判断依据**：静态代码核对；`_syncPolling` 只根据 `capturing` 开关，不检查页面可见性/前后台。
- **影响**：录制期间即使页面不可见或应用后台，仍每 2 秒调用原生桥；增加耗电与桥接开销。
- **修复建议**：结合 `PageVisibilityMixin`/`ActivePollingMixin` 与 `AppLifecycleState`，仅在页面可见且前台时轮询；后台时停止，恢复时立即刷新一次并恢复轮询。
- **修复可能波及的功能**：运行日志录制状态显示、开始/停止录制、录制统计刷新。
- **回归测试**：开始录制后观察状态卡刷新；切页/后台再返回确认状态及时更新且无重复轮询；停止录制后确认定时器取消。
- **验证状态**：待验证（静态代码核对）。

### PERF-06 订阅版本历史页在 build 中创建 Future 且全量解码 rules_json

- **文件位置**
  - `android/app/lib/pages/hub/subscription/subscription_version_page.dart:303-304`（`_VersionHistory.build`）、`:111-116`（`_compare` 主 isolate 同步 `RustRuleVersionCore.instance.diff(other.rules, current.rules)`）
  - `android/app/lib/data/db/rule_version_repository.dart:98-113`（`history`）、`:205-218`（`_fromRow`/`_decodeRules`）、`:115-130`（已有仅查元数据的 `_metadata`）
  - `android/app/lib/state/subscription_update_providers.dart:461`（`maxVersionSnapshotRules = 60000`，单份快照最多 6 万条规则）
- **问题描述**：`_VersionHistory` 是 `ConsumerWidget`，在 `build` 中直接写 `FutureBuilder(future: repository.history('sub_$subscriptionId', limit: 10))`。任何触发该 Widget 重建的因素（父级 `busy` 变化、对比/回滚后的 `setState`、主题/媒体查询变化等）都会重新发起一次数据库查询；`snapshot.data == null` 时直接返回 `CircularProgressIndicator`，导致已有列表闪回加载态。同时 `history()` 查询整行（含 `rules_json`），`_fromRow` 对每行执行 `jsonDecode` 生成完整 `List<String> rules`；而 `_versionItem` 只使用 `hash`、`ruleCount`、`createdAt`，`rules` 仅在用户点击“对比/回滚”时才需要。仓库已有只查 `id, hash, rule_count, created_at` 的 `_metadata`，但为私有方法且仅用于保存时的旧版本清理。点击“对比”时 `_compare` 在主 isolate 同步调用 FFI `diff(other.rules, current.rules)`，对两份完整规则列表（每份最多 6 万条）做差异计算，期间无 `await`/后台 isolate 包装。
- **判断依据**：静态代码核对；`_versionItem`（`subscription_version_page.dart:327-359`）未读取 `version.rules`；`history()` 未指定 `columns`，默认查询全部列；`_fromRow` 无条件调用 `_decodeRules(row['rules_json'])`；`_compare` 直接同步调用 `RustRuleVersionCore.instance.diff`。
- **影响**：每次重建最多读取并解码 10 份完整规则 JSON（订阅规则可能有数千条，单份上限 6 万条），在主 isolate 上造成卡顿与瞬时内存峰值；列表在非数据变化的重建中闪回加载态，影响体验；对比大版本时主 isolate 同步 FFI 阻塞，页面卡顿甚至 ANR。
- **修复建议**：方案 A（推荐）：将历史查询放入 `StatefulWidget` 的 `initState`/`didUpdateWidget` 缓存 Future（或使用 `FutureProvider.family` 按 `subscriptionId` 缓存），仅在保存新版本/回滚成功后主动失效；列表改用 metadata-only 查询（公开 `historyMeta` 或复用 `_metadata` 返回不含 rules 的 `StoredRuleVersion`），点击对比/回滚时再按 id 读取完整 rules。方案 B：保留 `history()` 但至少缓存 Future 并避免在 `build` 中创建。`_compare` 的 diff 放到后台 isolate 或 Rust 侧流式处理。加载态同时替换为 `CommonCircleLoading`（与 UI-03 一并处理）。
- **修复可能波及的功能**：规则版本历史列表展示、版本对比、版本回滚、保存新版本后的列表刷新、订阅切换。
- **回归测试**：进入规则版本页确认只发起一次查询；切换订阅/保存新版本/回滚后列表正确刷新；点击对比与回滚确认仍能拿到完整规则并正确执行，对比摘要与修复前一致；在规则数较多的订阅上反复触发重建，确认无闪回加载态与明显卡顿；大版本对比时页面不阻塞。
- **验证状态**：待验证（静态代码核对）。

### PERF-07 开发者页数据库占用统计在 build 中创建 Future

- **文件位置**：`android/app/lib/pages/system/developer_page.dart:328-330`、`:349-359`
- **问题描述**：`FutureBuilder<int>(key: ValueKey(revision), future: _databaseBytes())` 在 `build` 中直接调用 `_databaseBytes()`。`_databaseBytes` 对 `StorageContract.allDatabases`（7 个数据库）× 3 个后缀（`''`、`-wal`、`-shm`）逐个执行 `await file.exists()` 与 `await file.length()`，即每次重建最多 21 次 `exists` 与 21 次 `length` 异步文件系统调用。`ValueKey(revision)` 只在 revision 变化时重建 `FutureBuilder` 的 State，但父级每次 `setState` 仍会重新执行 `_databaseBytes()` 并触发一次新的异步统计。
- **判断依据**：静态代码核对；`StorageContract.allDatabases` 共 7 项（`data/db/storage_contract.dart:44-52`）；`_databaseBytes` 在 `build` 的 `FutureBuilder` 参数中直接调用。
- **影响**：开发者页任何状态刷新（如点击刷新、开关切换、revision 之外的 setState）都会重复发起 42 次异步文件系统调用；虽单次开销不大，但属于不必要的 IO 与重建抖动，在低端设备/慢存储上可能造成统计数字闪烁。
- **修复建议**：将 Future 缓存在 State 字段中，仅在 `revision` 变化或用户主动刷新时重新赋值；或改为 `FutureProvider.family` 按 `revision` 缓存。保留 `ValueKey(revision)` 语义不变。
- **修复可能波及的功能**：开发者页数据库占用显示、刷新按钮、数据库清理/重置后的统计更新。
- **回归测试**：打开开发者页确认统计正确显示；触发页面内其他开关/刷新，确认不会重复闪烁；执行数据库清理或重置后确认 revision 变化能刷新统计。
- **验证状态**：待验证（静态代码核对）。

### PERF-08 识别页头像按原始分辨率解码，内存占用偏高

- **文件位置**
  - `android/app/lib/pages/hub/recognition/recognition_common.dart:41-47`（`RecognitionAvatar`）
  - 对比：`android/app/lib/widgets/app_icon_avatar.dart:80-90`（已按 `size * devicePixelRatio` 设置 `cacheWidth`）
- **问题描述**：`RecognitionAvatar` 使用 `Image.memory(bytes, fit: BoxFit.cover, gaplessPlayback: true)`，未设置 `cacheWidth`/`cacheHeight`。头像资源实际尺寸为 480×480 ~ 720×720（实测 `avatars/` 下 20 个头像），默认按 48dp 显示时却按原始像素解码。
- **判断依据**：静态代码核对 + 资源实测。`avatars/` 中 20 个头像尺寸 480×480~720×720；按 ARGB8888 全分辨率解码约 `sum(w*h*4) ≈ 21.19 MB`；若按 DPR 3 的 144px 解码仅约 1.6 MB。`app_icon_avatar.dart` 已使用 `cacheWidth: target.clamp(1, 512)`，说明项目已有正确做法。
- **影响**：识别页/成员列表同时展示多个头像时，图片缓存占用显著偏高（约 21MB vs 约 1.6MB），在低内存设备上增加 GC/重解码压力；头像放大查看时若需要更高清可按需使用原图。
- **修复建议**：在 `_circle` 中读取 `MediaQuery.devicePixelRatioOf(context)`，按 `(diameter * dpr).round().clamp(1, 512)` 设置 `cacheWidth` 与 `cacheHeight`（或只设 `cacheWidth` 保持比例）；保留 `gaplessPlayback` 与 `errorBuilder`。若存在头像大图预览页，预览处单独使用原图解码。
- **修复可能波及的功能**：识别页成员头像、成员详情/编辑页头像、彩虹头像框内头像、头像占位图与加载失败回退。
- **回归测试**：在 DPR 2/3 设备上打开识别页，确认头像清晰度无明显下降、无拉伸变形；滚动成员列表确认内存占用下降（可用 DevTools Memory/Image 面板对比）；彩虹头像框与占位图显示正常；头像加载失败仍回退占位图。
- **验证状态**：待验证（静态代码核对 + 资源尺寸实测，未真机测量内存）。
- **核验标注（2026-12-29）**：问题属实。数据更正：按当前 `avatars/` 下 20 个文件实测尺寸（含 `default_avatar.png` 640×640、`li_avatar.jpg` 682×686、`acetaffy1883_avatar.jpg` 720×720 等）计算 `sum(w*h*4) = 22,938,160 B ≈ 21.88 MB`，并非 21.19 MB；按 DPR 3 的 144px 解码约 1.58 MB（20×144×144×4），与“约 1.6 MB”一致。

### PERF-09 SpeedTicker 每秒刷新通知并同步写状态文件（含 fsync）

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/SpeedTicker.kt:36-46`、`:49-54`（亮屏 1000ms / 熄屏 10000ms）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/FullTunnelVpnService.kt:58-67`（`onTick`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnModeNotification.kt:71-80`（`refresh`/`rerender`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnRuntime.kt:49-69`（`publish`/`status`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/DataPlaneState.kt:74-80`、`:192-228`（`publishStats`/`read`/`writeLocked`）
- **问题描述**：`SpeedTicker` 在亮屏时每 1 秒、熄屏时每 10 秒调用 `onTick`。`onTick` 依次执行：`VpnModeNotification.refresh`（`NotificationStatsLine.compose` 读取 SharedPreferences 并调用 JNI stats/compose，随后 `NotificationManager.notify` 重建通知）、`runtime.publish(broadcast = false)`（`status()` 读取 `isPersistedRunning` SharedPreferences 并调用 `EngineStats.snapshot` JNI，再进入 `DataPlaneState.publishStats`）、`maybeAutoRestart()`。`publishStats` 在 `writeLock` 内先 `readStartConfig`（`read` 读取整个 `state-*.json` 文件并 `JSONObject` 解析），再 `writeLocked` 写临时文件、`out.fd.sync()`、`renameTo`。即亮屏时每秒一次“文件读 + JSON 解析 + 写临时文件 + fsync + rename + 通知重建 + JNI stats”。
- **判断依据**：静态代码核对；`SCREEN_ON_INTERVAL_MS = 1000L`；`publishStats` 无条件调用 `readStartConfig` 与 `writeLocked`；`writeLocked` 中显式 `out.fd.sync()`；`VpnModeNotification.refresh` 在 `hasLiveItems` 时调用 `rerender` -> `manager.notify`。
- **影响**：VPN 运行期间每秒一次磁盘 fsync 与通知重建，增加闪存写入、耗电与系统通知服务负担；持续分配 JSONObject/Map 造成 GC 压力；频繁写状态文件也可能与其它读取方竞争。
- **修复建议**：将速度/统计刷新与状态持久化解耦：通知可按现有频率刷新，但状态文件仅在关键字段（`running`/`phase`/`error`/`startConfig`）变化时写入，或把 stats 持久化降频（如 5~10 秒或仅在广播/停止/切换时写）；`publishStats` 可缓存 `startConfig` 避免每次读文件；评估 `fd.sync()` 是否仅保留在关键状态变更时，保留崩溃恢复所需的关键写入；通知刷新可复用已构建的 Builder/避免重复读 prefs。
- **修复可能波及的功能**：VPN 前台通知速度/统计显示、VPN 状态恢复（进程被杀后 persisted 状态）、连接监控/首页 VPN 状态读取、自动重启逻辑。
- **回归测试**：开启 VPN 观察通知速度每秒更新；杀进程/重启后确认状态恢复正确；切换模式/暂停/停止确认状态文件及时更新；用 systrace/日志确认亮屏时 fsync 频率下降；确认自动重启与看门狗仍正常。
- **验证状态**：待验证（静态代码核对，未真机测量 IO/耗电）。

### PERF-10 主线程同步 SharedPreferences commit / WorkManager / Alarm / 自动备份写入

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupBridge.kt:19-28`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupBootReceiver.kt:7-14`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupScheduler.kt:27-77`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupState.kt:26-40`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/AutoBackupBridge.kt:22-59`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/CrashGuard.kt:19-31`、`:60-75`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/MainActivity.kt:53-62`
- **问题描述**：MethodChannel handler 默认在主线程执行。`AutoCleanupBridge.sync` 主线程调用 `AutoCleanupScheduler.sync`：SharedPreferences `commit()` 写策略、`AutoCleanupState.save` 再次 `commit()`、`AlarmManager.setExactAndAllowWhileIdle`、`WorkManager.enqueueUniqueWork`。`AutoCleanupBootReceiver.onReceive`（`BOOT_COMPLETED`/`MY_PACKAGE_REPLACED`/`TIME_SET`/`TIMEZONE_CHANGED`）同样在主线程直接调用 `AutoCleanupScheduler.install`（内部 `sync` 的 commit/WorkManager/Alarm）与 `enqueueNow`（WorkManager），未使用 `goAsync()`/后台线程。`AutoBackupBridge` 的 `begin`/`append`/`end`/`abort`/`purge`/`info` 在主线程执行（`append` 每 chunk 写文件并 flush）；`consumeCrashRecoveryNotice`/`markStartupHealthy` 主线程调用 `CrashGuard.consumeNotice`/`markHealthy`，内部使用 `commit()`。`MainActivity.onCreate` 主线程调用 `CrashGuard.recordLaunch`，内部使用 `commit()`。
- **判断依据**：静态代码核对；`AutoCleanupBridge.onMethodCall` 未切线程；`AutoCleanupBootReceiver.onReceive` 无 `goAsync`/Thread；`AutoCleanupScheduler.sync` 与 `AutoCleanupState.save` 中均为 `.commit()`；`AutoBackupBridge` 仅 `list`/`read` 使用 `workers.execute`，其余直接执行；`CrashGuard` 中 `recordLaunch`/`markHealthy`/`consumeNotice` 使用 `commit()`。
- **影响**：主线程磁盘同步写入与 WorkManager/Alarm 调度可能造成启动或交互卡顿（尤其低端机/慢存储）；开机/应用升级后广播处理在主线程执行 commit 与 WorkManager 调度，存在广播超时风险；自动备份导入/导出期间每个 chunk 主线程写文件会阻塞 UI。
- **修复建议**：将 `AutoCleanupBridge.sync`、`AutoCleanupBootReceiver.onReceive`（改用 `goAsync()` + 后台线程）、`AutoBackupBridge` 的 `begin`/`append`/`end`/`abort`/`purge`/`info`、`consumeCrashRecoveryNotice`/`markStartupHealthy` 移到已有后台 executor（`AutoBackupBridge` 已有 `workers`）；SharedPreferences 非关键状态改用 `apply()`；`CrashGuard` 的 attempts 计数若需保证崩溃持久化可保留 `commit()` 但放到后台线程，或评估 `apply()` 的落盘时机；`MainActivity.onCreate` 的 `recordLaunch` 可异步执行。
- **修复可能波及的功能**：自动清理调度、开机/升级后自动清理重排、自动备份导入/导出、崩溃恢复提示与启动健康标记、启动崩溃计数。
- **回归测试**：配置自动清理策略并确认定时/WorkManager 调度生效；重启设备/覆盖安装后确认自动清理闹钟与 WorkManager 已重排；执行自动备份导入/导出确认文件完整、无 ANR；模拟连续启动/崩溃确认 attempts 计数与恢复导出仍正确；用 StrictMode/Perfetto 确认主线程无 commit/文件写。
- **验证状态**：待验证（静态代码核对）。

### PERF-11 MethodChannel 桥接层主线程同步读写大文件/日志

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/PlatformBridge.kt:66-68`、`:76`、`:77-78`、`:137-178`、`:243-245`、`:302-304`、`:313-335`、`:352-354`、`:431-434`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/RuntimeLogBridge.kt:51`、`:60-70`、`:88-100`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/RuntimeLogStore.kt:50-65`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/TroubleshootingLogBridge.kt:36`、`:48-59`、`:61-68`、`:85-99`、`:101-125`、`:127-130`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/TroubleshootingLogStore.kt:33-38`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/AppStorageCleaner.kt:40-55`、`:81-105`
  - `android/app/lib/data/backup/request_log_csv_exporter.dart:31`、`:89-93`（每 64K 字符回调 `appendExportChunk`）
- **问题描述**：`PlatformBridge` 的 `onActivityResult` 回调在主线程：导入文档 `readBytes().toString(UTF_8)` 读取整个备份/规则文件；选择字体 `readBytes()`；`readUriText` 读取整个规则文本；`exportText` 主线程 `file.writeText(content)`。`PlatformBridge.appendExportChunk`/`endExportDocument` 在主线程写 chunk 并 `flush`/`close`（Dart CSV 导出每 64K 字符回调一次）；`deleteFontFile`/`readPersistedText` 主线程删除/读取文件；`currentSsid` 主线程执行权限/定位/WiFi 查询。`RuntimeLogBridge` 的 `read` 主线程调用 `RuntimeLogStore.read`：读取最多 3×2MB 运行时日志 + 事件日志 + 启动 `logcat -b crash -d -t 800` 子进程并 `waitFor()`；`readEvents` 主线程读事件文件；`clear` 主线程删文件；`shareText` 主线程写文件；`status` 主线程列日志目录/统计大小，并在捕获中重复调用 `RuntimeLogService.start`。`TroubleshootingLogBridge` 的 `read` 主线程调用 `TroubleshootingLogStore.read`（先 `file.readText()` 全量读再 `take(200_000)`）；`list` 主线程列目录并逐个取文件大小；`shareAll` 主线程读 runtime+crash 并写文件；`download`/`downloadAll` 主线程 `readBytes()` + MediaStore 写；`clearAll` 主线程删文件。`PlatformBridge` 的 `readCrashLogs`、`clearUpdateCache`、`clearCustomBackgroundCache` 也在主线程执行文件遍历/读取/删除。
- **判断依据**：静态代码核对；MethodChannel handler 默认主线程；上述方法均未切到后台线程（对比 `AutoBackupBridge` 的 `list`/`read` 使用 `workers.execute`、`RecognitionAvatarBridge` 使用后台 Thread）。
- **影响**：导入大备份/规则文件、导出 CSV 日志、打开运行日志/故障排查日志、分享/下载日志、清理缓存时主线程阻塞，可能造成明显卡顿或 ANR；`RuntimeLogStore.read` 还会同步启动 logcat 子进程。
- **修复建议**：将上述文件 IO 与子进程调用统一移到后台 executor（可复用 `Threading`/`workers` 或新增 IO executor），完成后在主线程 `result.success`；`RuntimeLogStore.read` 的 crash tail 读取可异步/限制大小；`TroubleshootingLogStore.read` 改为流式读取前 200KB 而非全量读再截断；`PlatformBridge` 的 `appendExportChunk`/`endExportDocument`/`deleteFontFile`/`readPersistedText`/`currentSsid`、`TroubleshootingLogBridge.list`、`RuntimeLogBridge.status` 同样后台执行；`RuntimeLogBridge.status` 避免在状态查询中重复触发 `RuntimeLogService.start`。注意 Activity 销毁时 executor 生命周期（见 PERF-19）。
- **修复可能波及的功能**：备份导入/导出、CSV 日志导出、字体导入/删除、规则导入、运行日志查看/分享/清除/状态、故障排查日志查看/列表/分享/下载/清除、当前 WiFi SSID 获取、缓存清理。
- **回归测试**：导入较大备份/规则文件确认 UI 不卡顿且结果正确；导出 CSV 日志确认文件完整；打开运行日志/故障排查日志确认内容完整、截断标记正确；日志列表大小显示正确；分享/下载/清除日志功能正常；清理更新缓存/自定义背景缓存正常；用 StrictMode 或 Perfetto 确认主线程无长文件 IO。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。路径更正：`request_log_csv_exporter.dart` 实际位于 `android/app/lib/data/export/request_log_csv_exporter.dart`（`:31` 为 `_flushChars = 64 * 1024`，`:88-96` 为 `emit` 满 64K 字符回调 `sink`），并非 `data/backup/`。其余调用点与主线程执行路径核对无误。

### PERF-12 规则页一次性加载全部规则到 Dart 内存，搜索/统计全量遍历

- **文件位置**
  - `android/app/lib/data/db/rule_providers.dart:71-117`、`:277-430`、`:439-458`
  - `android/app/lib/data/db/rule_repository.dart:30`、`:125-158`
  - `android/app/lib/state/rules_providers.dart:361-393`、`:426-455`
  - `android/app/lib/pages/rules/rules_page.dart:284-285`、`:399-400`、`:452-461`
  - `android/app/lib/data/rules/rule_search_index.dart:23-51`
  - `rust/crates/android/diting-rule-core/src/search.rs:148-162`
- **问题描述**：`InitialRulesNotifier._loadKind` 以 `loadPageSize = 800` 循环分页加载每个 `RuleKind` 的全部规则，`_append`/`_flushPending` 把每页追加到 `state`（`next[kind] = [...?next[kind], ...page]`），仅用 24~220ms 延迟平滑，不释放已加载数据；`rulesOfKindProvider` 持有全量列表。`filteredRulesProvider` 在无搜索词时也复制过滤整个列表；有搜索词时 `ruleSearchIndexProvider` 首次 `match` 调用 `_encode(_entries())` 把全部规则编码成 `Uint8List` 传给 native 建索引，之后每次 `match` 线性扫描所有 rows（`search.rs:148-162`）。`ruleListTallyProvider` 每次遍历全部规则与 matched 列表；`rules_page.dart` 每次 build 调用 `ruleSections(visible)` 重新按 source 分组复制列表。
- **判断依据**：静态代码核对；`_flushPending` 中展开合并列表；`RuleSearchIndex.match` 中 `_handle ??= core.buildSearchIndex(_encode(_entries()))`；Rust `matching` 对 `rows` 线性 `contains`。
- **影响**：订阅规则数量大（数万条）时，Dart 侧常驻全量 `MockRule` 对象占用显著内存；每次规则变更/搜索/统计触发全量遍历与列表复制，主 isolate 卡顿；搜索索引首次构建有编码+JNI 拷贝峰值。
- **修复建议**：规则页改为按需分页/虚拟化数据源（如基于 `SliverPrismList` 的懒加载分页，或仅加载当前 source/搜索结果的子集），统计数字由 SQL `COUNT`/聚合查询提供而非遍历全量；搜索改为 SQL `LIKE`/FTS 或 native 侧按需查询，避免把全量规则编码进索引；`ruleSections` 结果按 `visible` 缓存（如 `useMemoized`/provider），避免每次 build 重新分组；`_flushPending` 避免每页复制整个列表（可批量合并或使用不可变持久化结构）。
- **修复可能波及的功能**：规则列表展示、来源筛选、搜索、统计条、规则启用/编辑/删除/批量操作、规则缓存（`RuleListCache`）读写。
- **回归测试**：在数万条订阅规则下打开规则页，确认列表滚动流畅、内存稳定；搜索/筛选/统计结果与原实现一致；启用/编辑/删除/批量添加后列表与统计正确刷新；冷启动/二次进入确认缓存复用正常。
- **验证状态**：待验证（静态代码核对，未在真机大订阅上测量）。

### PERF-13 日志仪表盘 Provider 常驻并随全局 revision 后台重算（含 Isolate.run）

- **文件位置**
  - `android/app/lib/state/log_dashboard_overview_providers.dart:138-303`
  - `android/app/lib/state/log_providers.dart:19-28`
  - `android/app/lib/pages/traffic/traffic_page.dart:42-68`
  - `android/app/lib/state/traffic_view_providers.dart:235-273`（`trafficViewDataProvider` 非 autoDispose，watch revision 后重查 `hourlySeries`/`dailySeries` 与 `dateRange`/`byDate`；`pages/traffic/traffic_all_page.dart:21` 也 watch 它）
  - `android/app/lib/data/rust/rust_log_query_core.dart:71-82`
  - 其他 watch `dnsLogRevisionProvider` 的 provider：`state/log_stats_providers.dart:51`、`state/log_dashboard_providers.dart:86,130,212`、`state/hit_ranking_providers.dart:51`、`state/observability_providers.dart:298,385,422,462`、`state/traffic_providers.dart:169,176`、`state/log_race_providers.dart:107`、`state/log_providers.dart:48`
- **问题描述**：`logDashboardProvider` 是普通 `FutureProvider`（Riverpod 3.5 默认 `isAutoDispose = false`），首次访问后常驻；它 `ref.watch(dnsLogRevisionProvider)`，revision 每次 bump 都会重新执行约 15 次串行 DB 查询（`dns.daily`、`http.daily`、`race.summary`、`race.ranking`、`bootstrap.recent`、`cache.count`、`cache.hits`、`cache.entries`、`dns.recent`、`http.query.recent`、`subscription.total`×2、`subscription.hits`×2、`subscription.rows`），再 `deriveOffThread('overview', ...)` 每次 `Isolate.run` 新建 isolate 并序列化/反序列化大 Map。`traffic_page.dart` 可见时每 30s `_bump()`，且多个其他 keepAlive provider 也 watch 同一 revision，导致一次 bump 触发多处后台重算。`trafficViewDataProvider` 同样是普通 `FutureProvider` 且 watch `dnsLogRevisionProvider`，访问过流量页后即使停留在其它页面，每次 revision bump 也会重新查询小时/日序列与区间排行。
- **判断依据**：静态代码核对 + Riverpod 3.5.0 源码 `future_provider.dart:107`（`super.isAutoDispose = false`）；`deriveOffThread` 使用 `Isolate.run`；`traffic_page.dart:64` 30s 定时 bump。
- **影响**：用户访问过日志/流量页后，即使停留在流量页或其它页面，每 30s 都会触发一轮多查询 + isolate 创建/销毁 + 大 Map 跨 isolate 拷贝，增加 CPU、耗电与内存抖动；多个 provider 同时重算会叠加 DB 压力。
- **修复建议**：将 `logDashboardProvider` 改为 `isAutoDispose: true`（或 `ref.keepAlive` 仅在页面可见时保活），并让页面在不可见时停止 bump；将 30s 定时刷新改为仅当仪表盘/流量页可见时触发，或按需刷新；合并同一 revision 下的多个查询（批量/单次 SQL 聚合）；`deriveOffThread` 可复用长驻 isolate 或数据量小时同步计算，避免每次新建 isolate 与大对象拷贝；检查其它 watch revision 的 keepAlive provider 是否也应按可见性失效。
- **修复可能波及的功能**：日志仪表盘/流量页数据刷新、日志统计、命中排行、可观测性页面、备份/清理后刷新。
- **回归测试**：访问日志页后切到流量页停留 2 分钟，确认无后台重算（日志/DB 查询计数稳定）；回到日志页确认数据刷新；手动刷新/清理/备份后确认 revision bump 正常更新；对比修复前后仪表盘数据一致。
- **验证状态**：待验证（静态代码核对 + Riverpod 源码确认，未真机测量）。

### PERF-14 日志搜索 `%...%` LIKE 全表扫描

- **文件位置**
  - `rust/crates/android/diting-log-query-core/src/sql.rs:130-158`、`:216-244`
  - `rust/crates/android/diting-log-query-core/src/sql.rs:53-107`（`dns_status_clause`/`http_status_clause` 中多处 `message LIKE '%...%'`；`bypassed` 分支无索引前缀）
  - `android/app/lib/data/db/dns_query_repository.dart:133-152`
  - `android/app/lib/data/db/http_request_repository.dart:139-158`
- **问题描述**：`dns.query.recent` 在 `query` 非空时拼接 `AND (queryName LIKE ? OR packageName LIKE ? OR message LIKE ?)`，`like_pattern` 生成 `%query%`，且无时间范围条件；`http.query.recent` 同理对 `authority`/`packageName`/`matchedRule` 做 `%...%`。SQLite 无法使用前缀索引，只能全表扫描 + 排序取 limit；`dns.query.countByPackage`/`http.query.countByPackage` 也全表 `GROUP BY`。状态筛选 `dns_status_clause` 对 `message` 使用多个前导通配符 `LIKE '%blocked_by=...%'`/`'%复写%'` 等；`bypassed` 分支为 `(queryType = 0 OR queryName LIKE 'TCP %' OR queryName LIKE 'UDP %' OR message LIKE '%blocked_by=connection%')`，无 `result` 等可索引前缀，无时间范围时需全表扫描。
- **判断依据**：静态代码核对；`sql.rs` 中 `like_pattern(&query_text)` 与 `LIKE ?`；`dns_log` 虽有 timestamp/packageName 等索引，但 `%...%` 无法利用。
- **影响**：日志量大时搜索卡顿（主 isolate 等待 DB 查询），耗电增加；`countByPackage` 在应用统计页频繁调用时同样全表扫描。
- **修复建议**：为搜索增加时间范围/limit 前置过滤（如默认最近 7 天或按 `timestamp` 倒序扫描到足够结果），或引入 FTS5 虚拟表/维护搜索索引；`%...%` 可改为前缀匹配 `query%`（若产品可接受）或拆分多字段索引；`countByPackage` 可缓存/增量维护或限制时间范围。
- **修复可能波及的功能**：日志页搜索、请求页搜索、应用维度统计、日志导出筛选。
- **回归测试**：在较大日志库上搜索关键字，确认结果与原实现一致且耗时下降；无结果/特殊字符（`%`、`_`）搜索行为正确；应用统计数字一致；导出筛选结果一致。
- **验证状态**：待验证（静态代码核对，未真机大库测量）。

### PERF-15 规则导入/索引编译内存峰值高

- **文件位置**
  - `rust/crates/android/diting-rule-import-core/src/import.rs:22-35`、`:152-165`
  - `rust/crates/android/diting-rule-import-core/src/import.rs:283-290`（`document_hash` 在提供 `knownHash` 时再次 `text.to_string()` 克隆整份文档）、`:304-334`（`canonical_lines` 每块克隆全部 `raw_line`）
  - `rust/crates/android/diting-rule-import-core/src/probe.rs:7-9`
  - `rust/crates/android/diting-rule-core/src/stream.rs:228-247`
  - `android/app/lib/state/subscription_update_providers.dart:429-430`（>2MB 文档在主 isolate `utf8.decode(bytes)`）
  - `android/app/lib/data/rules/rule_import_client.dart:29`（`documentFile.writeAsString(document)` 主 isolate 写整份文档）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RustRuleIndexCompiler.kt:23-58`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/MappedSubscriptionRuleIndex.kt:16-41`
- **问题描述**：`run_request` 用 `std::fs::read_to_string` 把整个文档读入并插入请求 JSON Value（`Value::String(text)`），`run` 又通过 `probe::text` 克隆整个文档 String（`str::to_string()`）；提供 `knownHash` 时 `document_hash` 再 `text.to_string()` 克隆一次整份文档用于计算哈希；`scan_plain_blocks` 预扫描全文，收集 `badfilter_keys` HashSet + `plain_rules` Vec（每条克隆 pattern 与 key）再插入 `PlainAncestors` 两个 HashSet，随后 `next_rules` 再逐行解析一次；`canonical_lines` 每块把全部规则 `raw_line` 克隆到新 `Vec<String>`。Dart 侧 >2MB 文档在 `_importContent` 主 isolate `utf8.decode(bytes)` 生成整份 String，`RuleImportClient.importDocument` 再在主 isolate 把整份文档写入临时文件。Kotlin 侧 `RustRuleIndexCompiler.pack` 用 `ByteArrayOutputStream` 全量序列化规则后 `toByteArray()` 复制，native 返回完整 image ByteArray，`MappedSubscriptionRuleIndex.compileAndLoad` 再 `it.write(image)` 写文件。
- **判断依据**：静态代码核对；上述读写/克隆路径明确；`ByteArrayOutputStream` 扩容与 `toByteArray()` 复制。
- **影响**：大订阅（数万~数十万规则）导入/编译时内存峰值可达文档与索引的多倍，可能触发 OOM 或 GC 卡顿；导入期间主进程/独立进程内存压力大。
- **修复建议**：Rust 侧避免整文档多次克隆（`run` 接收 `&str` 或 `Value` 借用，`probe::text` 返回 `&str`），`scan_plain_blocks` 可流式一遍完成或复用已解析结果；Kotlin 侧 `pack` 可预估大小或直接流式写临时文件，native 编译结果直接写入文件/使用 `FileChannel` 避免整块 ByteArray 复制；`compileAndLoad` 可让 native 直接输出到目标临时文件。
- **修复可能波及的功能**：订阅规则导入、规则索引编译/加载、规则快照构建、规则搜索索引。
- **回归测试**：用大订阅文件（如 10 万行）执行导入与索引编译，确认成功且内存峰值下降（可用 `dumpsys meminfo`/Android Studio Memory 对比）；规则匹配结果与修复前一致；导入失败/取消时临时文件清理正确。
- **验证状态**：待验证（静态代码核对，未真机大文件测量）。

### PERF-16 RuntimeLogService 无退避重启 + 秒级文件名冲突

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/RuntimeLogService.kt:78-113`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/RuntimeLogStore.kt:35-39`
  - `rust/crates/android/diting-log-core/src/store.rs:1-3`
- **问题描述**：`captureLoop` 外层 `while (capturing && generation.get() == token)` 中，若 `reader.readLine()` 返回 null（logcat 进程退出/被系统杀死），内层循环 `break`，finally 清理后立即进入下一轮，没有 sleep/退避；每轮都会 `RuntimeLogStore.newFile` + `trim`。`newFile` 使用 `yyyyMMdd-HHmmss` 秒级时间戳，同一秒内重启会生成同名文件，`file.bufferedWriter()` 默认截断覆盖，导致上一轮日志丢失。Rust `store.rs` 单文件上限 2MB、最多保留 3 个文件，高日志量下 1 秒内即可触发 rotate。
- **判断依据**：静态代码核对；catch 分支有 `Thread.sleep(1000)`，但正常 `readLine() == null` 退出路径无延迟；`newFile` 格式无毫秒/序号。
- **影响**：logcat 异常退出时可能忙循环重启子进程，CPU/电量飙升；同秒重启覆盖日志文件，丢失排查信息。
- **修复建议**：在每轮结束后加入短退避（如 500ms~1s，连续失败指数退避），并检查 `capturing` 状态；`newFile` 文件名加入毫秒或递增序号（或使用 `File.createTempFile` 风格唯一名），避免同秒覆盖；`trim` 可在写入前按保留数量清理。
- **修复可能波及的功能**：运行日志抓取、日志文件轮转/保留、日志导出与故障排查。
- **回归测试**：模拟 logcat 进程被杀（或快速连续启停录制），确认无忙循环、CPU 正常、日志文件不互相覆盖；持续录制确认最多保留 3 个文件且每个不超过 2MB；停止录制后无残留子进程。
- **验证状态**：待验证（静态代码核对）。

### PERF-17 隧道/服务 teardown 在主线程同步执行数据库 flush 与等待

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/FullTunnelVpnService.kt:440-467`、`:480-493`、`:495-510`、`:512-524`、`:553-563`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/EngineDataPlane.kt:78-93`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/TrafficIngest.kt:60-73`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/HttpRequestLogWriter.kt:38-50`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/LogTableWriter.kt:63-74`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerDnsService.kt:151-158`、`:444-455`
- **问题描述**：`FullTunnelVpnService.teardown` 同步调用 `releaseTunnel` -> `plane.close()`；`plane.close()` 依次 `mirror.close()`、`engine.flushLogs()`、清回调、`traffic.close()`（提交最终 flush 并 `get(500ms)` + `awaitTermination(500ms)`）、`http.close()`（同样 500ms×2）、`LogTableWriters.closeAll()`（`drainQueue()` 同步写库）。`onRevoke`、`onDestroy`、`fail` 均在主线程调用 `teardown()`；`maybeAutoRestart` 在 SpeedTicker 线程调用 `teardown`/`startTunnel`。`ServerDnsService.onDestroy` 主线程 `stopEngine` -> `plane.close()`。另外 `LogTableWriters.closeAll()` 是全局 map，可能关闭另一活跃引擎的 writer。
- **判断依据**：静态代码核对；`onRevoke`/`onDestroy` 为系统主线程回调；`TrafficIngest.close`/`HttpRequestLogWriter.close` 中 `get(CLOSE_TIMEOUT_MS)` 与 `awaitTermination`；`LogTableWriter.close` 中 `drainQueue()`。
- **影响**：停止 VPN/服务或系统回收时主线程最多阻塞数百毫秒到数秒（多个 writer 串行等待），可能触发 ANR；`closeAll()` 全局关闭可能影响同进程其它引擎（如服务器与 VPN 同时运行场景）。
- **修复建议**：将 `plane.close()`/`teardown` 的耗时清理放到后台线程（如 `profile.teardownThreadName` 已有线程，或专用 executor），主线程只做状态切换与 `stopSelf`；`onDestroy` 可异步清理并确保进程存活足够时间；`LogTableWriters.closeAll()` 改为按引擎实例关闭各自 writer，避免全局关闭；缩短/并行化 flush 等待超时。
- **修复可能波及的功能**：VPN 停止/撤销/销毁、服务器停止、日志落库完整性、自动重启、看门狗。
- **回归测试**：开启 VPN 产生日志后停止/撤销权限，确认无 ANR、日志尽量落库；服务器启动/停止确认无 ANR；同时运行服务器与 VPN 时停止其中一个，确认另一个日志写入不受影响；自动重启场景确认清理与重启顺序正确。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。表述更正：`fail` 并非只在主线程调用——`TunnelRunner` 的 `onFatal` 回调在隧道线程执行 `fail` -> `teardown`（`TunnelRunner.kt:24-49`、`FullTunnelVpnService.kt:246`、`:396`），`maybeAutoRestart` 的 catch 也在 SpeedTicker 线程调用 `fail`（`:508`）；`onRevoke` 仅在 `reclaimer.shouldFollow()` 分支同步 `teardown()`，否则走 `stopTunnel()`（`releaseTunnel` 在后台线程，`:407-438`、`:512-524`）。主线程同步阻塞路径为 `onDestroy`、`onRevoke` 的 follow 分支以及 `onStartCommand`/网络回调中的 `fail`；问题本身仍成立。

### PERF-18 壁纸导入峰值内存高

- **文件位置**：`android/app/android/app/src/main/kotlin/com/haoze/diting/platform/BackgroundBridge.kt:24-34`、`:130-203`
- **问题描述**：`importImage` 先 `inJustDecodeBounds` 读尺寸，按 `MAX_DIMENSION = 4096`、`MAX_PIXELS = 12_000_000` 计算 `inSampleSize` 解码 `decoded`；若尺寸不等于目标则 `Bitmap.createScaledBitmap` 生成 `scaled` 并回收 `decoded`；`applyOrientation` 可能再创建旋转 bitmap；随后 `Bitmap.createBitmap(scaled.width, scaled.height, ARGB_8888)` 创建 `flattened` 并绘制白底，再压缩 JPEG。12MP 的 ARGB_8888 bitmap 约 48MB，峰值可能同时存在 `decoded`/`scaled`/`oriented`/`flattened` 多份（约 96~144MB+），在普通 `Thread` 执行。
- **判断依据**：静态代码核对；`MAX_PIXELS = 12_000_000.0`；`Bitmap.createBitmap` 与 `createScaledBitmap` 分配。
- **影响**：导入高分辨率壁纸时内存峰值高，低内存设备可能 OOM 或触发频繁 GC；虽在后台线程，仍影响整机内存。
- **修复建议**：降低 `MAX_PIXELS`/`MAX_DIMENSION`（按屏幕分辨率与 DPR 设定合理上限，如 2560×1440 或 4MP）；使用 `BitmapFactory.Options.inPreferredConfig = RGB_565`（若不需要透明）；避免 `flattened` 额外全尺寸拷贝，可直接在 `scaled` 上绘制白底（若可复用）或使用 `Canvas` 绘制到目标 bitmap 后及时 recycle 中间 bitmap；旋转使用 `Matrix` 在解码/缩放阶段一次完成；压缩后及时 recycle。
- **修复可能波及的功能**：自定义背景/壁纸导入、壁纸显示清晰度、横竖屏/EXIF 方向、旧壁纸缓存清理。
- **回归测试**：导入 12MP/48MP 图片确认成功、方向正确、显示清晰度可接受；用 Memory Profiler 确认峰值下降；低内存设备/模拟器确认不 OOM；导入失败/取消时临时文件清理正确。
- **验证状态**：待验证（静态代码核对 + 静态估算，未真机测量）。

### PERF-19 Activity 级桥接 Executor 未在销毁时关闭

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/MainActivity.kt:64-101`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/FlowViewBridge.kt:15`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/rule/RuleTestBridge.kt:20`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/rule/RuleIndexBridge.kt:21`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/RuleImportBridge.kt:30`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/AutomationBridge.kt:17`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerBridge.kt:21`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnBridgeBase.kt:23`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/NotificationBridge.kt:17`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/AutoBackupBridge.kt:16`
- **问题描述**：`MainActivity.configureFlutterEngine` 每次创建新的 bridge 实例（`FlowViewBridge`、`RuleTestBridge`、`RuleIndexBridge`、`RuleImportBridge`、`AutomationBridge`、`ServerBridge`、`VpnBridgeBase`、`NotificationBridge`、`AutoBackupBridge` 等），这些 bridge 各自创建实例级 `Executors.newSingleThreadExecutor`/`newFixedThreadPool(2)`，但 `MainActivity` 没有 `onDestroy` 清理逻辑，bridge 也没有 `shutdown` 调用；`Executors` 默认线程在任务完成后常驻（非 daemon 且 core 线程不超时），Activity 重建（配置变更/多引擎）会累积线程与 executor。
- **判断依据**：静态代码核对；`MainActivity` 无 `onDestroy` 覆写；各 bridge 的 executor 字段无 shutdown 调用。
- **影响**：Activity 重建/FlutterEngine 重建时泄漏线程与队列，长期可能增加内存与线程数；虽然单 Activity 通常只创建一次，但配置变更/多引擎场景存在累积风险。
- **修复建议**：在 `MainActivity.onDestroy` 中调用各 bridge 的 `dispose()`/`shutdown()`，或让 bridge 使用共享的进程级 executor（如 `Threading` 提供的单例）而非各自创建；若 FlutterEngine 由 Activity 持有，确保 `flutterEngine.destroy()` 与 bridge 清理顺序正确。
- **修复可能波及的功能**：所有通过 MethodChannel 调用的原生功能（连接流、规则测试/索引/导入、自动化、服务器、VPN 桥接）、Activity 重建后的通道可用性。
- **回归测试**：旋转屏幕/触发配置变更/重建 Activity 后，确认各桥接功能仍可用；用 `adb shell ps -T` 或线程 dump 确认线程数不随重建增长；正常退出后无线程泄漏。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。表述更正：各 bridge 的线程并非“非 daemon”——`singleThreadExecutor`/`singleThreadScheduledExecutor` 均设置 `isDaemon = true`（`platform/Threading.kt:9-17`），`ServerBridge` 的 `newFixedThreadPool(2)` 也设置 `isDaemon = true`（`server/ServerBridge.kt:21-25`）；但 `Executors` 的 core 线程默认不超时，任务结束后线程仍常驻至进程退出，Activity/FlutterEngine 重建时 executor 与线程仍会累积，问题本身成立。

### PERF-20 ServerDnsService monitor 未 shutdown + 重启退避阻塞 stop

- **文件位置**：`android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerDnsService.kt:287-297`、`:332-334`、`:424-442`、`:444-455`、`:151-158`
- **问题描述**：`startMonitor` 创建 `singleThreadScheduledExecutor("diting-server-monitor")` 并保存到 `monitor`，但 `onDestroy` 只 `worker.shutdown()`，未 `monitor?.shutdownNow()`；`stopInternal` 只 cancel `monitorTask`，scheduler 线程常驻。`checkEngine` 自动重启时 `worker.execute { Thread.sleep(delay) }`，delay 最大 30s（`RESTART_BASE_DELAY_MS shl (restartAttempts - 1)` 上限 `RESTART_MAX_DELAY_MS`），而 `ACTION_STOP` 的 `stopInternal`、`ACTION_RELOAD_RULES`/`APPLY_CONFIG` 都排在同一个单线程 `worker` 后，停止/重载可能被退避 sleep 阻塞最多 30s。
- **判断依据**：静态代码核对；`monitor` 字段在 `onDestroy` 未关闭；`worker.execute` 中 `Thread.sleep(delay)` 与后续 stop 任务同队列。
- **影响**：服务销毁后 monitor 线程泄漏；自动重启退避期间用户点击停止/重载规则响应延迟，甚至服务已停止但后台仍等待 sleep。
- **修复建议**：`onDestroy` 中 `monitor?.shutdownNow()`；将重启退避改为 `ScheduledExecutorService.schedule` 或可取消的延迟任务，而非在 worker 线程 `Thread.sleep`；`stopInternal` 可先设置 `stopRequested` 并取消待执行重启任务，确保停止/重载不被阻塞。
- **修复可能波及的功能**：服务器启动/停止/自动重启、规则重载、配置应用、服务销毁。
- **回归测试**：触发引擎异常退出进入自动重启退避，期间点击停止/重载规则，确认立即响应；销毁服务后确认 monitor 线程退出；正常启动/停止/重启流程功能不变。
- **验证状态**：待验证（静态代码核对）。

### PERF-21 RuleSnapshotStore 构建 cosmetic/scriptlet 等全量 JSON 内存峰值

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotStore.kt:20-74`、`:93-171`、`:232-249`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotDao.kt:109-116`、`:136-264`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotPayload.kt:23-45`
- **问题描述**：`buildSnapshot` 中 `subscriptionRows` 在 `specialRowsOnly = false` 时把全部订阅规则加载到 `ArrayList<EnabledRule>`；`RuleSnapshotPayload.encode` 用 `ByteArrayOutputStream` 全量序列化后 `toByteArray()` 复制，`RuleSnapshotNative.buildSnapshotBytes` 再返回 ByteArray，`buildSnapshotJson` 又 `toString(Charsets.UTF_8)` 复制成 String。`buildCosmeticRulesJson`/`buildScriptletRulesJson`/`buildRemoveParamRulesJson`/`buildIpRulesJson`/`buildRequestRulesJson` 先把全量查询结果加载成 List（`RuleSnapshotDao` 各 `query*` 方法），再构建 `JSONObject`/`JSONArray` 并 `.toString()` 复制；`buildScriptletRulesJson` 还按 key 分组并解析 `argsJson`。
- **判断依据**：静态代码核对；上述 DAO 查询均无分页/流式；`ByteArrayOutputStream.toByteArray()` 与 `toString(UTF_8)` 复制。
- **影响**：规则数量大时构建快照/规则 JSON 产生多份全量副本，内存峰值高，可能 OOM 或 GC 卡顿；在引擎启动/规则刷新路径上影响启动速度。
- **修复建议**：快照编码改为流式写入 `OutputStream`/临时文件（避免 `ByteArrayOutputStream` + `toByteArray()` 双份）；`buildSnapshotJson` 直接写文件或流式输出 UTF-8；cosmetic/scriptlet 等 JSON 构建可流式输出（`JsonWriter`/手写 JSON 流）或分页查询，避免先加载全量 List 再建 JSONObject 树；`RuleSnapshotDao` 可提供游标回调/分页接口。
- **修复可能波及的功能**：规则快照构建、引擎启动规则加载、cosmetic/scriptlet/remove-param/ip/request 规则下发、规则刷新。
- **回归测试**：在大规则集下触发快照构建/引擎启动，确认规则生效且内存峰值下降；cosmetic/scriptlet/ip/request 规则行为与修复前一致；快照文件内容可被 native 正常解析；规则更新后快照刷新正确。
- **验证状态**：待验证（静态代码核对，未真机大规则集测量）。

### PERF-22 全局搜索每次输入重建索引并重复小写化

- **文件位置**
  - `android/app/lib/state/global_search_providers.dart:26-39`
  - `android/app/lib/data/search/global_search_index.dart:33-63`、`:298-355`
  - `android/app/lib/pages/search/global_search_page.dart:30-36`
- **问题描述**：全局搜索 Provider 在每次查询词变化时调用 `buildGlobalSearchIndex(...)` 重新构造全部 `GlobalSearchEntry`（含 l10n 字符串拼接），再执行 `filterGlobalSearch`；`matchScore` 对每个 token、每条 entry 重复调用 `title.toLowerCase()`、`subtitle.toLowerCase()`、`keywords`、`group.toLowerCase()`；搜索输入框 `onChanged` 无防抖，每次按键都触发上述重建与过滤。
- **判断依据**：静态代码核对；`buildGlobalSearchIndex` 在 `global_search_index.dart:298-355` 每次全量构造条目；`matchScore` 在循环内重复小写化；`global_search_page.dart:30-36` 直接监听输入变化，无 `DebouncedSearchField` 或定时器防抖（项目已有 `ui/debounced_search_field.dart`）。
- **影响**：搜索页输入时主 isolate 每次按键都做数百条条目构造 + 多次字符串小写化，输入卡顿、GC 压力增大；页面打开即构建全量索引。
- **修复建议**：将索引构建改为 Provider 缓存（依赖 l10n/数据源变化而非 query），query 变化只做过滤；`GlobalSearchEntry` 预计算小写字段（`titleLower`/`subtitleLower`/`keywordsLower`/`groupLower`）避免每次匹配重复 `toLowerCase`；搜索框接入防抖（如 150-200ms）或使用现有 `DebouncedSearchField`；保留原有匹配排序与结果跳转逻辑。
- **修复可能波及的功能**：全局搜索页的搜索、结果排序、分组、空状态、点击跳转。
- **回归测试**：输入中英文关键词确认结果与排序与修复前一致；快速连续输入确认无卡顿、无重复结果；切换语言后确认索引文案更新；清空搜索确认恢复默认列表；点击结果跳转正确。
- **验证状态**：待验证（静态代码核对，未真机测量输入耗时）。

### PERF-23 备份导入/导出全量内容多份拷贝 + 主 isolate 同步 FFI

- **文件位置**
  - `android/app/lib/data/backup/backup_exporter.dart:72-131`
  - `android/app/lib/data/backup/backup_importer.dart:115-167`、`:200-207`
  - `android/app/lib/data/backup/backup_import_snapshot.dart:4-148`、`:162-188`
  - `android/app/lib/data/db/rule_backup_restore.dart:101-123`
  - `android/app/lib/pages/hub/config/config_transfer_webdav.dart:164-172`
  - `android/app/lib/data/native/auto_backup_bridge.dart:93-104`、`android/app/android/app/src/main/kotlin/com/haoze/diting/platform/AutoBackupStore.kt:149-170`（`read` 用 `file.readText(Charsets.UTF_8)` 全量读入）
  - `android/app/lib/data/db/kernel_core.dart:137-166`
  - Rust：`rust/crates/android/diting-backup-core/src/ffi.rs:27-35`、`export.rs:11-66`、`import.rs:65-118`
- **问题描述**：导出路径 `export()` 用 `StringBuffer` 拼接后 `toString()` 复制；`exportTo` 调 `RustBackupCore.exportDocument` 返回完整 content String 再 `_chunks` 做 substring 复制；WebDAV 上传用 `actions.export` 全量 String。导入路径把完整 content 传入 Rust `importDocument`；`_current(target)` 先加载全部 `block_rule`/`allow_rule` 行；`_jsonError` 在解析失败时 `jsonDecode(content.trim())` 全量再解析；`backup_import_snapshot.dart` 的 `_ruleRows` 查询 `block_rule`/`allow_rule` 全部行（含订阅规则，无过滤）；`rule_backup_restore.dart` 的 `_databaseOnly` 全量 `jsonDecode` + `jsonEncode`。Rust 侧 `ffi.rs` 用 `serde_json::from_slice` 解析整个请求 Value，`export.rs` 克隆 `fields` 并 pretty 序列化，`import.rs` 的 `check_envelope` 再次 `from_str` content、`record/data/current` clone；`kernel_core.dart` 每次调用 `utf8.encode(jsonEncode(request))` + FFI + `jsonDecode(utf8.decode(...))`。
- **判断依据**：静态代码核对；上述路径均在主 isolate 同步执行 FFI 与全量 JSON 编解码；`backup_import_snapshot.dart` 查询无来源过滤。
- **影响**：规则/订阅数量大时备份导出/导入产生多份全量字符串副本，主 isolate 阻塞导致 UI 卡顿甚至 OOM；WebDAV 上传/下载期间内存占用高；导入失败时额外全量解析放大耗时。
- **修复建议**：导出改为流式写文件/分块上传（Rust 侧直接写 `OutputStream` 或分块返回，避免完整 String 与 substring 复制）；导入改为流式/分块读取并解析，Rust 侧避免重复 `from_str` 与 clone（借用/移动字段）；`_ruleRows` 增加来源过滤（仅用户规则）或分页；`_jsonError` 仅在错误路径做有限长度解析或直接使用解析器错误信息；`kernel_core.dart` 大请求可考虑在后台 isolate 执行 FFI 或减少 JSON 往返。
- **修复可能波及的功能**：本地备份导出/导入、WebDAV 备份上传/下载、数据库恢复、规则备份恢复、备份格式兼容性。
- **回归测试**：导出备份后重新导入，确认规则/设置/订阅恢复一致；WebDAV 上传/下载备份成功；损坏 JSON 导入给出正确错误提示；大规则集下导入/导出内存与耗时下降；旧版本备份文件仍可导入。
- **验证状态**：待验证（静态代码核对，未真机大备份测量）。

### PERF-24 规则版本回滚在主 isolate 同步解析与批量写库

- **文件位置**
  - `android/app/lib/pages/hub/subscription/subscription_version_page.dart:161-207`
  - `android/app/lib/data/rules/rule_importer.dart:132-193`、`:195-277`、`:279-355`
  - `android/app/lib/data/rules/rust_rule_core.dart:200-216`、`:250-285`
- **问题描述**：版本回滚时 `streamParseCategorized(version.rules.join('\n'))` 先把版本规则合并成大字符串再 `utf8.encode`；每个 chunk 调用 `importer.import(chunk, ...)`；`removeRulesBySource(staging)`、`commitStaging` 均同步调用 FFI `RustRuleStoreCore.instance.plan` 并执行 DB transaction。`rule_importer.dart` 的 `import` 构建全部规则 JSON body 后同步 `plan`，`_runPlan` 批量执行；`importDocument` 在 Android 走 `RuleImportClient`，非 Android 走 `Isolate.run`；`removeRulesBySource`/`setSourceEnabled`/`commitStaging`/`_sweepOrphans` 均为同步 FFI + DB；`rust_rule_core.dart` 的 `streamParse` 做 `utf8.encode` + native 拷贝，`RuleStreamParse.next` 解码 chunk。
- **判断依据**：静态代码核对；回滚路径在 UI 事件回调中直接 await 同步 FFI/DB 操作，无后台 isolate；版本规则最多 6 万条（`subscription_update_providers.dart:461-487` `maxVersionSnapshotRules=60000`）。
- **影响**：大版本回滚时主 isolate 长时间阻塞，页面卡顿/ANR 风险；合并大字符串与多次 chunk 导入产生额外内存峰值。
- **修复建议**：回滚流程整体迁移到后台 isolate（或复用 `RuleImportClient` 的文档导入通道）；避免 `join('\n')` 合并大字符串，改为逐条/分块流式解析；`removeRulesBySource`/`commitStaging` 等批量操作放到后台执行并显示进度；保留原有版本切换、规则替换与清理语义。
- **修复可能波及的功能**：订阅版本历史回滚、规则导入、规则来源删除/启用、staging 提交与孤儿清理。
- **回归测试**：对含大量规则的订阅执行版本回滚，确认规则内容与回滚前版本一致、旧规则被清理、页面不卡顿；回滚过程中取消/失败可恢复；小版本回滚功能不变；规则列表与引擎加载结果正确。
- **验证状态**：待验证（静态代码核对，未真机大版本测量）。

### PERF-25 请求日志 CSV 导出最大 5 万行时全量加载 + 两次 JSON 往返 + 主 isolate 排序

- **文件位置**
  - `android/app/lib/data/export/request_log_export_options.dart:9-10`
  - `android/app/lib/data/export/request_log_csv_exporter.dart:33-113`
  - `android/app/lib/data/db/dns_query_repository.dart:154-173`
  - `android/app/lib/data/db/http_request_repository.dart:179-198`
  - `android/app/lib/data/rust/rust_log_query_core.dart:43-59`
  - Rust：`rust/crates/android/diting-log-query-core/src/sql.rs:245-290`
- **问题描述**：导出默认 1000 行、最大 50000 行；`DnsQueryRepository.export` 与 `HttpRequestRepository.export` 各最多取 5 万行，合并为 `ObservedRequest` 列表后在主 isolate `sort`，再流式写 CSV；两个 repository 的 `export` 通过 `RustLogQueryCore.instance.plan` + `rows` 做两次 FFI JSON 往返，`rows` 把全部原始行作为 JSON 传给 Rust 再解码回来。
- **判断依据**：静态代码核对；`request_log_csv_exporter.dart:33-113` 全量加载并排序；`rust_log_query_core.dart:43-59` 的 `rows` 全量 JSON 编解码；SQL 本身有索引/limit（`sql.rs:245-290`）。
- **影响**：导出 5 万行时主 isolate 构造 5 万个对象、排序与 JSON 往返，内存峰值高、导出期间 UI 卡顿。
- **修复建议**：导出放到后台 isolate 执行；SQL 层合并/排序（UNION ALL + ORDER BY + LIMIT）或分页流式读取，避免 Dart 侧全量排序；`rows` 改为直接返回结构化结果或分块传输，减少一次 JSON 往返；保留原有导出字段、排序与文件保存位置。
- **修复可能波及的功能**：请求日志 CSV 导出（DNS/HTTP 合并、时间范围、行数限制、文件分享）。
- **回归测试**：分别导出 1000 行与 50000 行，确认 CSV 行数、字段、排序与修复前一致；导出期间页面可交互；空数据/仅 DNS/仅 HTTP 场景正常；文件可被分享/打开。
- **验证状态**：待验证（静态代码核对，未真机 5 万行测量）。
- **核验标注（2026-12-29）**：问题属实。补充更正：`exportTo` 对 DNS 与 HTTP 两个 repository 各传入 `limit`（最大 50000），合并后最多可达 10 万行再截断到 `limit`（`request_log_csv_exporter.dart:43-78`），因此导出 5 万行且同时包含两种来源时，主 isolate 实际最多构造/排序 10 万个 `ObservedRequest`，并非 5 万个。

### PERF-26 删除订阅后 `rule_version` 历史未清理 + 版本历史无总量上限 + 主 isolate `jsonEncode` 大列表

- **文件位置**
  - `android/app/lib/data/db/subscription_repository.dart:277-289`
  - `android/app/lib/state/subscription_providers.dart:267-280`
  - `android/app/lib/data/db/rule_version_repository.dart:136-199`
  - `android/app/lib/state/subscription_update_providers.dart:461-487`
  - `android/app/lib/data/cleanup/cleanup_plan.dart:131-139`
  - Rust：`rust/crates/android/diting-cleanup-core/src/plan.rs:107`、`:136`
- **问题描述**：`SubscriptionRepository.deleteById` 只删 `subscription_auto_update_item` 和 `subscription`，未删 `rule_version`；`subscription_providers.dart` 的 `remove(id)` 只 `removeRulesBySource` + `deleteById` + 释放本地文件，未删 `rule_version`。`RuleVersionRepository.recordVersion` 每次在主 isolate `jsonEncode(rules)`，保留 `RustRuleVersionCore.record` 默认 `DEFAULT_MAX_VERSIONS=10`、`MAX_VERSIONS_LIMIT=50`，每版本存完整 `rules_json`，单订阅最多 10×6 万条规则；`history` 每次 `ensureTable` 执行 CREATE TABLE/INDEX IF NOT EXISTS。`cleanup_plan.dart` 与 Rust `plan.rs` 仅“清理订阅/清理规则版本”会删 `rule_version`。
- **判断依据**：静态代码核对；`deleteById` SQL 未涉及 `rule_version`；`recordVersion` 在主 isolate 同步编码；版本表无全局总量/字节上限。
- **影响**：删除订阅后其版本历史仍占用数据库空间且成为孤儿数据；多订阅/大规则集下 `rule_version` 持续膨胀，数据库体积与备份/快照复制成本增大；记录版本时主 isolate 编码大列表造成卡顿。
- **修复建议**：`deleteById`（或 `remove(id)`）同步删除对应 `rule_version` 行（注意事务与失败回滚）；为版本历史增加全局/每订阅字节或条数上限（如按总规则数/总字节裁剪最旧版本），并在清理计划中纳入孤儿版本清理；`recordVersion` 的 `jsonEncode` 移到后台 isolate 或由 Rust 侧直接序列化写入；`history` 的 `ensureTable` 仅在首次打开执行一次。保留现有版本保留数量与回滚功能。
- **修复可能波及的功能**：订阅删除、订阅版本历史记录/回滚、数据清理计划、数据库体积与备份。
- **回归测试**：删除订阅后确认 `rule_version` 对应行被删除且其它订阅版本不受影响；多次更新订阅确认版本数量上限与最旧版本裁剪正确；回滚仍可用；清理计划执行后孤儿版本被清理；记录版本时 UI 不卡顿。
- **验证状态**：待验证（静态代码核对，未真机测量数据库占用）。

### PERF-27 订阅规则导入结果大 JSON 重复读取与主 isolate 解码

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/RuleImportBridge.kt:177-188`
  - `android/app/lib/data/rules/rule_import_client.dart:21-59`
  - `android/app/lib/data/rules/rule_importer.dart:195-277`
  - `android/app/lib/state/subscription_update_providers.dart:449-487`
  - Rust：`rust/crates/android/diting-rule-import-core/src/import.rs:131-139`
- **问题描述**：`RuleImportBridge` 的 worker 读取 `resultPath.readText()` 后通过 `ChannelResults.success(result, text)` 把完整结果 JSON 发回 Dart；`rule_import_client.dart` 忽略 channel 返回值，自己再 `resultFile.readAsString()` + `jsonDecode`（主 isolate）；Rust 导入结果含 `versionRules`（最多 6 万条规则字符串）；`rule_importer.dart` 解析 `answer['versionRules']` 为 `List<String>`；`subscription_update_providers.dart` 的 `_recordVersion` 再 `jsonEncode` 写库。
- **判断依据**：静态代码核对；结果 JSON 被 Kotlin 读取一次、经 MethodChannel 传输一次、Dart 再读取并解码一次；`versionRules` 规模由 `maxVersionSnapshotRules=60000` 限制。
- **影响**：大订阅导入时结果 JSON 在 Kotlin/Dart 间重复拷贝与解码，主 isolate 阻塞、内存峰值高；MethodChannel 传输大字符串也可能触发平台通道大小/性能问题。
- **修复建议**：Kotlin 侧只回传结果文件路径/摘要，不把完整 JSON 放入 channel 返回值；Dart 侧在后台 isolate 读取并解码结果文件（或由 Rust 侧直接写入数据库/版本表，仅返回统计信息）；`versionRules` 可流式写入版本存储，避免在 Dart 侧构造完整 `List<String>` 后再 `jsonEncode`。
- **修复可能波及的功能**：订阅规则导入、版本历史记录、导入进度与结果展示、导入失败提示。
- **回归测试**：导入大订阅规则，确认规则数量、版本历史内容与修复前一致；导入进度与结果提示正常；导入失败/取消可恢复；小订阅导入功能不变；内存峰值下降。
- **验证状态**：待验证（静态代码核对，未真机大订阅测量）。

### PERF-28 应用启动主线程执行遗留清理与状态文件读取

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/DitingApplication.kt:17-35`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/ServerModeRetirement.kt:31-85`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/RuntimeEventLog.kt:44-55`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/DataPlaneState.kt:82-126`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/StateBroadcaster.kt:13-48`
- **问题描述**：`DitingApplication.onCreate` 在主线程执行 `RuntimeEventLog.install`（读文件长度）、`FloatingLogOverlay.register`、`observeDataPlane`（调 `DataPlaneState.isRunning` 读 2 个 state JSON + `StateBroadcaster.broadcast`）、`ServerModeRetirement.purge`、`AutomationNetworkObserver.start`；仅 `ScheduleController`/`AutoCleanupScheduler` 放后台线程。`ServerModeRetirement` 每次进程启动 `ran` 重置，主线程执行 `deleteSharedPreferences`、`deleteDatabase`×5、`File(rule-index/dns).deleteRecursively()`、`deleteNotificationChannel`、`commit()`；`RuntimeEventLog.install` 主线程 `active.length()`；`DataPlaneState.isRunning/detail` 读 state 文件 + JSON 解析；`StateBroadcaster.detail` 再读 state 文件。
- **判断依据**：静态代码核对；上述调用均在 `Application.onCreate` 同步执行；`ServerModeRetirement.purge` 的删除操作与 `commit()` 在主线程。
- **影响**：冷启动主线程执行磁盘 IO（文件长度、JSON 读取、SharedPreferences commit、数据库删除、目录递归删除），拖慢启动、增加 ANR 风险；遗留目录大时更明显。
- **修复建议**：将 `ServerModeRetirement.purge`、`RuntimeEventLog.install` 的文件检查、`DataPlaneState` 初始状态读取移到后台线程/延迟初始化；`observeDataPlane` 初始广播可延后到首帧后或后台读取完成后；保留清理语义与状态监听注册时机（确保服务启动前完成必要清理）。
- **修复可能波及的功能**：应用冷启动、旧服务器模式数据清理、运行事件日志、数据面状态广播、自动化网络监听。
- **回归测试**：冷启动测量启动耗时与主线程卡顿；存在遗留服务器模式数据时确认清理仍执行；数据面状态在首页显示正确；运行事件日志正常记录；自动化网络监听正常触发。
- **验证状态**：待验证（静态代码核对，未真机测量启动耗时）。

### PERF-29 `DataPlaneState.rates/detail/isRunning` 每次读取状态文件并 JSON 解析，主线程高频调用

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/DataPlaneState.kt:82-126`、`:192-228`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnBridgeBase.kt:43-44`
  - `android/app/lib/state/dashboard_providers.dart:54-82`
  - `android/app/lib/pages/home/home_page.dart:44-48`
  - `android/app/lib/data/vpn/vpn_bridge.dart:250-252`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerBridge.kt:36-37`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerDnsService.kt:115-134`、`:592-607`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerPortRedirect.kt:103-116`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerPreference.kt:38-41`、`:76-80`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerBridge.kt:139`（`StatusStreamHandler.emit`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/QuickActionActivity.kt:41-45`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/tile/DitingTileService.kt:37`、`:72`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnServiceApi.kt:46`、`:51`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnStartConfigStore.kt:49-51`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/watchdog/VpnReclaimer.kt:32-37`、`:68`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/AutomationPauseReceiver.kt:21`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/StateBroadcaster.kt:27`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/control/BlockPauseBridge.kt:39`、`:50`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/DitingApplication.kt:44-58`
- **问题描述**：`DataPlaneState.read` 每次 `file.readText` + `JSONObject` 解析；`VpnBridgeBase` 的 `status`/`trafficRates` 在主线程直接调用 `DataPlaneState.detail/rates`；`SpeedSeriesNotifier` `pollInterval` 1s、`pollOnAttach true`，`poll` 调 `_controller().trafficRates()`；首页可见时 attachPolling；`vpn_bridge.dart` 通过 MethodChannel `trafficRates` 调用；`ServerBridge` 的 `stop`/`status` 主线程调 `ServerDnsService.stop/status` -> `DataPlaneState.isRunning/detail`；`ServerBridge.StatusStreamHandler.emit` 在监听回调线程（主线程）调用 `DataPlaneState.detail`；`ServerDnsService` 未运行时 `stop` 调 `ServerPortRedirect.clear()`，`waitFor(3s)` 主线程可能阻塞；`ServerPortRedirect.clear` `waitFor(3, SECONDS)`；`DitingApplication` 启动时 `isRunning` 读 2 个 state 文件。此外大量主线程路径直接读取 `DataPlaneState` 状态文件：`QuickActionActivity` 快捷操作、`DitingTileService` 磁贴点击/刷新、`VpnServiceApi` 启停校验、`VpnStartConfigStore.current`、`VpnReclaimer.shouldFollow/onReleased`（`onRevoke`/watchdog 主线程）、`ServerDnsService.onStartCommand` 读取 `startConfig`/`ServerPreference`、`ServerPreference.resolve/lastDnsConfig`、`AutomationPauseReceiver`/`BlockPauseBridge` 通过 `StateBroadcaster.broadcast` 读取 `DataPlaneState.detail`。
- **判断依据**：静态代码核对；`DataPlaneState.read` 无内存缓存；`VpnBridgeBase` 方法在主线程执行；`SpeedSeriesNotifier` 1s 轮询；`ServerPortRedirect.clear` 使用 `waitFor(3, SECONDS)`；上述调用点均在主线程（Activity/Service/Receiver/BroadcastReceiver 回调或 EventChannel 监听回调）直接调用 `DataPlaneState`。
- **影响**：首页/服务器页每秒触发主线程文件读取 + JSON 解析，增加主线程 IO 与 CPU 占用；`ServerBridge.stop` 在未运行时可能阻塞主线程最多 3 秒，存在 ANR 风险；快捷操作、磁贴、VPN 启停/回收、服务器启动、暂停广播等路径也都会在主线程读文件+解析 JSON，状态文件损坏或存储慢时影响响应。
- **修复建议**：`DataPlaneState` 增加内存缓存（状态变化时更新，读取走缓存/原子引用），避免每次读文件；`VpnBridgeBase` 的 `status`/`trafficRates` 改为后台线程读取或直接返回缓存；`ServerBridge` 的 `stop`/`status` 移到后台线程；`ServerPortRedirect.clear` 的 `waitFor` 放到后台线程并缩短/异步化；`QuickActionActivity`/`DitingTileService`/`VpnReclaimer`/`ServerDnsService.onStartCommand`/`StateBroadcaster` 等路径改用缓存读取或异步读取；保留原有状态字段与广播语义。
- **修复可能波及的功能**：首页速度曲线、VPN 状态/速率显示、服务器状态与停止、端口重定向清理、数据面状态广播、快捷操作/磁贴启停、VPN 回收、服务器启动配置、自动化暂停广播。
- **回归测试**：首页停留观察速度曲线与状态显示正常；VPN 连接/断开状态正确；服务器启动/停止/状态查询正常且不卡主线程；端口重定向清理仍生效；数据面状态变化广播及时；快捷操作/磁贴启停、VPN 回收、服务器启动、自动化暂停后状态显示正确。
- **验证状态**：待验证（静态代码核对，未真机测量主线程耗时）。

### PERF-30 数据库快照备份在每次进程首次打开数据库时全量复制

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AppDatabase.kt:36-110`、`:190`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/DatabaseRecoveryStore.kt:49-82`、`:120-192`、`:194-226`、`:276-288`
  - `android/app/lib/data/db/database_file_recovery.dart`
- **问题描述**：`AppDatabase.open` 首次每个 DB 调 `DatabaseRecoveryStore.check`，成功后 `snapshots.execute { DatabaseRecoveryStore.backup(...) }`；`check` 调 `inspect`，`inspect` 打开只读 DB 执行 `PRAGMA quick_check(1)`；`backup` 若 `snapshotIsCurrent` 为 false 则 `snapshotLocked` 复制主 DB+WAL 到 staging、checkpoint、`inspect`、`current.sqlite` 有效时再复制到 `previous.sqlite`、替换 `current.sqlite`、写 `source.stamp`；`MAX_SNAPSHOT_BYTES=2GB`；`snapshotIsCurrent` 比较 DB/WAL length+mtime，任何写入后下次启动都会重新全量复制；无 `database-backups` 清理逻辑（仅 `database_file_recovery.dart` 读取恢复）；`AppDatabase.preflight` 也调 `DatabaseRecoveryStore.check`。
- **判断依据**：静态代码核对；`snapshotIsCurrent` 以 length+mtime 判断，日志库写入后 mtime 变化即触发全量复制；`backup` 在单线程 executor 执行但会复制主 DB+WAL 并可能保留 `current.sqlite`+`previous.sqlite` 两份快照。
- **影响**：日志/流量数据库较大时，每次进程启动（只要上次运行有写入）都会全量复制数据库与 WAL，产生数百 MB 磁盘 IO 与额外磁盘占用（最多 2GB×2 快照/库），拖慢启动并增加存储消耗；`quick_check` 也随库增大变慢。
- **修复建议**：改为增量/定期快照（如按时间间隔或仅在检测到异常/升级前备份），或使用 SQLite backup API/增量页复制；限制快照总占用并清理旧快照；`snapshotIsCurrent` 可结合写入计数/脏标记避免每次启动全量复制；保留损坏恢复能力与 `MAX_SNAPSHOT_BYTES` 上限。
- **修复可能波及的功能**：数据库损坏检测与恢复、数据库快照备份、启动流程、磁盘占用。
- **回归测试**：正常启动/写入/再次启动，确认不再每次全量复制且数据库可正常打开；模拟数据库损坏确认仍能从快照恢复；快照文件大小与数量符合上限；清理旧快照后恢复仍可用。
- **验证状态**：待验证（静态代码核对，未真机测量复制耗时与磁盘占用）。

### PERF-31 Rust 规则快照构建内存放大（OrderedSet 双份存储 + 字段克隆 + 全量 JSON 字符串）

- **文件位置**
  - `rust/crates/android/diting-rule-core/src/snapshot.rs:38-75`（`build` 调用 `load`/`block_export`/`allow_export`，再 `serde_json::to_string(&document)` 生成完整 JSON 字符串）
  - `rust/crates/android/diting-rule-core/src/snapshot.rs:77-99`（`OrderedSet` 同时保存 `items: Vec<String>` 与 `seen: HashSet<String>`，`insert` 对每个 pattern 执行两次 `to_string()`）
  - `rust/crates/android/diting-rule-core/src/snapshot.rs:188-259`（`classify` 对每条规则 clone `pattern`/`source`/`app_scope`/`denyallow`/`dns_type`，并构建 `Part`/`Bucket`/`Special`/`Inverted`）
  - `rust/crates/android/diting-rule-core/src/snapshot/payload.rs:40-143`（`decode` 把 packed payload 全量解码为 `SnapshotInput`，每条规则分配多个 String）
  - `rust/crates/android/diting-rule-core/src/jni_bridge.rs:51-64`（`convert_byte_array` 复制输入，`build` 返回 String 后 `byte_array_from_slice` 再复制到 Java byte[]）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotNative.kt:20-25`（返回完整 ByteArray）
- **问题描述**：规则快照构建路径在 Rust 侧把 packed payload 全量解码为 `SnapshotInput`（每条规则多个 String），`classify` 再克隆字段到 `Part`/`Bucket`/`Special`/`Inverted`，`OrderedSet` 对每个精确规则 pattern 同时存 `Vec` 与 `HashSet` 两份字符串，最后 `serde_json::to_string` 生成完整 JSON 字符串；JNI 入口/出口再各复制一次字节数组。Kotlin 侧 `RuleSnapshotStore` 也已记录为 PERF-21，本项为 Rust 侧额外放大。
- **判断依据**：静态代码核对；`OrderedSet::insert` 两次 `to_string()`；`classify` 多处 `.clone()`；`build` 返回 `String`；`jni_bridge.rs` `convert_byte_array` 与 `byte_array_from_slice` 复制。
- **影响**：大规则集构建快照时内存峰值显著放大（解码结构 + 克隆结构 + 双份 pattern + JSON 字符串 + JNI 字节数组），可能 OOM 或 GC/分配卡顿；与 PERF-21 叠加。
- **修复建议**：`OrderedSet` 改为只存一份（如 `IndexSet` 或 `Vec` + 借用索引/`HashSet<Box<str>>` 共享，或去重后只保留 `Vec`）；`classify` 尽量移动（`into_iter`）而非 clone 字段；`build` 改为流式写 `serde_json::Serializer` 到 `Vec<u8>`/输出流，避免中间 String；JNI 侧可考虑直接写文件/流式返回或复用缓冲区；保留快照 JSON 结构与去重/排序语义。
- **修复可能波及的功能**：规则快照构建、引擎规则加载、规则刷新、规则快照文件内容。
- **回归测试**：大规则集下构建快照，确认 JSON 内容与修复前一致（字段、去重、顺序、app_rules、special/inverted 规则）；引擎加载后规则匹配行为不变；内存峰值下降；小规则集与空规则集正常。
- **验证状态**：待验证（静态代码核对，未真机大规则集测量）。

### PERF-32 规则行/订阅卡禁用态使用 Opacity 包裹整行/整卡，触发 saveLayer

- **文件位置**
  - `android/app/lib/pages/rules/rules_rows.dart:24-39`（`_RuleRow` 根据 `protected`/`enabled` 用 `Opacity(opacity: 0.75/1.0/0.5)` 包裹整个 `ListItem`）
  - `android/app/lib/pages/subscriptions/subscriptions_cards.dart:185-189`（`SubscriptionCard` 用 `Opacity(opacity: entry.enabled ? 1 : 0.6)` 包裹整个卡片内容）
  - `android/app/lib/pages/home/widgets/home_headline.dart:24-41`（首页标题区用 `Opacity(opacity: opacity[HomeLayer.powerButton] ?? 1)` 包裹带动画的 `HomePowerButton`，并用 `Opacity(opacity: opacity[HomeLayer.poem] ?? 1)` 包裹诗句文本；`home_power_button.dart:80-123` 含 `AnimationController` + `AnimatedBuilder`）
  - `android/app/lib/state/appearance_providers.dart:208-236`（`HomeOpacityNotifier` 默认值 1.0，用户可在外观设置中调低到 0.1）
  - 对照：`android/app/lib/pages/observability/domain_detail_parts.dart:211-217`（`_QuickAction` 禁用态 `Opacity(0.55)`，数量少）
- **问题描述**：规则列表中禁用/只读规则行、订阅列表中禁用订阅卡使用 `Opacity` 包裹整行/整卡；当 opacity < 1 时 Flutter `RenderOpacity` 会为每个子项创建 saveLayer/离屏合成层。规则列表与订阅列表使用懒加载 sliver，但可见区域内若有大量禁用项，滚动时每行/每卡独立图层增加合成开销。首页标题区同样用 `Opacity` 包裹电源按钮与诗句：默认透明度 1.0 时 `RenderOpacity` 不建层，但用户调低透明度后，`HomePowerButton` 内部的 `AnimationController`/`AnimatedBuilder` 每帧重绘都会触发 saveLayer，首页常驻时持续产生离屏合成开销。
- **判断依据**：静态代码核对；`Opacity` 包裹 `ListItem`/`CommonCard` 整棵子树；Flutter `RenderOpacity` 在 alpha < 255 时 pushOpacity（saveLayer）；规则/订阅列表均为可滚动列表。
- **影响**：大量禁用规则/订阅时滚动帧率下降、GPU 合成压力增大；低端设备更明显。
- **修复建议**：禁用态改为对文字/图标/背景颜色应用 alpha（如 `color.withValues(alpha: ...)` 或 `DefaultTextStyle`/`IconTheme` 颜色调整），避免整行 saveLayer；若必须整体淡化，可仅对轻量内容使用 `Opacity` 或使用 `ColorFiltered` 以外的方式；保留禁用/只读的视觉区分与交互禁用逻辑。
- **修复可能波及的功能**：规则列表禁用/只读行显示、订阅列表禁用卡片显示、首页标题区电源按钮与诗句透明度设置、相关点击/开关交互。
- **回归测试**：大量禁用规则/订阅下滚动，确认帧率改善且视觉区分仍明显；启用/禁用切换后样式正确；只读规则提示与点击行为不变；浅色/深色主题下颜色正确；调低首页按钮/诗句透明度后视觉与修复前一致、按钮动画流畅。
- **验证状态**：待验证（静态代码核对，未真机帧率测量）。
- **核验标注（2026-12-29）**：问题属实。机制表述更正：Flutter 3.50.3 的 `RenderOpacity` 通过 `OpacityLayer`（`updateCompositedLayer`）实现，`OpacityLayer.addToScene` 仅在 `alpha < 255` 时调用 `builder.pushOpacity` 进入离屏合成，并非 `saveLayer`；`alpha == 255` 时走 `pushOffset` 快速路径，但 `alwaysNeedsCompositing` 在 `alpha > 0` 时仍为 true、仍会创建 `OpacityLayer` 并作为 repaint boundary（`rendering/proxy_box.dart:886-966`、`rendering/layer.dart:2160-2195`），因此“默认透明度 1.0 时 `RenderOpacity` 不建层”不准确，应表述为“不产生 opacity 离屏合成”。

### PERF-33 请求导出应用选择器一次性构建全部应用行并触发全部图标加载

- **文件位置**
  - `android/app/lib/pages/observability/request_export_apps_sheet.dart:42-110`（`ListView(children: [... for (final app in visible) ListItem(... AppIconAvatar ...)])`）
  - `android/app/lib/widgets/app_icon_avatar.dart:27-72`（每个 `AppIconAvatar` 在 `initState` 调 `appIconsProvider.notifier.request([packageName])`）
  - `android/app/lib/state/installed_apps_providers.dart:67-140`（`AppIconsNotifier` 每批 24 个加载图标，缓存上限 240）
  - `android/app/lib/state/observability_providers.dart:382-417`（`requestAppCountsProvider` 全表 `countByPackage`，已记录为 PERF-14）
- **问题描述**：导出应用选择器使用 `ListView(children: ...)` 一次性构建 `visible` 中全部应用行（应用数量取决于有请求记录的包名数量，可能数百个），每个 `AppIconAvatar` 在 `initState` 立即请求图标；`AppIconsNotifier` 按 24 个一批加载图标并触发状态更新，导致打开选择器时同时创建大量 `ListItem`/`AppIconAvatar` 并排队加载全部图标。搜索框 `onChanged` 直接 `setState` 重建全部行，无防抖。
- **判断依据**：静态代码核对；`ListView(children:)` 非懒加载；`AppIconAvatar.initState` 无条件 `request`；`AppIconsNotifier` 批处理与缓存淘汰逻辑；`SearchField` 无防抖。
- **影响**：应用数量多时打开导出应用选择器卡顿、图标批量加载占用 CPU/内存；搜索输入时整表重建。
- **修复建议**：改为 `ListView.builder`/`SliverPrismList` 懒加载，仅可见行创建 `AppIconAvatar` 并请求图标；搜索输入加防抖（如 150-200ms）；`AppIconsNotifier` 可限制并发/按可见性请求；保留全选/取消、搜索过滤与选中状态逻辑。
- **修复可能波及的功能**：请求日志导出应用选择器、应用图标加载与缓存、导出范围选择。
- **回归测试**：应用数量多时打开选择器确认首屏快速显示、滚动加载图标正常；搜索过滤结果与修复前一致；全选/取消/选中状态正确；导出结果不变；图标缓存淘汰正常。
- **验证状态**：待验证（静态代码核对，未真机测量打开耗时）。
- **核验标注（2026-12-29）**：问题属实。行号更正：`ListView` 与 `for (final app in visible)` 实际位于 `request_export_apps_sheet.dart:64-124`（`:42-110` 未覆盖完整循环）。

### PERF-34 故障排查日志内容页一次性渲染最多 20 万字符 `SelectableText`

- **文件位置**
  - `android/app/lib/pages/hub/troubleshooting/troubleshooting_log_content_page.dart:90-132`（`FutureBuilder` 读取后直接 `AppSelectableText(text, ...)` 渲染完整内容）
  - `android/app/lib/ui/selectable_text.dart:43-71`（`AppSelectableText` 内部为 Material `SelectableText`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/TroubleshootingLogStore.kt:16`、`:36-37`（`MAX_READ_CHARS = 200_000`，`text.take(MAX_READ_CHARS)`）
  - `android/app/lib/data/native/troubleshooting_log_bridge.dart:59-64`、`:157`（`truncated` 标记）
- **问题描述**：日志内容页把最多 20 万字符的日志一次性交给 `SelectableText` 渲染；`SelectableText` 需要为整段文本做布局、选区与语义计算，且在 `PageBody` 滚动视图中作为单个大文本节点存在。日志读取本身已记录为 PERF-11（全量读再截断），本项为渲染侧开销。
- **判断依据**：静态代码核对；`TroubleshootingLogStore` 上限 200,000 字符；`AppSelectableText` 直接使用 `SelectableText`；页面无分页/虚拟化/分段渲染。
- **影响**：打开大日志内容页时首帧布局耗时高、滚动/选择卡顿、内存占用高；低端设备可能明显掉帧。
- **修复建议**：将日志内容按行/块分页或虚拟化渲染（如 `ListView.builder` 按行/分段），或降低预览上限并提供“分享/导出完整日志”入口；保留 `truncated` 提示与复制/选择能力；若需全文选择，可提供“全选复制”按钮而不是一次性渲染全部文本。
- **修复可能波及的功能**：故障排查日志内容页、日志分享/下载、截断提示。
- **回归测试**：打开接近 20 万字符的日志，确认首屏快速显示、滚动流畅、可复制/选择；截断提示仍显示；分享/下载完整日志功能不变；小日志显示与修复前一致。
- **验证状态**：待验证（静态代码核对，未真机大日志测量）。

### PERF-35 主题预览 `_demoSchemes` 全局缓存无上限，自定义颜色可无限增长

- **文件位置**
  - `android/app/lib/widgets/appearance/theme_preview.dart:9-18`（`_demoSchemes` 全局 `Map<(Color, Brightness, bool), ColorScheme>`，`demoColorScheme` 用 `??=` 永久缓存）
  - `android/app/lib/widgets/appearance/theme_preview.dart:20-37`（`warmDemoSchemes` 对每个 seed 调度 idle task 预生成并缓存）
  - `android/app/lib/pages/appearance/theme_page.dart:201-210`（build 中调用 `warmDemoSchemes` 与 `demoColorScheme`）
  - `android/app/lib/pages/appearance/appearance_color_page.dart:178-180`（每个 `_PaletteSwatch` 调 `demoColorScheme`）
  - `android/app/lib/state/appearance_providers.dart:92-100`（`ThemeColorNotifier.add` 无数量上限）
- **问题描述**：主题预览用全局 `_demoSchemes` 缓存每个 `(seed, brightness, pureBlack)` 生成的 `ColorScheme`，缓存无上限、无淘汰；`ThemeColorNotifier.add` 允许用户无限添加自定义颜色，每个颜色在色板页/主题页都会生成并永久缓存 light/dark（及 pureBlack）多份 `ColorScheme`；`warmDemoSchemes` 还会在主题页空闲时预生成所有颜色方案。
- **判断依据**：静态代码核对；`_demoSchemes` 为顶层 `final Map` 且无清理逻辑；`demoColorScheme` 使用 `??=`；`ThemeColorNotifier.add` 仅检查重复，无上限；`warmDemoSchemes` 遍历所有 seeds 调度 idle task。
- **影响**：用户添加大量自定义颜色后，`ColorScheme` 缓存与 idle 预生成任务持续增长，增加内存占用与主题页/色板页卡顿；长期使用可能累积。
- **修复建议**：为 `_demoSchemes` 增加 LRU/容量上限（如 64/128），或仅缓存当前选中/可见色板；`ThemeColorNotifier.add` 增加合理上限（如 12/16 色）并在 UI 提示；`warmDemoSchemes` 仅预热当前可见/常用颜色，避免一次调度大量 idle 任务；保留颜色预览与主题切换功能。
- **修复可能波及的功能**：主题色页色板、主题页预览、动态取色、自定义颜色添加/删除。
- **回归测试**：添加多个自定义颜色后色板/主题预览颜色正确；超过上限时提示且不崩溃；删除颜色后预览正常；主题切换/纯黑模式预览正确；内存占用不再随颜色数量无限增长。
- **验证状态**：待验证（静态代码核对，未真机测量内存）。

### PERF-36 AutoCleanupServiceLoop 生命周期与 VPN/服务器服务不匹配

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupServiceLoop.kt:9-39`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/FullTunnelVpnService.kt:235`、`:477`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerDnsService.kt:201`、`:151-158`、`:332-372`、`:444-455`
- **问题描述**：`AutoCleanupServiceLoop` 是进程级单例（`executor: ScheduledExecutorService?`），`start()` 在 `FullTunnelVpnService.startTunnel` 与 `ServerDnsService.launch` 中调用，但 `stop()` 只在 `FullTunnelVpnService.releaseResources()` 中调用；`ServerDnsService.stopEngine()`/`onDestroy()` 从不停止该循环。结果：(1) 仅运行服务器模式后停止服务器，`diting-auto-cleanup` 线程与每小时清理任务仍常驻直到进程结束；(2) 服务器与 VPN 同时运行（或先后启动）时停止 VPN，`releaseResources()` 会停掉共享循环，服务器失去服务内每小时清理（只剩 WorkManager/Alarm 兜底）；(3) `ServerDnsService.checkEngine` 自动重启路径（`:332-372`）也不会重新 `start()` 该循环。
- **判断依据**：静态代码核对；`rg AutoCleanupServiceLoop` 仅 `FullTunnelVpnService.kt:235,477` 与 `ServerDnsService.kt:201` 三处调用，`ServerDnsService` 无 `stop()` 调用；`AutoCleanupServiceLoop.start` 以 `executor != null` 去重，`stop` 直接 `shutdownNow()` 并置空，无引用计数/所有者区分。
- **影响**：服务器停止后残留后台线程与每小时清理任务（线程/调度泄漏）；VPN 停止误停服务器清理循环，导致服务器运行期间清理时机延后；两种模式切换时清理行为不一致。
- **修复建议**：为 `AutoCleanupServiceLoop` 引入所有者集合或引用计数（如 `acquire(owner)`/`release(owner)`，仅当无活跃所有者时 `shutdownNow()`），或在 `ServerDnsService.stopEngine()/onDestroy()` 中按当前是否仍有 VPN 运行决定是否停止；`ServerDnsService` 自动重启路径需保证重启后循环处于运行态。保留每小时 `AutoCleanupRunner.runDue` 语义与 WorkManager/Alarm 兜底。
- **修复可能波及的功能**：自动清理服务内定时循环、VPN 普通/简洁模式启停、服务器模式启停与自动重启、自动清理策略执行时机。
- **回归测试**：仅启动服务器后停止，确认 `diting-auto-cleanup` 线程退出且不再执行清理；同时/先后启动服务器与 VPN，停止 VPN 后确认服务器仍按小时执行清理；仅启动 VPN 后停止，确认循环停止；服务器自动重启后确认清理循环仍运行；WorkManager/Alarm 兜底清理仍正常。
- **验证状态**：待验证（静态代码核对）。

### PERF-37 ScheduleBootReceiver 在主线程打开/查询数据库并调度 WorkManager/Alarm

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/ScheduleBootReceiver.kt:8-17`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/ScheduleController.kt:27-34`、`:46-58`、`:60-71`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/AutomationSchedule.kt:17-46`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AppDatabase.kt:36-110`
  - `android/app/android/app/src/main/AndroidManifest.xml:220-229`（接收器运行在主进程）
- **问题描述**：`ScheduleBootReceiver.onReceive` 在 `BOOT_COMPLETED`/`TIME_SET`/`TIMEZONE_CHANGED`/`MY_PACKAGE_REPLACED` 时于主线程直接调用 `ScheduleController.syncNext(appContext)` 与 `ScheduleController.install(appContext)`。`syncNext` -> `AutomationSchedule.nextDue` 会 `AppDatabase.open(context, GLOBAL)`（进程内首次打开执行 `DatabaseRecoveryStore.check`：打开只读库执行 `PRAGMA quick_check(1)` 并调度快照备份）并查询 `automation_rule` 全表、逐行 `JSONObject` 解析 `spec_json`；随后 `ScheduleController.sync` 在主线程写 SharedPreferences、`AlarmManager.setExactAndAllowWhileIdle` 与 `WorkManager.enqueueUniqueWork`；`install` 再调用 `WorkManager.enqueueUniquePeriodicWork`。整个 `onReceive` 未使用 `goAsync()`/后台线程。
- **判断依据**：静态代码核对；`ScheduleBootReceiver.onReceive` 无 `goAsync`/Thread；`AutomationSchedule.nextDue` 直接 `AppDatabase.open` + `db.query`；`ScheduleController.sync/install` 直接调用 AlarmManager/WorkManager；对比 `ScheduleAlarmReceiver.kt:19-29` 已使用 `goAsync()` + 后台线程。
- **影响**：开机、系统时间/时区变化或应用升级后主线程执行数据库打开/quick_check/查询、JSON 解析与 WorkManager/Alarm 调度，可能造成广播处理超时（ANR）或开机后卡顿；规则数量多时 `nextDue` 逐行解析耗时更明显。
- **修复建议**：参照 `ScheduleAlarmReceiver` 使用 `goAsync()` + 后台线程/共享 executor 执行 `syncNext` 与 `install`，完成后 `pendingResult.finish()`；`AutomationSchedule.nextDue` 可只查询 `spec_json` 中需要的字段或限制规则数量，避免逐行完整解析；保留开机/时间变化后重排定时任务与心跳安装语义。
- **修复可能波及的功能**：自动化定时规则在开机/时间变化/应用升级后的重排、定时心跳 WorkManager、定时闹钟、自动化规则触发。
- **回归测试**：重启设备/修改系统时间/时区/覆盖安装后，确认定时规则仍按预期触发、Alarm 与 WorkManager 已重排；用 StrictMode/Perfetto 确认 `ScheduleBootReceiver` 主线程无数据库打开/查询与 WorkManager 调用；无自动化规则时也能正常完成。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。表述更正：`AutomationSchedule.nextDue` 查询 `automation_rule` 时带 `enabled = 1` 条件（`AutomationSchedule.kt:22-30`），并非全表扫描；逐行 `JSONObject` 解析 `spec_json` 属实。

### PERF-38 PermissionsBridge.states() 在主线程枚举全部已安装应用

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/PermissionsBridge.kt:40-56`、`:70-79`
  - `android/app/lib/state/permission_providers.dart:11-17`
  - `android/app/lib/pages/mode/mode_onboarding_steps.dart:106`、`lib/pages/mode/mode_onboarding_widgets.dart:157`
  - `android/app/lib/pages/appearance/settings_parity_pages.dart:128`、`:224`
  - `android/app/lib/pages/hub/storage/log_retention_page.dart:73`、`:84`、`:91`、`:103`
  - `android/app/lib/state/health_providers.dart:30`
- **问题描述**：`PermissionsBridge.onMethodCall("states")` 在主线程执行 `states()`；其中 `isAppListGranted()` 在 `GET_INSTALLED_APPS` 权限未授予时调用 `activity.packageManager.getInstalledApplications(0).any { ... }`，在应用声明了 `QUERY_ALL_PACKAGES` 的情况下会一次性枚举并分配全部已安装应用的 `ApplicationInfo` 列表（数百个），属于主线程 PackageManager binder 调用与对象分配。`states()` 还会在主线程调用 `VpnService.prepare`、`Settings.canDrawOverlays`、`PowerManager.isIgnoringBatteryOptimizations` 等 binder 调用。Dart 侧 `permissionStatesProvider` 在启动/引导页/设置页/日志保留页/健康页构建或恢复时调用 `states()`。
- **判断依据**：静态代码核对；`PermissionsBridge.onMethodCall` 未切线程；`isAppListGranted` 直接调用 `getInstalledApplications(0)`；`AndroidManifest.xml:10-12` 声明 `QUERY_ALL_PACKAGES` 与 `com.android.permission.GET_INSTALLED_APPS`；Dart 调用点见上。
- **影响**：冷启动、进入引导/设置/日志保留/健康页或 onResume 刷新权限状态时，主线程执行全量应用枚举与多次 binder 调用，应用数量多或低端设备上可能造成首帧/交互卡顿。
- **修复建议**：将 `states()` 的检测放到后台 executor（`PermissionsBridge` 可复用 `Threading.singleThreadExecutor`），完成后通过 `ChannelResults.success` 回主线程；`isAppListGranted` 可缓存结果或仅在必要时检查；`request` 因需要 Activity 仍保留主线程。保留原有权限状态字段与请求流程。
- **修复可能波及的功能**：权限状态展示（引导页、设置页、日志保留页、健康页）、权限请求、应用列表错误态。
- **回归测试**：冷启动与进入上述页面确认权限状态正确、无主线程长耗时；授予/撤销权限后刷新状态正确；请求 VPN/通知/应用列表/电池优化/悬浮窗权限流程不变；应用数量多时页面打开不卡顿。
- **验证状态**：待验证（静态代码核对）。

### PERF-39 AutoCleanupRunner.trimToLimit 每批全表 COUNT(*) 导致大批量清理 O(n²) 扫描

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupRunner.kt:109-116`、`:126-143`、`:145-169`（`trimToLimit`/`countRows`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupCategory.kt:46-47`（`maxRowsLimit` 数据库类别上限 10,000,000）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupSettings.kt:15-20`（`maxRows` 归一化）
- **问题描述**：`trimToLimit` 在 `while (true)` 中每删除一批（最多 5000 行）就重新执行一次 `SELECT COUNT(*) FROM table`（`countRows`），再执行 `DELETE ... WHERE rowid IN (SELECT rowid FROM table ORDER BY orderColumn ASC, rowid ASC LIMIT ?)`；当表行数远超 `maxRows` 时，迭代次数约为 `(count - maxRows) / 5000`，每次 `COUNT(*)` 都全表/全索引扫描，整体退化为 O(n × 批次数)。另外 `dns_cache` 类别的 `orderColumn` 为表达式 `COALESCE(lastHitAt, createdAt)`，无表达式索引，`ORDER BY` 需要全表扫描+排序（当前 `dns_cache` 由镜像限制最多 200 行，影响小）。`deleteOlderThan` 对 `dns_cache` 的 `timeColumn` 同样是 `COALESCE(...)` 表达式，无索引可用。
- **判断依据**：静态代码核对；`trimToLimit` 循环内调用 `countRows`；`AutoCleanupCategory` 的 `dnsCache` 使用 `COALESCE(lastHitAt, createdAt)`；`DatabaseSchemaRepair.kt:23-51` 未为 `COALESCE(...)` 建表达式索引。
- **影响**：用户为日志/流量表开启“最大行数”且表数据量大时，自动清理会执行大量全表统计与逐批删除事务，耗时显著增加、长时间占用数据库连接，可能拖慢同库写入与页面查询；`dns_cache` 的表达式排序/过滤在行数增长时也会全表扫描。
- **修复建议**：`trimToLimit` 先统计一次总数并计算需删除的 `excess`，循环按批删除直到累计删除达到 `excess`（或 `deleted <= 0`），避免每批重新 `COUNT(*)`；可将多批删除合并到事务中；为 `dns_cache` 增加 `lastHitAt`/`createdAt` 索引或改用可索引列排序/过滤；保留 `BATCH_ROWS` 分批以避免长事务锁库。
- **修复可能波及的功能**：自动清理数据库类别（DNS/HTTP/竞速/引导日志、流量统计、DNS 缓存）、最大行数策略、定时/手动清理。
- **回归测试**：构造超过 `maxRows` 的大表并开启最大行数清理，确认最终行数等于 `maxRows`、清理耗时明显下降、无过度删除；关闭最大行数时行为不变；`dns_cache` 清理结果正确；清理期间日志写入不被长时间阻塞。
- **验证状态**：待验证（静态代码核对，未真机大表测量）。

### PERF-40 automation_event 表无清理策略，长期运行无限增长

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/automation/AutomationEngine.kt:166-193`（`recordEvent` 每次规则命中 `INSERT INTO automation_event`）
  - `android/app/lib/data/db/automation_repository.dart:78-90`（`events` 查询 `LIMIT 200`，`logEvent` 插入）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/AutoCleanupCategory.kt:3-53`（清理类别不含 `automation_event`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/DatabaseSchemaRepair.kt:17-21`、`:53-57`（表与索引）
  - `android/app/lib/data/db/database_schema.dart:327`、`:337-338`
- **问题描述**：`automation_event` 在每次自动化规则触发时由 Kotlin `AutomationEngine.recordEvent` 与 Dart `AutomationRepository.logEvent` 插入一行；查询只取最近 200 条（`ORDER BY ts DESC LIMIT 200`），但没有任何删除/裁剪逻辑，`AutoCleanupCategory` 的 8 个清理类别也不包含该表。长期运行（尤其网络变化/定时规则频繁触发）会持续累积事件行。
- **判断依据**：静态代码核对；全仓库 `rg automation_event` 仅见建表/索引、插入与查询，无 `DELETE`/清理；`AutoCleanupCategory.values()` 不含 `automation_event`。
- **影响**：数据库文件持续增长，增加存储占用；`AppDatabase` 快照备份（PERF-30）每次全量复制该库，库越大启动/备份 IO 越高；事件表索引增大也会拖慢插入。属于长期存储/IO 累积问题，非内存泄漏。
- **修复建议**：将 `automation_event` 纳入自动清理类别（按天数/最大行数，默认保留如 30 天或 1000 行），或在 `logEvent`/`recordEvent` 插入后按 `ts` 裁剪旧记录（如保留最近 N 条）；保留最近事件查询与自动化历史展示语义。
- **修复可能波及的功能**：自动化事件历史展示、自动化规则触发记录、自动清理设置页、数据库快照备份体积。
- **回归测试**：反复触发自动化规则后确认 `automation_event` 行数受上限/保留天数约束；最近 200 条事件仍可正常查询展示；自动清理执行后旧事件被删除；数据库文件大小不再无限增长。
- **验证状态**：待验证（静态代码核对，未真机长期运行测量）。
- **核验标注（2026-12-29）**：问题本身成立，但判断依据有误。“没有任何删除/裁剪逻辑”“无 `DELETE`/清理”不准确——手动“数据清理”中存在 `CleanupAction.automationEvents`，会通过 `_plan.automationEventsTable`（即 `automation_event`）执行 `deleteAllRows` 清空整表（`data_cleanup_service.dart:103`、`:304-310`、`cleanup_plan.dart:138`、`cleanup-core/src/plan.rs:135`），`_clearAllLocalData` 也会执行该动作。但自动清理类别（`AutoCleanupCategory` 8 项）确实不包含 `automation_event`，也没有按时间/条数的保留或裁剪逻辑，长期运行仍会持续增长。

### PERF-41 规则快照构建的 SQL 全表扫描（指纹 COUNT/SUM + special 订阅规则 LIKE '%*%'）

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotDao.kt:268-304`（`ruleFingerprint`/`computeFingerprint`/`countFingerprint`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotDao.kt:109-116`（`enabledSpecialSubscriptionRules` 的 `LIKE '%*%'` OR 条件 + GROUP BY）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/core/rule/RuleSnapshotStore.kt:29-36`、`:48-58`、`:232-249`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/rule/RuleTestBridge.kt:46-50`（每次规则测试都构建快照）
- **问题描述**：`RuleSnapshotStore.buildSnapshot` 调用 `dao.ruleFingerprint()`（`:29` 与 `:34` 各一次，按 `PRAGMA data_version` 缓存）；缓存失效时 `computeFingerprint` 对 `block_rule`/`block_rule_source`/`allow_rule`/`allow_rule_source`/`rewrite_rule`/`rewrite_rule_source` 共 6 张表各执行一次 `SELECT COUNT(*), SUM(id|ruleId), SUM(enabled) FROM table` 全表扫描。当索引可用（`specialRowsOnly = true`）时，`subscriptionRows` 改走 `enabledSpecialSubscriptionRules`，其 `WHERE ... AND (r.isWildcard = 1 OR r.pattern LIKE '%*%' OR r.appScope IS NOT NULL OR ...)` 带前导通配符 `LIKE` 与 OR 条件，并对 `block_rule`/`allow_rule` 与 source 表 JOIN 后 `GROUP BY`，仍是对全部订阅规则的全表扫描。`RuleTestBridge.check` 每次测试都会调用 `buildSnapshotJson` + `buildRewriteRulesJson`。
- **判断依据**：静态代码核对；`countFingerprint` 无 WHERE 条件；`enabledSpecialSubscriptionRules` 使用 `LIKE '%*%'` 与多列 OR；`RuleSnapshotStore.buildSnapshot` 在隧道启动、规则重载、服务器规则重载、规则测试路径调用。
- **影响**：订阅规则数量大（数万条）时，每次规则变更后的首次快照构建/规则测试/隧道启动都要对规则表做多次全表扫描与 GROUP BY，增加启动/重载/测试耗时与 CPU/IO 占用；规则测试页每次点击“测试”都会触发。
- **修复建议**：指纹改为基于 SQLite 元数据/触发器维护的版本号或仅统计 `MAX(id)`/`COUNT(*)` 等轻量聚合（或由写入方递增版本）；`enabledSpecialSubscriptionRules` 可增加持久化的 `isSpecial` 标记列/索引（导入时计算）或拆分为多个可走索引的查询（`isWildcard=1`、`appScope IS NOT NULL` 等 UNION），避免 `LIKE '%*%'` 全表扫描；`RuleTestBridge` 可缓存最近一次快照（按规则版本失效）避免每次测试重建。
- **修复可能波及的功能**：规则快照构建、订阅索引编译/复用、隧道启动规则加载、服务器规则重载、规则测试页。
- **回归测试**：大订阅规则集下触发隧道启动/规则重载/规则测试，确认规则生效结果与修复前一致、耗时下降；规则新增/删除/启用/禁用后指纹变化并触发索引重建；`special` 规则（通配符/应用范围/正则/denyallow/dnsType）仍被正确包含；规则测试结果一致。
- **验证状态**：待验证（静态代码核对，未真机大规则集测量）。

### PERF-42 订阅下载未在读取过程中限制大小，超大响应全量缓存在内存

- **文件位置**
  - `android/app/lib/data/subscriptions/subscription_fetcher.dart:15`（`maxSubscriptionBytes = 2MB`）、`:290-314`（读取完成后才判断 `body.length > maxSubscriptionBytes`）、`:327-335`（`_readBody` 无上限 `BytesBuilder`）
  - `android/app/lib/state/subscription_update_providers.dart:222-240`（`_skipLargeImport` 在下载完成后才询问）、`:429-430`（`text ?? utf8.decode(bytes)` 在主 isolate 解码大文档）
  - `android/app/lib/data/rules/rule_import_client.dart:29`（`documentFile.writeAsString(document)` 主 isolate 写整份文档）
- **问题描述**：`HttpSubscriptionFetcher._readBody` 用 `BytesBuilder(copy: false)` 循环读取响应体，未在读取过程中检查累计大小；`maxSubscriptionBytes`（2MB）仅在 `_request` 读完整个 body 后用于决定是否 `Utf8Decoder.convert`，`_skipLargeImport` 也要等下载完成后才弹出确认。若订阅源返回超大响应（异常/恶意/误配置，数十~数百 MB），会先把全部字节缓存在内存中，再决定是否跳过；`SubscriptionFetchResult` 同时保留 `content`（String）与 `bodyBytes`（Uint8List），≤2MB 时两份并存；>2MB 且用户确认导入时，`_importContent` 在主 isolate 执行 `utf8.decode(bytes)` 生成整份 String，再经 `RuleImportClient.importDocument` 写临时文件。
- **判断依据**：静态代码核对；`_readBody` 无长度判断/中断；`maxSubscriptionBytes` 只在读取后使用；`_skipLargeImport` 在 `fetch` 返回后调用。
- **影响**：超大订阅响应会一次性占用大量内存（可能 OOM/被系统杀进程），下载进度期间内存持续增长；大文档在主 isolate 解码/写文件造成卡顿。
- **修复建议**：在 `_readBody` 中累计字节数，超过上限（如 `maxSubscriptionBytes` 或可配置硬上限）时立即停止读取并关闭响应/客户端，返回明确的“响应过大”失败结果（或保留确认流程但先截断并提示）；`SubscriptionFetchResult` 避免同时长期持有 `content` 与 `bodyBytes`（按需解码或只保留一种）；>2MB 文档的解码/写临时文件放到后台 isolate 或直接流式写入文件。
- **修复可能波及的功能**：订阅添加/更新、镜像回退、大订阅确认、本地订阅导入、规则导入。
- **回归测试**：模拟返回超过上限的响应，确认下载在达到上限时中止、内存不持续增长、给出正确错误提示；正常订阅（≤2MB）与需确认的大订阅（略超 2MB）流程不变；镜像回退仍正常；导入结果与修复前一致。
- **验证状态**：待验证（静态代码核对，未真机大响应测量）。

### PERF-43 批量规则编辑页每次按键复制全部现有规则并重新解析全文

- **文件位置**
  - `android/app/lib/pages/rules/batch_editor_page.dart:36`（`_onTextChanged` 每次输入 `setState`）、`:38-43`（`_parsed` getter 每次构建都构造 `existing` 集合并调用 `parseRuleLines`）、`:46`（`_submit` 再次调用 `_parsed`）、`:95-98`（`build` 中调用 `_parsed`）
  - `android/app/lib/state/rules_providers.dart:336-338`（`rulesOfKindProvider` 返回该类型全部规则）、`:484-512`（`parseRuleLines` 将 `existing` 展开复制到 `seen` 并逐行解析）
- **问题描述**：`BatchEditorPage` 的 `_parsed` getter 每次调用都会遍历 `rulesOfKindProvider(_kind)` 的全部规则构造 `existing` Set（复制所有 `pattern` 字符串），再调用 `parseRuleLines`，后者又用 `{...existing}` 复制一份 `seen` 并对文本框全文 `split('\n')` 解析。`_controller` 的监听器每次输入都 `setState`，导致每按一个键都执行一次“全量规则集合复制 + 全文解析”；`build` 中调用一次、`_submit` 再调用一次。规则页按 PERF-12 已把全部规则加载到 Dart 内存，订阅规则可达数万条时，每次按键都要复制/哈希数万个字符串。
- **判断依据**：静态代码核对；`_parsed` 为 getter 无缓存；`parseRuleLines` 中 `final seen = {...existing};`；`_onTextChanged` 直接 `setState(() {})`。
- **影响**：在规则数量多（尤其订阅规则数万条）时，批量编辑页输入明显卡顿、GC 压力大；粘贴大量文本时单次解析更慢。
- **修复建议**：缓存该类型的现有 pattern 集合（按 `rulesOfKindProvider` 变化失效，如 `ref.watch` 后在 `initState`/provider 中缓存），`parseRuleLines` 接受只读集合且不复制（或由调用方传入可变 `seen` 副本复用）；输入做防抖（如 150~300ms）或仅在提交/失焦时解析，避免每次按键全量解析；`_submit` 复用最近一次解析结果。
- **修复可能波及的功能**：批量添加规则页的导入数量统计、重复/非法行提示、批量导入提交。
- **回归测试**：在数万条规则的库中打开批量编辑页并连续输入，确认输入流畅、统计数字正确；重复行/非法行（`#@#`）识别与修复前一致；切换规则类型后统计正确；提交导入结果一致。
- **验证状态**：待验证（静态代码核对，未真机大规则集测量）。

### PERF-44 VPN 运行期间 1 秒/3 秒状态轮询未受前后台/页面可见性控制，并驱动健康评分每秒重算

- **文件位置**
  - `android/app/lib/state/work_mode_power.dart:271-280`（`_ensureStatsPolling` 启动 3 秒 `syncStatus` 与 1 秒 `refreshUptime` 两个 `Timer.periodic`）、`:110-114`（`active || starting` 时持续轮询）、`:282-287`（仅 `stop()`/dispose 取消）
  - `android/app/lib/state/work_mode_providers.dart:156-169`（`refreshUptime` 每秒更新 `serviceStatsProvider` 状态）、`:125-144`（`applyNative` 每次构造新 `ServiceStats`）
  - `android/app/lib/state/health_providers.dart:15-62`（`healthReportProvider` 为普通 `FutureProvider`，`ref.watch(serviceStatsProvider)` 整个对象，实际只使用 `queries`/`cacheHits`/`blocked`）
  - `android/app/lib/pages/home/dashboard/cards/status_card.dart:56`（`select((s) => s.uptimeLabel)` 每秒重建）
  - `android/app/lib/shell/branch_transition_shell.dart:169-188`（`StatefulShellRoute` 分支用 `Offstage` 保留挂载，首页切到其它 tab 后仍挂载）
- **问题描述**：VPN 启动/运行期间 `_ensureStatsPolling` 启动 1 秒 `refreshUptime` 与 3 秒 `syncStatus` 两个周期定时器，只在 `stop()` 或 provider dispose 时取消，不随应用前后台或页面可见性暂停。`refreshUptime` 每秒因 uptime 变化更新 `serviceStatsProvider` 状态（`ServiceStats` 无 `==` 重写，每次都是新对象）；`healthReportProvider` 虽只使用 `queries`/`cacheHits`/`blocked`，却 `ref.watch(serviceStatsProvider)` 整个对象，因此每秒重新执行异步计算（读取权限状态、订阅列表、`computeHealth`），且该 `FutureProvider` 非 autoDispose，访问过健康页后常驻；首页状态卡的 uptime `Consumer` 每秒重建，首页在 `StatefulShellRoute` 中切到其它 tab 后仍以 `Offstage` 挂载；`syncStatus` 每 3 秒通过 MethodChannel 调用原生 `status()` 并更新状态。
- **判断依据**：静态代码核对；`Timer.periodic` 无可见性/生命周期判断；`healthReportProvider` 使用 `ref.watch(serviceStatsProvider)` 而非 `select`；`ServiceStats` 无 `operator ==`；`BranchTransitionShell` 用 `Offstage` 保留分支页面。
- **影响**：VPN 运行期间（含应用退到后台、停留在其它 tab）每秒唤醒 Dart 定时器并更新状态、触发 `healthReportProvider` 重算与首页状态卡重建，3 秒一次原生 MethodChannel 调用，增加 CPU 唤醒与电量消耗；健康页数据每秒无意义重算。
- **修复建议**：`healthReportProvider` 改为 `ref.watch(serviceStatsProvider.select((s) => (s.queries, s.cacheHits, s.blocked)))`（或把 uptime 拆到独立 provider）；`_uptimeTimer` 仅在应用前台且相关页面可见时运行（复用 `WidgetsBindingObserver`/`PageVisibilityMixin` 或 `ActivePollingMixin`），后台暂停、恢复时立即刷新一次；`_statsTimer` 在后台降频或暂停，回到前台立即 `syncStatus`；保留 VPN 启动/停止状态同步与统计更新语义。
- **修复可能波及的功能**：VPN 电源状态同步、首页状态卡 uptime/查询数显示、状态详情页、健康评分页、服务统计。
- **回归测试**：VPN 运行中观察首页状态卡 uptime 每秒更新；切到其它 tab/退到后台 1 分钟再回来，确认无重复定时器、状态立即刷新、耗电/唤醒下降；健康页评分与修复前一致；停止 VPN 后定时器停止；启动/停止/错误状态转换正常。
- **验证状态**：待验证（静态代码核对，未真机耗电测量）。

### PERF-45 AppDatabase.open 每次打开都重放全部建表/建索引语句并逐表查询 sqlite_master

- **文件位置**
  - `android/app/lib/data/db/app_database.dart:39-66`（`open` 中每次调用 `_repairSchema`）、`:90-108`（`_repairSchema` 在事务内执行 `_createIfMissing(statementsFor(kind))` 并逐表查询 `sqlite_master`）
  - `android/app/lib/data/db/database_schema.dart:6-30`（`statementsFor`：规则库 66 条、日志库 34 条、全局库 6 条）、`:32-44`（`tableNamesFor`：规则库 23 张表、日志库 7 张表、全局库 3 张表）
  - 调用方：`android/app/lib/main.dart:90`、`:136`、`android/app/lib/data/db/rule_bootstrap.dart:75`、`android/app/lib/pages/hub/config/bootstrap_settings_page.dart:149`、`android/app/lib/state/subscription_providers.dart:41`、`android/app/lib/state/automation_providers.dart:38`、`android/app/lib/state/log_providers.dart:16`
- **问题描述**：`AppDatabase.open` 在 `openDatabase` 之后无条件调用 `_repairSchema`：在事务内对 `DatabaseSchema.statementsFor(kind)` 的全部 `CREATE TABLE/INDEX/TRIGGER` 语句逐条执行 `IF NOT EXISTS` 版本（规则库 66 条、日志库 34 条、全局库 6 条），随后对 `tableNamesFor(kind)` 的每张表单独查询一次 `sqlite_master`（规则库 23 次、日志库 7 次、全局库 3 次）。每次 `AppDatabase.open` 调用都会重复这套流程，即使 sqflite `singleInstance: true` 返回已打开的连接；启动阶段 `main.dart` 打开全局库、规则库与日志库，加上各 `FutureProvider`（如 `bootstrapStatsProvider`、`subscriptionDatabaseProvider`、`automationDatabaseProvider`）再次调用，累计数百次平台通道往返。
- **判断依据**：静态代码核对；`_repairSchema` 无“已校验”缓存；`_createIfMissing` 逐条 `db.execute`；`tableNamesFor` 循环内逐表 `db.query('sqlite_master', ...)`；`statementsFor`/`tableNamesFor` 数量按源码统计。
- **影响**：启动与重复打开数据库时产生数百次异步平台通道往返与 DDL 解析，拖慢数据库可用时间与首屏数据加载；低端设备/慢存储上更明显；属于可避免的重复工作。
- **修复建议**：在进程内按数据库文件缓存“已校验 schema 版本”（如 `Map<String, int>` 记录已 repair 的 `schemaVersion`），同一进程只 repair 一次；或先用单条 `SELECT name FROM sqlite_master WHERE type IN ('table','index','trigger')` 一次性比对缺失对象，仅对缺失项执行 DDL；`tableNamesFor` 校验合并为一次查询；保留 `onCreate`/`onUpgrade` 与损坏恢复语义。
- **修复可能波及的功能**：数据库打开与 schema 修复、规则/日志/全局库初始化、数据库恢复与迁移、开发者页数据库统计/清理。
- **回归测试**：冷启动后确认各库表/索引/触发器完整、功能正常；删除某张表/索引后重启确认能自动补建；升级迁移正常；重复调用 `AppDatabase.open` 不再重复执行 DDL；启动耗时下降。
- **验证状态**：待验证（静态代码核对，未真机启动耗时测量）。
- **核验标注（2026-12-29）**：问题属实。计数更正：`DatabaseSchema.statementsFor(DatabaseKind.normalRules)` 实际返回 67 条语句——66 条 `CREATE TABLE/INDEX/TRIGGER` 加 1 条 `INSERT OR IGNORE` 种子语句 `_ruleListStateSeed`（`database_schema.dart:103-105`、`:125-151`）；日志库 34 条、全局库 6 条与表数量 23/7/3 核对无误。
