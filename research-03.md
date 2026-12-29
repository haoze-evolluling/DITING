# DITING 项目排查记录 · 已核查项与后续计划

> 排查范围：Android 客户端（Flutter UI / Dart 状态与数据层 / Kotlin 系统集成 / Rust 工作区）。
> 约束：当前阶段只读排查，不修改任何代码、配置和依赖；仅维护本排查文档。
> 基线：`flutter analyze --no-pub` 通过（No issues found，20.0s）；工作区初始 `git status` 干净。
> 说明：每条记录包含文件位置、问题描述、判断依据、影响、修复建议、修复可能波及的功能、验证状态。未实际运行验证的结论统一标记为“待验证”，并注明依据类型（静态代码核对 / 静态对比度计算等）。
> 本文件记录已核查未发现问题的项（抽样）与后续排查计划；UI 设计一致性问题见 [research-01.md](research-01.md)，性能/内存问题见 [research-02.md](research-02.md)。
> 核验（2026-12-29）：逐条静态核对源码、资源与依赖版本，并复跑 `flutter analyze --no-pub` 通过（No issues found，3.7s）；已核查项结论整体成立，未发现需要新增问题条目的实质缺陷。其中 `dock_shell.dart`、`wallpaper_render.dart`、`recognition_members.json`、`Engine.kt`/JNI、`ServerPortRedirect.kt`、`DatabaseSchemaRepair.kt`、`PlatformBridge.kt`、`agent_providers.dart`、`diting-subscription-core`、硬编码颜色扫描、`UidPackageCache.kt`、全项目扫描统计、`logs_bootstrap_page.dart`、`Colors.` 硬编码等条目存在路径、行号、机制描述或统计口径偏差，已在对应条目下以“核验标注”说明。

## 三、已核查未发现问题的项（抽样）

以下项目已做静态核查，当前未发现明确问题，记录以避免后续重复排查：

- `flutter analyze --no-pub`：全项目无 analyzer 报错/警告（20.0s）。
- `android/app/lib/ui/measure.dart`：文本测量缓存上限 512，超限清空；`TextPainter` 在 `finally` 中 `dispose()`，无泄漏。
- `android/app/lib/ui/segmented_control.dart`：`_labels` 在输入变化与 `dispose` 时逐个 `dispose()`；ticker/frame 正确释放。
- `android/app/lib/app/app.dart`：自动更新/自动备份/延迟启动定时器均在 `dispose` 取消；`AppLifecycleListener` 正确释放；`BannerHost` 包裹全局 builder，`showAppSnack` 的 `SnackBar` 仅为兜底。
- `android/app/lib/ui/banner.dart`、`scroll_bar.dart`、`null_status.dart`、`popup_menu_state.dart`、`popup_box.dart`、`press_surface.dart`、`context_menu.dart`、`switch.dart`、`debounced_search_field.dart`、`widgets/wallpaper_backdrop.dart`：定时器均在 `dispose` 或状态切换时取消。
- `android/app/lib/state/work_mode_power.dart`：`_statsTimer`/`_uptimeTimer`/`_guardTimer`/`_readyTimer` 在 `ref.onDispose` 取消；`_launch` 中 700ms 一次性 `Timer` 回调入口有 `_disposed` 检查。
- `android/app/lib/state/subscription_update_progress.dart`：`disposeProgress` 通过 `ref.onDispose` 注册，ticker/延迟定时器均取消。
- `android/app/lib/state/server_providers.dart`：`_waitForStatus` 的 `pollTimer`/`timeoutTimer` 在 `finally` 取消；`_statusSub` 在 `ref.onDispose` 取消。
- `android/app/lib/widgets/active_polling.dart`：轮询受页面活跃、TickerMode、前后台状态控制，`dispose` 移除 observer 并停止轮询。
- `android/app/lib/pages/traffic/traffic_page.dart`、`pages/server/server_home_page.dart`、`pages/logs/logs_page.dart`、`pages/home/home_page.dart`：轮询/定时器已使用 `PageVisibilityMixin` 或 `ActivePollingMixin`。
- `android/app/lib/shell/dock_shell.dart`：`NavigationBar` 仅用于 `_FallbackBar`（桌面宽屏或超过 `maxDockDestinations` 的兜底），主 Dock 使用自定义 `NavigationDock`，不属于风格不一致。
  - **核验标注（2026-12-29）**：结论属实，兜底条件表述不完整。`_wantsFallbackBar`（`shell/dock_shell.dart:134-142`）在 `style == BottomBarStyle.docked`、非移动端宽屏（`!ViewScope.isMobileOf`）或 `destinations.length > maxDockDestinations` 三种情况下均返回 true，均走 `_FallbackBar` 的 `NavigationBar`；主 Dock 使用 `NavigationDock` 无误。
- `android/app/lib/ui/list_item.dart` 的 `ListTile` 回退分支已记录为 UI-10，待确认实际调用点。
- `android/app/lib/data/wallpaper/wallpaper_render.dart`：`decodeWallpaper` 通过 `ui.ImmutableBuffer.fromFilePath` 创建 buffer 后交给 `ui.instantiateImageCodecWithSize`；已核对 Flutter SDK `painting.dart:2572-2594`，该 API 在 `finally` 中自行 `buffer.dispose()`，调用方不重复 dispose 是正确的。`_decode` 在 `finally` 中 `codec.dispose()`；`_samplePixels` 在 `finally` 中 `image.dispose()`；`prepareWallpaper` 在 `finally` 中 `source.dispose()`，`isPlain` 分支返回 `source.clone()` 后由调用方持有并在 `wallpaper_providers.dart` 的 `_replace`（post-frame `previous.image.dispose()`）与 `ref.onDispose` 中释放，未发现图片泄漏。
  - **核验标注（2026-12-29）**：结论属实，行号略有偏差。Flutter 3.50.3 的 dart:ui `bin/cache/pkg/sky_engine/lib/ui/painting.dart` 中 `instantiateImageCodecWithSize` 位于 `:2572-2590`，`buffer.dispose()` 在 `:2587` 的 `finally` 中（`:2594` 已属 `_getDefaultImageSize`）；其余 buffer/codec/image/source 释放与 `wallpaper_providers.dart:217`、`:289-297` 的释放路径核对无误。
- `android/app/lib/pages/hub/troubleshooting/troubleshooting_log_content_page.dart:90`：`FutureBuilder(future: _read)` 的 `_read` 在 `initState` 中赋值，不是 build 中创建 Future，未发现问题。
- 全项目扫描：`withOpacity(` 0 处；`Icons.` 0 处（统一使用 `TablerIcons`）；`StreamController` 0 处；`addListener` 抽查的 UI 组件均有对应 `removeListener`；`font_repository.dart` 读取字体字节后交给 `FontLoader`，未发现明显泄漏；`rule_list_cache.dart` 使用 `RandomAccessFile` 分页缓存，未发现无界内存缓存。
- `android/app/lib/pages/hub/recognition/recognition_members.json`：仅 2 名成员配置 `"frame": "rainbow"`，`RainbowAvatarFrame` 每头像 4s 重复动画，当前数量少，暂不构成性能问题。
  - **核验标注（2026-12-29）**：结论属实，文件路径有误。`recognition_members.json` 实际位于仓库根目录（`recognition_members.json`），不在 `android/app/lib/pages/hub/recognition/` 下（该目录仅有 `recognition_common.dart`、`recognition_pages.dart`）；文件内容确有 2 名成员（`alone`、`healer`）配置 `"frame": "rainbow"`，`RainbowAvatarFrame`（`widgets/rainbow_avatar_frame.dart:14`、`:44`）以 4s 周期 `repeat()`，且由 `recognition_common.dart:24` 按成员渲染。
- `dataplane/DataPlaneState.kt`：`registerReceiver` 只注册一次且为 application 生命周期；`listeners` 为 CopyOnWriteSet，`DitingApplication.observeDataPlane` 注册的 lambda 捕获 Application，属进程级生命周期，未发现泄漏。
- `overlay/FloatingLogWindow.kt`、`OverlayHostService.kt`、`OverlayHostClient.kt`、`FloatingLogOverlay.kt`：`FloatingLogWindow.destroy()` 取消 animator、注销 receiver、removeView、detach FlutterView、destroy engine；`OverlayHostService`/`OverlayHostClient` 生命周期清理正确；`FloatingLogOverlay` 单例 receiver 注册一次。
- `log/RuntimeEventLog.kt`：文件上限 512KB×2、`Redaction` 正则静态编译、`log()` 同步锁内 JNI+flush（事件低频）；`RuntimeLogStore` 保留最多 3 个文件（Rust `store.rs: MAX_FILES=3`，每文件 2MB）。
- `log/TrafficIngest.kt`、`LogTableWriter.kt`、`HttpRequestLogWriter.kt`：`TrafficIngest` 每 15s flush、`close()` 有 500ms 超时并 `trafficFree`；`LogTableWriter`/`HttpRequestLogWriter` 队列由 Rust `queue.rs` 限制（LOG_TABLE max_pending 10k、HTTP 5k），`close` 释放 queue handle；`DnsCacheMirror` 每 10s 全表 delete+insert 最多 200 行（`mirror.rs: MAX_ROWS=200, INTERVAL_MS=10_000`），规模小可接受。
- `engine/Engine.kt`、`log/LogNative.kt`、`rust/crates/android/diting-engine/src/jni/*`：`Engine.kt` 使用 PhantomReference + cleanup 线程 `nativeFree`；`EngineDataPlane.close` 清理回调；`CallbackSink`/`JniHttpLog` Drop 时 drop sender 并 join flusher 线程；`GlobalRef` 由 `jni::objects::Global` Drop 释放；`diting-engine` JNI registry `remove` 后 Arc 释放。
  - **核验标注（2026-12-29）**：结论属实，类型名称需更正。代码中不存在 `GlobalRef` 类型，实际使用的是 `jni::objects::Global<JObject<'static>>`（别名 `GlobalObject`，`jni/callbacks.rs:19-20`、`jni/adapters.rs:13`）；已核对 jni 0.22.4 `refs/global.rs:260-298`，`Global<T>` 的 `Drop` 调用 `DeleteGlobalRef` 释放全局引用。其余 PhantomReference/cleanup 线程、`EngineDataPlane.close`（`log/EngineDataPlane.kt:78-93`）、`CallbackSink`/`JniHttpLog` Drop、JNI registry `remove` 后释放均核对无误。
- `LogNative` handle 生命周期：`TrafficIngest.traffic`、`HttpRequestLogWriter.queue`、`LogTableWriter.queue`、`RuntimeLogService.session` 均在 close/finally 释放；`RequestStats.kernel`、`DbWriteHealth.handle`、`RuntimeEventLog.gate` 为进程级单例不释放（可接受）。
- `watchdog/VpnChannelWatchdog.kt`、`vpn/UnderlyingNetworkMonitor.kt`、`automation/AutomationNetworkObserver.kt`：`VpnChannelWatchdog` stop 时 `removeCallbacksAndMessages(null)`、unregister callback、free native handle；`UnderlyingNetworkMonitor.stop` unregister callback、clear maps；`AutomationNetworkObserver` 注册一次 default callback（进程级）。
- `log/AutoCleanupRunner.kt`、`AutoCleanupServiceLoop.kt`、`AutoCleanupAlarmReceiver.kt`、`DitingApplication.kt`：`AutoCleanupRunner` 批量删除（5000 行/批）、`AutoCleanupServiceLoop` 每小时执行、`AutoCleanupAlarmReceiver` 仅 enqueue WorkManager；`DitingApplication` 将 `ScheduleController`/`AutoCleanupScheduler` 初始化放在后台线程。
- `platform/DatabaseRecoveryStore.kt`、`log/AppDatabase.kt`：`DatabaseRecoveryStore.backup` 流式复制（`copy` 函数，非 `readBytes`），上限 2GB，单线程 executor 执行；`AppDatabase` WAL + `synchronous=NORMAL` + busy_timeout 5s + 表缓存。
- `widget/DitingWidgetProvider.kt`、`tile/DitingTileService.kt`、`server/ServerNotification.kt`：`DitingWidgetProvider` 使用 `goAsync()` + 后台 Thread，字符串走 `R.string.*`；`DitingTileService` 与 `ServerNotification` 使用 `R.string.*`。
- `platform/UpdateApkDownloader.kt`、`RecognitionAvatarBridge.kt`、`RuleImportBridge.kt`、`RuleImportService.kt`：`UpdateApkDownloader` 64KB 缓冲流式下载 + 原子 rename；`RecognitionAvatarBridge` 用后台 Thread 读写，1MB 上限；`RuleImportBridge` 文档走文件传输，request 仅元数据 JSON，result 小；`RuleImportService` 在 `:ruleimport` 进程，worker `shutdownNow` onDestroy。
- Rust `diting-log-core`：队列/流量缓冲/attr 缓存有界（traffic `MAX_BUFFERED_BYTES=8MB`，attr `FLOW_CACHE_CAPACITY=1024`/`PACKAGE_CACHE_CAPACITY=256`，runtime_event dedup `MAX_DEDUP_ENTRIES=1024`）；`diting-rule-core` 无 regex 编译；`diting-hit-core` 未被 app 使用；`diting-agent-core` FFI alloc/free 配对；`diting-backup-core` 备份只含用户规则/设置（不含订阅规则全文），FFI 有 JSON 往返拷贝但数据量通常有限；`diting-rule-core` `RuleStreamParse` 在 `subscription_version_page.dart:192-211` 的 finally 中 dispose；`RuleSearchIndex` 在 `ruleSearchIndexProvider` 的 `ref.onDispose(index.dispose)` 释放。
- `log/DatabaseSchemaRepair.kt:24-56`：已为 `dns_log`/`http_request_log`/`dns_race_log`/`bootstrap_log`/`dns_cache`/`app_traffic_*`/`automation_*` 建索引（`dns_log` 有 8 个二级索引，写入放大但查询有索引；可作观察项）。

- `platform/Threading.kt:9-17`：创建的线程均为 daemon，不会阻止进程退出；PERF-19 中 executor 未 shutdown 属于对象/线程累积而非进程挂起。
- `platform/ServerPortRedirect.kt:50-99`：`apply` 通过 `su` 脚本执行，12s 超时，调用方在 worker/monitor 线程；`:118-134` `reconcile` 的 `su` 8s 等待同样在后台线程，未阻塞主线程。
  - **核验标注（2026-12-29）**：内容属实，路径有误。`ServerPortRedirect.kt` 实际位于 `server/ServerPortRedirect.kt`（包名 `com.haoze.diting.server`），不在 `platform/` 下；`apply`（`:50-99`）12s 超时、`reconcile`（`:118-134`）8s 等待及调用方（`ServerDnsService.kt:145`/`:167` 的 `launch` 在 worker 线程执行，`:221` 的 `applyPortRedirect` 也由 monitor 线程的 `refreshVpnExemption` 调用；`:287-297` 的 monitor 每秒执行 `checkEngine`，`:299-302` 调用 `refreshVpnExemption`）核对无误。
- `server/VpnOwner.kt:22-64`、`:72-88`：`activeUid` 遍历 `allNetworks` + `getNetworkCapabilities`，root 回退 `su dumpsys` 3s 超时且每次新建/关闭 executor；由 `ServerDnsService` monitor 每秒调用，属 PERF-20 范围，未发现额外泄漏（executor 在 finally 关闭）。
- `log/AppDatabase.kt:153-162`：`closeAll` 当前未被调用，属进程级数据库连接常驻，未发现泄漏。
- `log/DatabaseSchemaRepair.kt:59-74`：首次打开每个 DB 执行 30+ `CREATE TABLE/INDEX IF NOT EXISTS` 事务，仅在首次/升级时执行，可接受。
  - **核验标注（2026-12-29）**：结论可接受，但“仅在首次/升级时执行”不准确。`AppDatabase.open`（`log/AppDatabase.kt:37-110`）在每次新建 SQLite 连接时都会调用 `DatabaseSchemaRepair.repair`（`log/AppDatabase.kt:79`），即每个进程首次打开每个 DB 时都会执行（连接被 `connections` 缓存，同一进程后续复用；`closeAll`/恢复关闭后重开会再次执行），并非只在首次安装或升级时执行；`repair` 仅在 `db.version < 7` 时跳过。语句数方面日志库为 34 条（7 表 + 27 索引），全局库仅 6 条（3 表 + 3 索引），并非所有 DB 都是 30+。
- `platform/LegacyPrefsBridge.kt:80-89`：`readAllAll` 每次新建 Thread，调用频率低（迁移/设置读取），未发现泄漏。
- `platform/RuleImportBridge.kt:29-30`：实例级 `worker` 未 shutdown 已纳入 PERF-19 范围。
- `platform/RuntimeLogBridge.kt:26-31`：`restore` 主线程检查文件并 startService，操作轻量。
- `platform/PlatformBridge.kt`：`reapplyRecentsPrivacy` 在 onResume 执行，仅设置 FLAG_SECURE，轻量。
  - **核验标注（2026-12-29）**：结论（轻量）属实，机制描述有误。`reapplyRecentsPrivacy`（`platform/PlatformBridge.kt:51-59`）在 `MainActivity.onResume`（`MainActivity.kt:113-116`）调用，实际执行 `applyRecentsPrivacyInternal`（`:386-392`）：遍历 `ActivityManager.appTasks` 调用 `task.setExcludeFromRecents(hide)`，并非设置 `FLAG_SECURE`；全项目 Kotlin 代码中未检索到 `FLAG_SECURE`。
- `data/agent/agent_traffic_summary.dart`：查询 limit 40/30 有界，未发现问题。
- `data/network/app_insights.dart`：线性分组，数据量受连接数限制，未发现问题。
- `data/db/rule_repository.dart:165-192`：每页 800 条 `plan` + `rows` 两次 FFI JSON，属 PERF-12 范围（规则全量加载），未单独重复记录。
- `data/db/rule_dataset_providers.dart:16-37`：全局 `_refreshTimer`/`_pendingDataset` 300ms 防抖；多 dataset 并发刷新时可能只刷新最后一个，属正确性观察项（非性能/内存问题），待后续确认是否需要单独记录。
- `data/db/rule_database_recovery.dart:46-125`：每 DB 每进程 `ensureChecked` 一次，Android 走 `DbHealthBridge.preflight` worker；`backup` 走 `DbHealthBridge.backup` 后台执行，未阻塞主线程。
- `data/backup/backup_export_snapshot.dart:183-197`：`_userRuleRows` 仅用户来源，未包含订阅规则，数据量可控。
- `data/cleanup/data_cleanup_service.dart`：清理走 sqflite 后台线程，未发现问题。
- `data/db/app_traffic_repository.dart`：`traffic.all` SQL 按 package GROUP BY 有界，未发现问题。
- `data/db/dns_log_repository.dart`、`dns_cache_repository.dart`、`race_log_repository.dart`、`bootstrap_log_repository.dart`：查询均有 limit/索引，未发现明显问题。
- Rust `diting-rule-version-core/src/version.rs`：diff 用 HashSet O(n) 且样本限制 200，未发现问题。
- Rust `diting-rule-store-core/src/import.rs`、`import/batches.rs`：批量 50 行 + 唯一索引，未发现问题。
- Rust `diting-vpn-config-core/src/route/cidr.rs`：排序合并，未发现问题。
- Rust `diting-probe-core/src/ping.rs`：小规模 O(n²) 可接受。
- Rust `diting-ip-quality-core`、`netprofile-core`、`outbound-proxy-core`、`leak-core`、`captive-core`、`recognition-core`、`schedule-core`、`notification-core`、`event-core`、`app-update-core`：纯计算/小数据，未发现明显性能/内存问题。
- Rust `diting-rule-core/src/stream.rs:16-36`：`StreamParse` 持有整文档 String + badfilter_keys + plain_ancestors，属 PERF-15 范围。
- Rust `diting-log-core/src/capture.rs`：每行仅长度+mutex，未发现问题。
- Rust `diting-engine/src/jni/snapshot.rs:48-76`：`applyRuleSnapshotBytes` 做 `convert_byte_array` + `String::from_utf8` 复制，属 PERF-21 范围。
- `android/app/assets`：仅 4 张 webp（icon 512×512、pay QR 500×500），解码约 1MB/张，可接受。
- `ui/liquid_glass_capture_host.dart`：复用 atlas 并 dispose 旧 image，未发现问题。
- `widgets/appearance/mini_screen_painter.dart`：仅预览绘制，未发现问题。
- `overlay/floating_log_panel.dart`、`floating_log_main.dart`：定时器受 lifecycle 控制，未发现问题。
- `pages/server/server_home_page.dart`：5s 定时器受 `PageVisibilityMixin` 控制，未发现问题。
- `state/polling_notifier.dart`：attach/detach 正确，未发现问题。
- `state/installed_apps_providers.dart`：图标缓存上限 240 并淘汰，未发现问题。
- `state/notification_stats_providers.dart`、`health_providers.dart`、`auto_backup_providers.dart`、`site_latency_providers.dart`、`network_diagnostics_providers.dart`、`agent_providers.dart`：未见明显泄漏。
- `pages/traffic/traffic_page.dart`、`traffic_all_page.dart`：使用 sliver 懒加载，未发现问题。
- `pages/logs/log_dashboard_board.dart`：卡片数量固定，未发现问题。
- `widgets/note_card.dart` 的 ProgressLine 已记录为 UI-01；`ui/sliver_refresh.dart` 已记录为 UI-02；`error_report_sheet.dart` 已记录为 UI-04。

- `pages/appearance/wallpaper_page.dart`：`_schedulePictures` 在 build 中注册 post-frame 回调，但 `_maybeLoad` 有 `_loading`/`_pictureFile`/`_pictureBounds` 去重，未发现重复加载；`_loadPictures` 按 `(blur, saturation)` 去重，最多 4 张 512×512 预览图（约 4MB），可接受。
- `pages/home/dashboard/cards/site_latency_card.dart`：自动探测为 1.5s 一次性 Timer，dispose 取消；手动探测 `_probing` 防重入；未发现问题。
- `pages/home/dashboard/cards/network_speed_card.dart`：外层 `select((s) => s.source)`，内层 Consumer 监听完整 series，重建范围受控；`LineChart.shouldRepaint` 使用 `listEquals` 比较数据；未发现问题。
- `pages/home/dashboard/dashboard_board.dart`：卡片数量固定（最多 7 个），`Column` 非懒加载可接受；`DashboardCardEntrance` 320ms 一次性动画；未发现问题。
- `widgets/dashboard/dashboard_card.dart`：`DisabledMask` 仅在仪表盘编辑态（`editBar != null`）启用，非编辑态不创建 `ColorFiltered` 图层；未发现问题。
- `ui/line_chart.dart`、`ui/linear_progress.dart`、`ui/loading.dart`、`ui/null_status_illustration.dart`、`widgets/rainbow_avatar_frame.dart`、`widgets/appearance/color_palette_picker.dart`、`pages/traffic/traffic_bars.dart`、`pages/home/dashboard/cards/dashboard_block_parts.dart`：`CustomPainter.shouldRepaint` 均比较实际数据/参数，未发现无条件重绘。
- `ui/disabled_mask.dart`：仅在仪表盘编辑态使用，未发现问题。
- `pages/hub/troubleshooting/troubleshooting_status_cards.dart` 的 2 秒轮询已记录为 PERF-05；`pages/hub/network/outbound_proxy_pages.dart` 1 秒定时器已记录为 PERF-03；`pages/rules/block_pause_page.dart` 倒计时已记录为 PERF-04；`pages/network/connection_monitor_page.dart` 2 秒轮询已记录为 PERF-01。
- `pages/server/server_home_status.dart` 的 `_LiveUptime` 1 秒 ticker 受 `PageVisibilityMixin` 控制，不可见/未运行时取消；未发现问题。
- `overlay/floating_log_panel.dart`、`overlay/floating_log_main.dart` 的刷新/徽标定时器受 `AppLifecycleListener` 与 `_paused`/`_expanded` 控制，dispose 取消；未发现问题。
- `pages/hub/recognition/recognition_common.dart` 的 `_ensureFresh` 通过 `_requestedFirstLoad` 只触发一次；未发现问题。
- `pages/appearance/settings_parity_pages.dart` 的 300ms 通知刷新防抖在 dispose 取消；未发现问题。
- `pages/hub/troubleshooting/troubleshooting_logs_view.dart` 仅在 initState post-frame 与 resume 刷新；未发现问题。
- `pages/search/global_search_page.dart` 使用 `ListView(children: ...)` 渲染全部结果，但索引条目数量有限（数百条），当前可接受；若后续索引大幅增长建议改 `ListView.builder`。
- `pages/hub/agent/agent_analysis_sheet.dart` 使用 `ListView(children: ...)` 渲染单个分析结果，数据量受模型输出限制，当前可接受。
- `pages/appearance/wallpaper_gallery.dart` 使用 `GridView(children: ...)`，壁纸数量受 `maxWallpaperImages` 限制，且缩略图设置 `cacheWidth`；未发现问题。
- `pages/system/sponsor_page.dart`、`pages/about/about_page.dart`、`overlay/floating_log_rows.dart` 的 `Image.asset` 未设置 `cacheWidth`，但资源为 512×512/500×500，单张解码约 1MB，当前可接受；若后续增加同类图片建议加 `cacheWidth`。
- `pages/hub/config/config_transfer_webdav.dart` 的 `_passwordControllerProvider` 在 `ref.onDispose` 释放 controller；未发现问题。
- `pages/hub/config/auto_backup_page.dart` 的 `_busy` 状态在 finally 复位；未发现问题（错误文案本地化问题见 UI-18）。
- `pages/hub/network/http_inspection_host_scope.dart` 的 `_feedbackOf` 仅拼接错误列表；未发现性能问题（标点本地化见 UI-17）。
- `pages/hub/feature_hub/feature_hub_grid.dart` 的语义标签拼接；未发现性能问题（标点本地化见 UI-17）。
- `data/backup/backup_importer.dart` 的 `_jsonError` 全量 `jsonDecode` 已记录为 PERF-23；`backup_importer.dart:140-142` 英文硬编码已记录为 UI-18。
- `data/db/http_request_repository.dart` 的 `RequestStatus`/`RequestSource` 标签已记录为 UI-16；`explanation` 当前未被引用。
- `data/search/global_search_settings_ui.dart`、`global_search_route_keywords.dart` 关键词本地化已记录为 UI-15。
- `data/tools/ip_quality_checker.dart`、`pages/system/ip_quality_page.dart`、`rust/crates/android/diting-ip-quality-core/src/source.rs` 的详情文案已记录为 UI-14；内部状态映射逻辑本身未发现性能问题。
- `state/net_profile_providers.dart`、`pages/network/profiles/net_profile_page.dart` 的错误原因已记录为 UI-20。
- `pages/logs/ai_insight_card.dart`、`data/agent/markdown/markdown_inline.dart` 的中文关键词匹配已记录为 UI-19；`markdown_inline.dart` 颜色硬编码已记录为 UI-07。
- `rust/crates/android/diting-rule-core/src/ffi.rs:160-168`：`diting_rule_core_alloc` 的 `std::mem::forget(boxed)` 是 FFI 分配缓冲区并交由 `diting_rule_core_free` 释放的配对设计，未发现泄漏。
- `rust/crates/android/diting-engine/src/tunnel/fd.rs:350`：`std::thread::spawn` 仅在 `#[cfg(test)]` 测试中使用，非生产路径。
- `rust/crates/android/diting-engine/src/jni/callbacks.rs`、`adapters.rs`：事件/HTTP 日志通道为有界 `sync_channel`（1024），`try_send` 丢弃溢出事件，`Drop` 时 drop sender 并 join flusher 线程；未发现泄漏。
- `rust/crates/android/diting-log-core/src/traffic.rs:231`：`bucket.clone()` 仅在 `#[cfg(test)]` 测试中使用，非生产路径。
- `rust/crates/android/diting-rule-core/src/snapshot/plan.rs:80-141`：`trie_paths`/`app_allowlist`/`rewrite_rules` 数据量小（4 条路径/应用白名单/重写规则），未发现明显性能问题；`rewrite_rules` 去重为 O(n²)，但重写规则数量通常有限，可接受。
- `rust/crates/android/diting-rule-core/src/snapshot.rs` 的 `OrderedSet` 双份存储/克隆/JSON 字符串已记录为 PERF-31；`snapshot/payload.rs` 解码分配已包含在 PERF-31。
- `rust/crates/android/diting-rule-core/src/stream.rs` 的 `StreamParse` 持有整文档与克隆已记录为 PERF-15。
- `rust/crates/android/diting-log-core/src/queue.rs`、`store.rs`、`attr.rs`、`mirror.rs`：队列/缓存有界，未发现新问题。
- `rust/crates/android/diting-engine/src/jni/mod.rs`：实例注册表 `HashMap<u64, Arc<Instance>>` 在 remove 后释放，未发现泄漏。
- `android/app/lib/pages/hub/agent/agent_settings_pages.dart` 默认提示词硬编码中文已记录为 UI-08，不重复记录。
- `android/app/lib/pages/hub/agent/agent_markdown_view.dart` 的 `Divider` 已记录为 UI-06，不重复记录。
- `android/app/lib/pages/logs/ai_insight_card.dart` 的 `_headlineOf` 中文标题过滤已记录为 UI-19。
- `android/app/lib/pages/hub/troubleshooting/troubleshooting_status_cards.dart` 的 `busy ...ms` 英文片段已记录为 UI-18；全角括号已记录为 UI-17。
- `android/app/lib/pages/hub/config/config_transfer_webdav.dart` 的 `_DavImportDialog` 直接显示 `fatalError` 已记录为 UI-18；WebDAV 全量上传已记录为 PERF-23。
- `android/app/lib/pages/hub/config/auto_backup_page.dart` 的错误提示已记录为 UI-18；自动备份写入主线程问题已记录为 PERF-10。
- `android/app/lib/pages/hub/network/http_inspection_host_scope.dart` 的 `join('；')` 已记录为 UI-17。
- `android/app/lib/pages/hub/feature_hub/feature_hub_grid.dart` 的语义标签中文逗号已记录为 UI-17。
- `android/app/lib/pages/home/dashboard/cards/site_latency_sheet.dart`、`memory_card.dart` 的全角括号已记录为 UI-17。
- `android/app/lib/pages/hub/recognition/recognition_common.dart` 的全角括号已记录为 UI-17。
- `android/app/lib/data/cleanup/cleanup_models.dart`、`data/backup/backup_exporter.dart`、`state/subscription_update_providers.dart`、`pages/system/developer_page.dart`、`data/subscriptions/subscription_url.dart`、`overlay/floating_log_panel.dart` 的中文标点已记录为 UI-17。
- `android/app/lib/pages/system/ip_quality_page.dart` 的 `_SourceRow` 详情已记录为 UI-14。
- `android/app/lib/pages/observability/requests_page.dart`、`request_export_page.dart`、`overlay/floating_log_panel.dart` 的 `RequestStatus`/`RequestSource` 标签已记录为 UI-16。
- `android/app/lib/pages/network/profiles/net_profile_page.dart` 的 reason 显示已记录为 UI-20。

- `pages/hub/network/outbound_proxy_pages.dart:59-68`：`_tick` 在非 `connecting` 状态直接 return，无桥接调用；1 秒定时器本身已记录为 PERF-03，`_poll` 与四个 controller 均在 dispose 释放。
- `pages/hub/agent/agent_analysis_sheet.dart:107-130`：单个分析结果使用 `ListView(children:)`，数据量受模型输出限制，当前可接受。
- `pages/search/global_search_page.dart:59-77`：搜索结果使用 `ListView(children:)`，索引条目数量有限，当前可接受。
- `pages/appearance/wallpaper_gallery.dart:220-250`：`GridView(children:)` 壁纸数量受 `maxWallpaperImages` 限制，缩略图已设置 `cacheWidth`；未发现问题。
- `pages/observability/request_export_apps_sheet.dart` 已记录为 PERF-33；`requestAppCountsProvider` 的 `countByPackage` 全表 GROUP BY 已记录为 PERF-14。
- `pages/hub/troubleshooting/troubleshooting_log_content_page.dart` 大文本渲染已记录为 PERF-34；`FutureBuilder` 的 `_read` 在 initState 中赋值，未重复创建 Future。
- `pages/hub/troubleshooting/troubleshooting_log_detail_sheet.dart` 不读取日志正文，仅操作分享/下载/删除；未发现问题。
- `pages/hub/network/http_inspection_host_scope.dart`、`pages/hub/provider/provider_visibility_page.dart` 的 `ReorderableListView.builder` 使用 `shrinkWrap` + `NeverScrollableScrollPhysics`，列表项数量有限（主机范围规则/服务商），未发现明显性能问题。
- `pages/hub/agent/agent_providers.dart:157-200`：`_buildRequest` 查询 `DnsLogRepository.recent(limit: 200)` 与 `summarizeRecentTraffic`（limit 40/30）均有界；未发现问题。
  - **核验标注（2026-12-29）**：内容属实，路径有误。`agent_providers.dart` 实际位于 `state/agent_providers.dart`（`_buildRequest` 在 `:157-200`），不在 `pages/hub/agent/` 下；`DnsLogRepository.recent(limit: 200)`（`:168`）与 `summarizeRecentTraffic`（`:189`，默认 limit 40/30）核对无误。
- `data/db/bootstrap_log_repository.dart`、`race_log_repository.dart`、`dns_log_repository.dart` 查询均有 limit/索引；未发现新问题。
- `state/observability_providers.dart:275-355` `RequestFeedLoader` 分页加载，`_paged` 后不再 watch revision；未发现新问题（首次加载仍 watch revision，属 PERF-13 范围）。
- `state/observability_providers.dart:421-469` `dnsQueryWindowProvider`/`dnsQueriesProvider` 查询 limit 300 有界；未发现新问题（随 revision 重算属 PERF-13 范围）。
- `state/log_dashboard_providers.dart:85-99` `cacheLastHitProvider` limit 200；`bootstrapStatsProvider` 查询 `bootstrap.recent` 有 since 过滤；`subscriptionInterceptionProvider` 查询有 range/since 过滤；未发现新问题。
- `state/log_dashboard_providers.dart`、`log_dashboard_overview_providers.dart`、`observability_providers.dart` 的 keepAlive provider 随 revision 重算已记录为 PERF-13；`requestAppCountsProvider` 的 `countByPackage` 全表 GROUP BY 已记录为 PERF-14。

- l10n 资源核对：`app_zh.arb` 与 `app_en.arb` 均 2911 个 key，无缺失；英文 ARB 中仅 `languageChinese`（"中文"）包含中文字符，属有意保留。
- `app/l10n/database_recovery_strings.dart:4-14`：数据库恢复提示按 `localeName.startsWith('zh')` 返回中/英文两套文案，未发现问题。
- `data/errors/error_catalog.dart`：32 个错误码均包含 `titleZh/titleEn/descriptionZh/descriptionEn/actionZh/actionEn`，双语覆盖完整。
- `data/server/shared_server_client.dart:50`、`:153` 的 `ServerException` 中文消息与 `data/vpn/vpn_bridge.dart:239` 的 `'当前平台不支持'` 均经 `showCaughtAppError`/`presentAppError` 映射为本地化错误码，不直接显示；未单独记录。
- `data/server/server_models.dart:372-404` 的 `ServerConfig.defaults()` 中文服务商名会被 `serverConfigFromSettings` 用 `tunnelDocument(settings)`（`defaultDnsProviders(currentL10n)` 本地化名称）覆盖，正常路径不直接显示；未单独记录。
- `data/search/global_search_data_pages.dart`、`global_search_pages.dart` 的 keywords 均含 ASCII 英文词；仅 `global_search_route_keywords.dart` 与 `global_search_settings_ui.dart` 部分条目缺英文关键词，已记录为 UI-15。
- `data/db/http_request_repository.dart` 的 `RequestStatus.explanation` 当前未被任何 UI 引用；标签本地化问题已记录为 UI-16。
- `pages/hub/agent/agent_settings_pages.dart` 默认提示词硬编码中文已记录为 UI-08；`data/agent/markdown/markdown_inline.dart` 颜色硬编码已记录为 UI-07；不重复记录。

- `ui/popup_menu_state.dart:108-112`：`_labelWidths` 缓存达到 1024 条时清空，未发现无界增长。
- `ui/animated_entries.dart:78-99`：`EntryTransitions` 在动画 dismiss 时移除并 dispose controller，`dispose` 清理全部 controller；未发现泄漏。
- `ui/goo.dart:96`、`ui/bar_item_presence.dart:180`、`ui/route_motion_hold.dart:114,124`、`ui/liquid_glass.dart:414`、`ui/list_row_separator.dart:385`：静态集合均在 dispose/完成时移除对应条目；未发现泄漏。
- `widgets/installed_apps_list.dart:38-84`：`installedAppsSlivers` 使用 `lazySectionOrEmpty` 懒加载 sliver；`pages/hub/rules/app_selection_pages.dart`、`pages/hub/network/http_inspection_apps_page.dart`、`pages/hub/network/outbound_proxy_apps_page.dart` 均使用 `installedAppsSlivers` + `DebouncedSearchField`，未发现一次性构建全部应用行的问题。
- `pages/observability/request_export_apps_sheet.dart` 是应用选择列表中的例外（`ListView(children:)` + 无防抖搜索），已记录为 PERF-33。
- `widgets/appearance/theme_preview.dart:9-37`：`_demoSchemes` 无上限缓存与 `ThemeColorNotifier.add` 无数量限制已记录为 PERF-35；`warmDemoSchemes` 通过 `_warmingSchemes` 去重，未重复调度同一 seed。
- `pages/appearance/theme_page.dart:148-185`：`_ThemePreview` 的 `AnimationController` 在 dispose 释放；`warmDemoSchemes` 在 build 中调用但已去重；未发现额外泄漏。
- `pages/appearance/appearance_inputs.dart:68-133`：`SliderCardRow` 使用设计系统 `CommonSlider` 与 `DecorationListItem`；未发现问题。
- `pages/appearance/appearance_shared_pages.dart:125-147`：`ReorderableListView.builder` 用于底栏项（数量受 `maxDockDestinations` 限制）；未发现明显性能问题。
- `pages/appearance/wallpaper_gallery.dart:273-285`、`pages/appearance/appearance_color_page.dart:140-153,414-424` 的 Material 按钮已记录为 UI-21；`WallpaperThumb` 已设置 `cacheWidth`。
- `pages/hub/subscription/subscription_version_page.dart:39,297,308` 的 `CircularProgressIndicator` 已记录为 UI-03；`pages/hub/troubleshooting/error_report_sheet.dart:108` 已记录为 UI-04；`pages/hub/subscription/subscription_tools_pages.dart:196` 与 `pages/hub/storage/auto_cleanup_category_page.dart` 的 `showTimePicker` 已记录为 UI-05。
- `pages/health/health_page.dart`：使用 `healthReportProvider` 的 `AsyncValue.when` 渲染，无定时器/大列表；未发现问题。
- `pages/about/open_source_credits_page.dart`：固定 3 个项目行；未发现问题。
- `pages/about/app_update_settings_page.dart`：单个开关项；未发现问题。
- `pages/hub/feature_hub/feature_hub_page.dart`：使用 `RepaintBoundary` 包裹网格；未发现明显性能问题。
- `pages/hub/provider/provider_management_page.dart`、`provider_editor.dart`、`provider_visibility_page.dart`：服务商数量有限，未发现明显性能问题。
- `pages/hub/network/http_inspection_page.dart`、`http_inspection_advanced_page.dart`、`http_inspection_bypass_page.dart`、`ca_certificate_pages.dart`：未发现明显性能/内存问题。
- `pages/hub/storage/*`：清理/缓存/日志保留页面均为表单与小型列表，未发现明显性能/内存问题。
- `pages/hub/config/*`：备份历史/引导设置/配置传输页面未发现明显性能问题；WebDAV/自动备份相关问题已记录为 PERF-23、UI-18。
- `pages/hub/rules/*`：应用规则/规则控制/解析模式页面未发现明显性能问题；规则页全量加载已记录为 PERF-12，规则测试页按钮已记录为 UI-12。
- `pages/hub/recognition/*`：头像解码已记录为 PERF-08，空状态按钮已记录为 UI-12，全角括号已记录为 UI-17。
- `pages/hub/agent/*`：默认提示词已记录为 UI-08，Markdown 颜色已记录为 UI-07，标题/徽标中文匹配已记录为 UI-19，分析请求查询有界。
- `pages/hub/troubleshooting/*`：大日志渲染已记录为 PERF-34，错误文案已记录为 UI-18，标点已记录为 UI-17，录制状态轮询已记录为 PERF-05。
- `pages/hub/network/outbound_proxy_pages.dart` 的 1 秒定时器已记录为 PERF-03；`pages/hub/network/http_inspection_host_scope.dart` 的标点已记录为 UI-17。

**Rust 剩余 crates 与 Dart 页面/Provider 核查（本轮）**

- Rust `diting-cleanup-core`：`plan.rs` 仅返回静态清理目录 JSON，`ffi.rs` 分配/释放配对，未发现性能/内存问题。
- Rust `diting-dns-config-core`：配置文档构建/解析与 wire 编解码，数据量小，未发现明显性能/内存问题。
- Rust `diting-kernels`、`diting-native`：仅 re-export 与 ABI 版本函数，无逻辑。
- Rust `diting-log-query-core`：`sql.rs` 状态筛选 `%...%` LIKE 已并入 PERF-14；`derive.rs`/`rows.rs`/`overview.rs` 处理行数受查询 limit 限制，未发现新问题。
- Rust `diting-rule-import-core`：`document_hash` 整文档克隆与 `canonical_lines` 克隆已并入 PERF-15；`sweep_orphans` 分批删除，未发现泄漏。
- Rust `diting-subscription-core`：纯计算/小数据；`url.lines` 仅测试/未在 UI 主路径使用，未发现性能问题。
  - **核验标注（2026-12-29）**：结论（未发现性能问题）属实，但“`url.lines` 仅测试/未在 UI 主路径使用”不准确。`url.lines` 由 `countEffectiveRuleLines`（`data/subscriptions/subscription_url.dart:78-81`）调用，并在订阅拉取主路径 `subscription_fetcher.dart:305` 用于计算 `lineCount`（≤2MB 内容时走该 FFI，>2MB 时走 `_countEffectiveLinesBytes` 本地扫描）；`count_effective_lines`（`diting-subscription-core/src/url.rs:122`）为线性扫描，性能影响可忽略。
- Rust dev crates（`diting-corpus`、`diting-mitm-spike`、`diting-netstack-spike`、`diting-tun-spike`）：仅 workspace 成员与测试/冒烟工具，未被打包进 Android 应用（`diting-native` 仅 re-export `diting-engine` 与 `diting-kernels`），不纳入应用性能排查。
- Dart `data/backup/backup_import_apply.dart`：用户规则/设置导入在 sqflite 事务内逐条执行，数据量受用户规则限制，未发现明显性能问题。
- Dart `data/subscriptions/subscription_fetcher.dart`：下载未在读取中限制大小已记录为 PERF-42；`_countEffectiveLinesBytes` 线性扫描，未发现问题。
- Dart `data/db/app_database.dart`：打开/迁移/修复逻辑与 PERF-30 范围一致，未发现新问题。
- Dart `data/agent/agent_api_client.dart`：HTTP 客户端在 finally 关闭、取消令牌正确注销；`FormatException('响应不是合法的 JSON')` 经 `presentAppError` 映射，不直接显示。
- Dart `data/backup/dav_client.dart`：客户端在 finally 关闭，未发现泄漏；`getText` 全量读入属 WebDAV 备份场景（PERF-23 范围）。
- Dart `data/native/platform_bridge.dart`：仅 MethodChannel 封装，主线程 IO 已并入 PERF-11。
- Dart `state/system_providers.dart`、`settings_providers.dart`、`provider_catalog_providers.dart`、`network_tools_providers.dart`：状态与目录数据量小，未发现泄漏/定时器问题。
- Dart `state/traffic_view_providers.dart`：`trafficViewDataProvider` 随 revision 重算已并入 PERF-13。
- Dart `pages/hub/rules/app_rules_store.dart`、`rule_control_page.dart`、`resolution_mode_page.dart`：列表/表单数据量有限，未发现明显性能问题。
- Dart `pages/subscriptions/subscription_edit_page.dart`、`pages/automation/automation_edit_page.dart`、`pages/config/on_demand_page.dart`、`pages/appearance/font_family_page.dart`、`pages/hub/subscription/mirror_templates_page.dart`、`pages/hub/troubleshooting/troubleshooting_issues_view.dart`、`pages/hub/troubleshooting/troubleshooting_page.dart`、`pages/tools/tools_page.dart`：未发现明显性能/内存问题；`automation_edit_page.dart` 顶栏按钮与删除确认已记录为 UI-23、UI-24。
- Dart `pages/rules/batch_editor_page.dart`：每次按键复制全部现有规则并重新解析全文已记录为 PERF-43。
- Dart `pages/logs/log_stats_card.dart`、`logs_race_page.dart`、`logs_overview_card.dart`、`pages/home/dashboard/cards/log_list_cards.dart`、`traffic_structure_card.dart`、`pages/home/widgets/provider_sheet.dart`、`pages/home/dashboard/detail/status_detail_page.dart`、`site_latency_sites_page.dart`、`pages/observability/requests_page.dart`：列表懒加载/数据量有限，未发现新问题。
- Dart 硬编码中文扫描（`pages/`、`widgets/`、`ui/`、`state/`、`shell/`、`overlay/`）：仅剩 UI-08/UI-14/UI-19/UI-20 已记录项，无新增。
- Dart Material 组件扫描：`Switch` 全部为 `CommonSwitch`；`Divider`/`FilledButton`/`CircularProgressIndicator` 已由 UI-03/04/06/12/21 覆盖；`showDialog`/`showModalBottomSheet` 0 处；`SnackBar` 仅在 `app_snack.dart` 兜底。
- Dart 硬编码颜色扫描：除 UI-06 的 0.08 分隔线外，其余为 `colorScheme.*` 派生色或对比度黑/白，未发现新的明显不一致。
  - **核验标注（2026-12-29）**：结论（未发现新的明显不一致）基本成立，但“其余为 `colorScheme.*` 派生色或对比度黑/白”表述过宽。实际还存在设计系统内部固定色（`ui/liquid_glass_style.dart`、`ui/tooltip.dart:76`、`ui/edit_menu.dart:24-25`、`ui/press_region.dart:61-64`、`ui/text_selection_controls.dart:118`、`ui/text_loupe.dart:158` 等）、`widgets/rainbow_avatar_frame.dart:81-88` 彩虹色、`widgets/appearance/mini_screen_painter.dart:311` 预览白色、`overlay/floating_log_rows.dart:47` 阴影 `Colors.black54` 等；这些均属玻璃/按压/预览/阴影等有意设计，未构成明显不一致。

**Kotlin 系统层剩余文件核查（本轮）**

- `net/UidPackageCache.kt`：无缓存，仅按需查询 `PackageManager`/`ConnectivityManager`，未发现泄漏。
  - **核验标注（2026-12-29）**：内容属实，路径有误。`UidPackageCache.kt` 实际位于 `log/UidPackageCache.kt`（包名 `com.haoze.diting.log`），不在 `net/` 下；类内确实无缓存字段，`resolveUid`/`packageForUid` 按需查询 `ConnectivityManager.getConnectionOwnerUid` 与 `PackageManager.getPackagesForUid`。
- `platform/NotificationSettings.kt`、`NotificationStatsItemsCache.kt`、`NotificationNative.kt`：单条缓存、JNI handle 无泄漏。
- `automation/AutomationEngine.kt`：规则数量有限，`evaluate` 在后台线程调用；`recordEvent` 插入无清理已记录为 PERF-40。
- `automation/AutomationReceiver.kt`、`ScheduleAlarmReceiver.kt`、`widget/DitingWidgetToggleReceiver.kt`、`BootAutoStartReceiver.kt`：均使用 `goAsync()` + 后台线程；`ScheduleBootReceiver` 例外已记录为 PERF-37。
- `automation/AutomationNetworkObserver.kt`：单次注册，`evaluate` 在 executor 执行，未发现泄漏。
- `apps/AppsBridge.kt`：静态 worker，图标缓存上限 240，Bitmap 正确 recycle，未发现泄漏。
- `platform/BackgroundBridge.kt`：导入在 Thread 执行；`resolve` 每次新建 Thread 但低频，未发现泄漏。
- `platform/UpdateBridge.kt`、`UpdateApkDownloader.kt`：256KB 上报一次进度、64KB 缓冲流式下载，未发现问题。
- `platform/DownloadFolderWriter.kt`：流式写入，未发现问题。
- `cert/CaInspectionBridge.kt`：静态 worker，Engine 正确 close，未发现泄漏。
- `net/DnsLatencyBridge.kt`、`DiagnosticsBridge.kt`：静态 cached pool，daemon 线程 60s 空闲回收，未发现泄漏。
- `net/PingProbe.kt`、`TraceProbe.kt`、`DnsLookupProbe.kt`、`DnsServerProbe.kt`、`DnsUdp.kt`、`ProcessProbe.kt`、`ProcessSupport.kt`：子进程 `destroy`、Socket/DatagramSocket `use` 关闭；Ping 回退最坏约 80s、Trace 最多 30 跳串行，属长耗时观察项（非泄漏）；文案本地化已记录为 UI-22。
- `server/ServerRootScript.kt`、`ServerRoot.kt`、`ServerPortRedirect.kt`、`VpnOwner.kt`：`su` 超时与 executor `finally shutdown`，未发现泄漏。
- `watchdog/VpnChannelWatchdog.kt`、`VpnReclaimer.kt`、`VpnWatchNotification.kt`、`VpnWatchdogNative.kt`：`stop` 清理回调/网络回调/handle，未发现泄漏；`VpnReclaimer` 主线程读状态文件已并入 PERF-29。
- `vpn/UnderlyingNetworkMonitor.kt`：`stop` 清空 map，未发现泄漏。
- `vpn/VpnRuntime.kt`、`VpnServiceApi.kt`、`VpnModeService.kt`、`VpnServiceForeground.kt`、`normal/DitingVpnService.kt`、`express/ExpressVpnService.kt`：生命周期清理正确；`VpnServiceApi` 主线程读状态文件已并入 PERF-29。
- `vpn/TunnelRunner.kt`、`TunnelSessionMonitor.kt`、`TunnelSwitcher.kt`、`TunnelStartArgsReader.kt`、`Ipv6Mode.kt`、`VpnPlanNative.kt`、`FullTunnelEngineConfig.kt`、`RuntimeDnsConfig.kt`：未发现泄漏。
- `vpn/VpnRouteConfig.kt`、`NetworkTopology.kt`、`PhysicalNetworkSelection.kt`、`LocalDnsIpv6.kt`、`NetworkContextProbe.kt`、`NetInfoProbe.kt`：未发现明显性能/内存问题。
- `server/ServerProcessState.kt`：`CopyOnWriteArraySet`，`notify` 在调用线程，未发现泄漏。
- `server/ServerPreference.kt`、`ServerModeRetirement.kt`：已由 PERF-28/29 覆盖。
- `core/rule/RuleSnapshotPayload.kt`、`RuleSnapshotNative.kt`、`RuleIndexNative.kt`、`RustRuleIndexCompiler.kt`、`MappedSubscriptionRuleIndex.kt`、`EngineRuleLoader.kt`、`RuleDataset.kt`、`RuleIndexLayout.kt`：`RandomAccessFile` 正确 close，未发现泄漏；快照构建 SQL 全表扫描已记录为 PERF-41。
- `rule/RuleImportService.kt`、`RuleImportBridge.kt`、`RuleImportNative.kt`、`RuleTestNative.kt`、`NativeLoader.kt`、`Callbacks.kt`、`EventNative.kt`：worker `shutdown`、pending 超时清理，未发现泄漏。
- `log/LogPayload.kt`、`LogTypes.kt`、`RequestStats.kt`、`LogBatchNative.kt`、`DbWriteHealth.kt`、`DnsLogWriter.kt`、`RaceLogWriter.kt`、`BootstrapLogWriter.kt`、`CrashLogWriter.kt`、`LogTableWriter.kt`、`HttpRequestLogWriter.kt`：队列有界、`close` 释放 handle，未发现泄漏。
- `log/TroubleshootingLogStore.kt`：全量读再截断已记录为 PERF-11。
- `platform/AppStorageCleaner.kt`、`RuleFileCache.kt`、`FontFileStore.kt`、`WifiSsidReader.kt`、`MemoryReporter.kt`、`BatteryOptimizationProbe.kt`、`NotificationStatsLine.kt`、`ServiceQuery.kt`、`ChannelResults.kt`、`ProcessLiveness.kt`、`Threading.kt`：未发现泄漏。
- `log/AutoCleanupSettings.kt`、`AutoCleanupState.kt`、`AutoCleanupSchedule.kt`、`AutoCleanupCategory.kt`、`AutoCleanupWorker.kt`、`AutoCleanupAlarmReceiver.kt`、`AutoCleanupBootReceiver.kt`：除已记录项（PERF-10/36/39/40）外无新泄漏。
- `log/DnsCacheMirror.kt`：10s 全删重插 ≤200 行，已核查可接受。
- `log/TrafficIngest.kt`：labels 受已安装应用数限制、15s flush，已核查。
- `log/RuntimeEventLog.kt`：同步锁内 JNI+flush，事件低频，已核查。
- `platform/RuntimeLogBridge.kt`：`status` 主线程列目录/重复 `start` 已并入 PERF-11。
- `platform/PermissionsBridge.kt`：`pending` 在 Activity 销毁时未完成属观察项；`states()` 主线程枚举应用已记录为 PERF-38。
- `platform/PlatformBridge.kt`：`exportSession` 在 Activity 销毁时未关闭属观察项；主线程文件 IO 已并入 PERF-11。
- `DitingApplication.kt`：多进程 `RuntimeEventLog.install` 主线程读文件长度属 PERF-28 范围。
- `log/AutoCleanupServiceLoop.kt`：生命周期与 VPN/服务器服务不匹配已记录为 PERF-36。

**Flutter 性能/内存专项扫描与剩余页面复查（本轮）**

- 全项目扫描统计：`FutureBuilder` 3 处（`subscription_version_page.dart:303` 已记录为 PERF-06；`troubleshooting_log_content_page.dart:90` 的 `_read` 在 `initState` 中创建并缓存，正常；`developer_page.dart:328` 为观察项）；`MediaQuery.of` 12 处（多为 `ui/` 内部或 `showTimePicker` builder，正常）；`Opacity(` 18 处（`rules_rows.dart`/`subscriptions_cards.dart`/`home_headline.dart` 已并入 PERF-32；`domain_detail_parts.dart:215` 已对照；`branch_transition_shell.dart:175` 为过渡动画 + SnapshotWidget 有意设计）；`BackdropFilter` 仅 `ui/liquid_glass_capture_behind.dart:105`；`saveLayer` 5 处均在 `ui/` 玻璃/绘制内部；`jsonDecode` 28 处（多数为小配置/设置 JSON；`kernel_core.dart` 通用 FFI 响应解码已由 PERF-23 覆盖大请求场景）；`ListView(children:)` 0 处；`Timer.periodic` 14 处均已覆盖；`ref.keepAlive` 0 处；`Isolate.run` 2 处（`rule_importer.dart:220`、`rust_log_query_core.dart:76`）。
  - **核验标注（2026-12-29）**：多数统计核对一致（`FutureBuilder` 3、`MediaQuery.of` 12、`Opacity(` 18、`BackdropFilter` 1、`saveLayer` 5、`jsonDecode` 28、`Timer.periodic` 14、`ref.keepAlive` 0、`Isolate.run` 2），但有两处偏差：① `ListView(children:)` 并非 0 处——按多行写法统计共有 16 处非懒加载 `ListView(children: [...])`（如 `widgets/stat_strip.dart:227`、`pages/search/global_search_page.dart:59`/`:91`、`pages/hub/agent/agent_analysis_sheet.dart:109`、`pages/observability/request_export_apps_sheet.dart:64`、`pages/rules/batch_editor_page.dart:103`、`ui/list_sections.dart:70` 等），本文件后文（`global_search_page.dart`、`agent_analysis_sheet.dart`、`request_export_apps_sheet.dart`、`stat_strip.dart` 等条目）也分别提及，原统计应为单行正则 `ListView(children:` 漏计；② `saveLayer` 5 处中 `widgets/appearance/mini_screen_painter.dart:287` 位于 `widgets/` 而非 `ui/`（属预览绘制内部），其余 4 处在 `ui/`。
- `pages/hub/subscription/subscription_version_page.dart`：版本历史页每次 build 重新查询并解码最多 10 份完整规则快照、`_compare` 主 isolate 同步 diff 已记录为 PERF-06；`CircularProgressIndicator` 已记录为 UI-03；`MediaQuery.sizeOf` 仅依赖尺寸，正常。
- `pages/hub/troubleshooting/troubleshooting_log_content_page.dart:29,35,90`：`FutureBuilder` 的 `future` 为 `initState` 中缓存的 `_read`，不在 build 中创建，正常。
- `pages/system/developer_page.dart:328-330`：`FutureBuilder<int>(key: ValueKey(revision), future: _databaseBytes(), ...)` 在 build 中创建 Future，开发者页重建频率低、影响小，属观察项。
- `pages/appearance/wallpaper_page.dart:136,187`：`MediaQuery.of(context)` 全量依赖（页面无键盘输入、重建频率低，影响小），属观察项。
- `pages/hub/storage/auto_cleanup_category_page.dart:201`、`pages/hub/subscription/subscription_tools_pages.dart:203`：`MediaQuery.of` 仅在 `showTimePicker` builder 内使用，正常。
- `pages/home/widgets/home_headline.dart:24-41`：`Opacity` 包裹带动画的电源按钮与诗句文本，已并入 PERF-32。
- `pages/logs/logs_page.dart`、`pages/home/home_page.dart`、`pages/home/widgets/provider_sheet.dart`、`pages/home/dashboard/detail/site_latency_sites_page.dart`、`status_detail_page.dart`、`pages/observability/requests_page.dart`、`pages/hub/agent/agent_providers_page.dart`、`agent_api_page.dart`、`pages/hub/troubleshooting/troubleshooting_page.dart`、`pages/subscriptions/subscriptions_page.dart`、`pages/hub/subscription/mirror_templates_page.dart`、`pages/hub/troubleshooting/troubleshooting_issues_view.dart`、`pages/tools/tools_page.dart`、`pages/rules/batch_editor_page.dart`、`pages/subscriptions/subscription_edit_page.dart`、`pages/automation/automation_edit_page.dart`、`pages/hub/rules/rule_control_page.dart`、`resolution_mode_page.dart`、`pages/config/on_demand_page.dart`、`pages/appearance/font_family_page.dart`、`pages/logs/log_stats_card.dart`、`logs_race_page.dart`、`logs_overview_card.dart`、`pages/home/dashboard/cards/log_list_cards.dart`、`traffic_structure_card.dart`：已复查，未发现新问题（`batch_editor_page.dart` 已记录为 PERF-43，`automation_edit_page.dart` 顶栏/删除确认已记录为 UI-23/24）。
- `data/native/flow_bridge.dart`、`mitm_inspection_bridge.dart`、`data/db/kernel_core.dart`：仅 MethodChannel/FFI 封装与通用响应解码，未发现新问题（`kernel_core.dart` 大请求已并入 PERF-23）。

**数据层/数据库与剩余页面复查（本轮）**

- `data/db/database_schema.dart`：规则/日志/流量/自动化表均建有必要索引（`block_rule`/`allow_rule` 唯一索引与 `appScope`、各 `*_rule_source.source`、`dns_log` 多组 `(result, timestamp)` 等、`http_request_log`、`app_traffic_*`、`automation_event`），未发现缺失索引。
- `data/db/rule_repository.dart`：`loadAllPaged`/`loadKindPage` 以 `loadPageSize=800` 分页并配合 `ScrollActivityGate.whenIdleAsync` 让出主线程，`_subscriptionNames` 仅查 `id/name`，未发现新问题（全量加载到内存已记录为 PERF-12）。
- `data/db/subscription_repository.dart`：`all`/`byUrl`/`byGroupId`/`reconcileRuleCounts` 等查询有索引且数据量受订阅数限制；`reconcileRuleCounts` 仅处理 `ruleCount = 0` 的订阅，未发现新问题。
- `data/db/race_log_repository.dart`、`http_request_repository.dart`、`dns_log_repository.dart`、`dns_query_repository.dart`、`bootstrap_log_repository.dart`、`dns_cache_repository.dart`、`app_traffic_repository.dart`、`automation_repository.dart`：SQL 由 Rust `plan` 生成并带 `limit`/时间窗，`http.row`/`dns.row` 的状态分类在 Rust 侧完成（无逐行 FFI），未发现新问题；`automation_event` 无清理已记录为 PERF-40。
- `data/db/rule_version_repository.dart`：`history`/`_metadata`/`recordVersion` 已由 PERF-06、PERF-26 覆盖。
- `data/db/rule_list_cache.dart`：二进制分页缓存带校验和，`RandomAccessFile` 在 `finally`/`close` 中关闭，未发现泄漏。
- `data/cleanup/data_cleanup_service.dart`、`cleanup_sql.dart`：清理按表存在性检查后在事务内批量删除，未发现新问题。
- `data/db/rule_bootstrap.dart`、`rule_database_recovery.dart`、`database_file_recovery.dart`、`rule_backup_restore.dart`：`ensureChecked` 每 DB 每进程一次，`RuleBackupRestorer.restore` 仅在 `rebuilt` 状态触发；`quick_check`/快照备份已记录为 PERF-30。
- `data/db/app_database.dart`：`_repairSchema` 每次 `open` 重放全部 DDL 并逐表查询 `sqlite_master`，已记录为 PERF-45。
- `data/search/global_search_index.dart`：每次输入重建索引已记录为 PERF-22。
- `data/export/request_log_csv_exporter.dart`：CSV 按 64K 字符分块回调写出；`requestLogExportMaxRows = 50000` 时先把最多 5 万行读入内存再排序输出，属有界观察项（主线程写块已由 PERF-19 覆盖）。
- `data/recognition/recognition_repository.dart`：配置/头像下载均有字节上限（`_readLimited`/`maxAvatarBytes`），头像内存缓存与串行队列有界，未发现新问题。
- `data/fonts/font_repository.dart`：`registerAll` 逐个 `readAsBytes` 加载导入字体，字体数量少，未发现新问题。
- `data/wallpaper/wallpaper_storage.dart`、`wallpaper_render.dart`：文件复制与图片编码均为异步且页面侧有帧缓存，未发现新问题。
- `data/tools/ip_quality_checker.dart`、`data/update/app_update_checker.dart`、`data/agent/agent_api_client.dart`：均有超时并在 `finally` 关闭 `HttpClient`，响应体受接口/模型输出限制，未发现新问题。
- `data/prefs/legacy_prefs_store.dart`、`legacy_settings*.dart`：启动时一次性读取快照到内存，写入异步走 MethodChannel，JSON 均为小配置，未发现新问题。
- `data/native/auto_backup_bridge.dart`：`list`/`read` 走原生后台 worker，`read` 全量读入已并入 PERF-23。
- `data/errors/*`：错误目录/日志为小数据量，未发现新问题。
- `pages/rules/rules_page.dart`：`ruleSectionSlivers` 使用 `SliverPrismList` + `MemoBuilder` 懒加载；`ruleSections` 每次 build 分组已并入 PERF-12；`Opacity` 已记录为 PERF-32。
- `pages/traffic/traffic_page.dart`、`traffic_all_page.dart`、`traffic_total_page.dart`、`traffic_bars.dart`：30 秒 bump 与 revision 重算已记录为 PERF-13；`traffic.all` 按 `package_name` 聚合（行数受应用数限制），图表为轻量 Widget，未发现新问题。
- `pages/logs/logs_bootstrap_page.dart`、`logs_cache_page.dart`、`logs_subscription_stats_page.dart`、`hit_ranking_page.dart`：使用 `SliverPageBody`/`lazySectionSlivers` 懒加载，查询带 `limit`，未发现新问题。
  - **核验标注（2026-12-29）**：结论（未发现新问题）成立，但 `logs_bootstrap_page.dart` 的实现描述不准确。该页使用 `PageBody`（`pages/logs/logs_bootstrap_page.dart:30`，内部为非懒加载 `ListView`），并非 `SliverPageBody`/`lazySectionSlivers`；其数据源 `bootstrapStatsProvider`（`state/log_dashboard_providers.dart:127-140`）调用 `BootstrapLogRepository.recentStats`（`data/db/bootstrap_log_repository.dart:52-64`），SQL 为 `bootstrap.recent` 带 `since` 过滤、按 IP 聚合，没有显式 `limit`（结果行数受 Bootstrap IP 数量限制）。其余三页（`logs_cache_page.dart`、`logs_subscription_stats_page.dart`、`hit_ranking_page.dart`）确为 `SliverPageBody`/`lazySectionSlivers`。
- `pages/observability/request_export_page.dart`、`requests_rows.dart`、`requests_apps.dart`、`requests_detail.dart`：导出上限 5 万行、分块写出；请求流分页加载，`requestFeedProvider` 常驻 watch revision 已并入 PERF-13；未发现新问题。
- `pages/home/dashboard/cards/*`、`detail/*`：`memory_card`/`site_latency_card` 定时器在 `dispose` 取消且受可见性控制；`network_speed_detail_page` 仅对采样列表求统计；未发现新问题。
- `pages/appearance/*`：壁纸页图片解码异步且有帧缓存，图库数量受 `maxWallpaperImages` 限制；`settings_parity_pages` 使用 300ms 防抖；未发现新问题。
- `pages/hub/provider/*`、`pages/hub/network/*`、`pages/hub/storage/*`、`pages/hub/config/*`、`pages/hub/agent/*`、`pages/hub/feature_hub/*`、`pages/hub/recognition/*`、`pages/hub/rules/*`：未发现新性能/内存问题；`outbound_proxy_pages` 1 秒定时器已记录为 PERF-03；`agent_markdown_view` 在 build 中解析 Markdown，但分析为非流式、结果只更新一次，属可接受观察项。
- `pages/automation/*`、`pages/subscriptions/*`、`pages/server/*`、`pages/tools/*`、`pages/system/*`、`pages/about/*`、`pages/health/*`、`pages/mode/*`、`pages/network/*`、`pages/search/global_search_page.dart`、`pages/forms/*`、`pages/config/*`：未发现新性能/内存问题；`server_home_page`/`server_home_status` 定时器受 `PageVisibilityMixin` 控制；`global_search_page` 已记录为 PERF-22。
- `state/work_mode_power.dart`、`state/work_mode_providers.dart`、`state/health_providers.dart`：VPN 运行期间 1 秒/3 秒轮询未受可见性控制并驱动 `healthReportProvider` 每秒重算，已记录为 PERF-44。
- `widgets/stat_strip.dart` 的 `PageBody` 为非懒加载 `ListView(children:)`，当前使用页面子项数量有限；含长列表的页面均使用 `SliverPageBody`/`AppListScrollView`/`SliverPrismList`，属观察项。

**UI 设计一致性逐页复查（本轮）**

- 设计系统基础核对：`ui/typography.dart`（`AppTextRole` 字号/字重/行高）、`ui/shape.dart`（`AppCorner.standard=24`、`AppRadius`、`AppShape`）、`ui/dialog_actions.dart`（`CommonDialog` 操作按钮布局）、`ui/scaffold.dart`（`CommonScaffold` 参数：`actions`/`iconActions`/`primaryAction`/`confirmationAction`/`menuItems`/`searchState`）、`ui/scaffold_actions.dart`（`AppBarActionButton` 为 `IconButton` + `BarItemGlyph` + 选中态样式；`_foldBarActions` 只折叠 `primaryAction`/`iconActions`）、`ui/scaffold_build.dart:225-308`（`widget.actions` 仅包一层 `ElasticPress`，不走 `AppBarActionButton`/`BarItemGlyph`/选中态/溢出折叠）。
- 顶栏操作约定：9 个页面仍使用 `actions: [IconButton(...)]` 而非 `iconActions: [IconButtonData(...)]`，已记录为 UI-25；`automation_edit_page.dart` 已记录为 UI-23。
- 直接 Material 按钮：`FilledButton`/`FilledButton.tonal`/`FilledButton.tonalIcon`/`TextButton` 在空状态/错误态/外观页/规则测试页/日志仪表盘等已由 UI-12、UI-13、UI-21 覆盖；`CommonDialog` 的 `TextButton` 操作是约定（`ui/dialog_actions.dart` 布局），不算问题；`user_agents_dialog.dart:91,95`、`rules_dialogs.dart:64,68,116,120`、`developer_page.dart:75,79,182,186`、`sponsor_page.dart:222`、`data_cleanup_common.dart:76,106`、`server_common.dart:136,202`、`profiles_page.dart:180`、`net_profile_page.dart:201` 等 `TextButton` 均在 `CommonDialog`/`showFloatingDialog` actions 中，符合约定。
- `BorderRadius.circular(` 直接使用：`wallpaper_gallery.dart:69`（6）、`wallpaper_controls.dart:105`（5）、`requests_detail.dart:298`（1）、`appearance_color_page.dart:208`（36）均为小元素/圆形色块，属合理局部用法，未单独立条。
- `Colors.` 硬编码：`wallpaper_gallery.dart:435`（未选中边框 `Colors.white`，叠在图片上可接受）、`sponsor_page.dart:187,233`（白色支付卡片背景上）、`appearance_color_page.dart:418-419`（按亮度选黑/白文字）、`home_power_button.dart:119`（黑色 10% 阴影）、`error_report_sheet.dart:59`（透明 Scaffold，UI-04 已覆盖）、`custom_issue.dart:51`（按亮度选黑/白）、`server_home_status.dart:399`（透明）均属合理用法。
  - **核验标注（2026-12-29）**：所列位置均属实且属合理用法，但清单不完整。还遗漏了 `overlay/floating_log_rows.dart:47`（`Colors.black54` 阴影）、`:198`（`Colors.transparent`）、`shell/dock_shell.dart:210`（透明）、`widgets/dashboard/dashboard_edit_list.dart:52` 与 `widgets/dashboard/dashboard_card.dart:65`（透明）、`widgets/appearance/color_palette_picker.dart:265,278,365,369,409,413`（黑/白对比色）、`widgets/appearance/mini_screen_painter.dart:311`（`Colors.white.withValues(alpha: 0.55)` 预览）等，均属透明/阴影/对比色/预览用途，未发现明显不一致。
- `Divider(`：`traffic_bars.dart:51` `Divider(height: 1)` 无颜色，UI-06 已覆盖分割线颜色/透明度不统一。
- `InkWell`：`log_stats_card.dart:301,344`、`server_home_status.dart:402` 用于卡片内点击区域，未发现明显不一致（观察项，未单独立条）。
- `CircularProgressIndicator`/`LinearProgressIndicator` 在 `pages/` 中仅 `subscription_version_page.dart`（UI-03）与 `error_report_sheet.dart`（UI-04）已覆盖。

---

## 四、后续排查计划

1. **UI 设计（已完成设计系统基础与顶栏/按钮/圆角/硬编码颜色/分割线/进度指示器复查，继续逐页复查）**：`pages/home`、`pages/hub`、`pages/logs`、`pages/traffic`、`pages/settings`、`pages/appearance`、`pages/system` 的间距、圆角、字号、图标、空状态、加载态、错误态已抽查；后续重点复查 l10n 覆盖与硬编码文案（UI-22 同类）、破坏性操作确认（UI-24 同类）、顶栏按钮约定（UI-23/UI-25 同类）与剩余页面的局部样式。
2. **Flutter 性能/内存（已完成全项目扫描与主要页面复查，继续复查）**：`FutureBuilder`、`MediaQuery.of`、`Opacity`/`BackdropFilter`/`saveLayer`、`ListView(children:)`、`Timer.periodic`、`ref.keepAlive`、`Isolate.run`、`jsonDecode` 已完成全项目扫描（见上）；后续重点复查 `pages/` 中每次 build/输入触发的全量集合复制与解析（PERF-43 同类）、`FutureBuilder`/`FutureProvider` 在 build 中创建 Future（PERF-06 同类）、定时器可见性/前后台控制（PERF-44 同类）、大列表与图片解码缓存、Riverpod `watch` 范围与 `onDispose`。
3. **Kotlin 系统层（已完成剩余文件核查）**：后续仅针对新增/修改代码复查，以及验证 PERF-36 ~ PERF-41 的修复回归。
4. **Rust 工作区（本轮已完成剩余 crates 核查）**：`diting-cleanup-core`、`diting-dns-config-core`、`diting-kernels`、`diting-log-query-core`、`diting-native`、`diting-rule-import-core`、`diting-subscription-core` 已核查；dev crates 不打包进应用。后续仅针对新增/修改代码复查，以及验证 PERF-15/PERF-41 的修复回归。
5. **数据层与数据库（已完成主要文件核查，继续复查）**：SQLite 索引/分页、日志与流量清理、备份/导入内存峰值、全局搜索索引、订阅更新与版本快照读写已核查（见上）；后续重点复查网络下载/导入路径的内存上限（PERF-42 同类）、版本快照读写（PERF-26/PERF-06 同类）与数据库打开/schema 修复（PERF-45 同类）。
6. **复查与更新**：每轮完成后回写本文件，合并重复项、更新验证状态；若文档超过约 1500 行再按类别拆分 `research-01.md`、`research-02.md`。
