# Android 多进程架构

本文档约束 Android 端的进程划分与跨进程通信。目标是让「数据面（隧道）」和
「UI / 入口组件」互不拖累：任何一方崩溃、OOM 或被系统清理，都不应让对方一起消失。

## 进程布局

| 进程 | 组件 | 生命周期 |
| --- | --- | --- |
| 主进程（默认） | Flutter UI、全部 MethodChannel 桥、`DitingApplication` 主进程初始化、规则库自检、自动化、小组件、快捷开关 | 随界面 |
| `:dataplane` | `DitingVpnService`、`ExpressVpnService`、`ServerDnsService`、`DataPlaneQueryService` | 数据面前台服务 |
| `:ruleimport` | 订阅导入（Rust bundled SQLite 写规则库）+ 规则索引编译 | 绑定即用 |
| `:log` | 运行日志抓取 | 用户手动抓取 |
| `:overlay` | 浮窗 Flutter 引擎 | 浮窗显示期间 |
| `:shortcut` | 小组件、快捷开关与磁贴开关 | 系统回调 |
| `:automation` | 开机/应用更新后的自启动接收器 | 系统广播 |

**自动化规则引擎、定时任务与 WorkManager 仍留在主进程**：它们会写自动化偏好
（`rule_last_run_*`）、读全局库，并依赖只在主进程初始化的 WorkManager。
在这些数据改为单写者之前不拆，避免多进程写同一个 SharedPreferences。
`BootAutoStartReceiver` 只读偏好并下发启动 Intent，因此可以先拆出去。

进程名一律不带连字符：Android 16/17 的 `PackageParser` 读取带连字符的
`android:process` 会抛 `ClassCastException`，安装直接失败。

## 跨进程契约

### 1. 状态：`DataPlaneState`（文件 + 广播）

数据面进程是运行状态的**唯一写入方**。每次状态变化写一份小 JSON：

```text
filesDir/dataplane/state-<mode>.json
{
  "mode": "normal",
  "running": true,
  "persisted": true,
  "pid": 12345,
  "updatedAt": 1700000000000,
  "detail": { ...与旧 VpnRuntime/ServerProcessState 完全同形的状态 map... },
  "startConfig": { ...最近一次启动参数... }
}
```

- 写入使用「临时文件 + rename」，避免读到半截 JSON。
- `running` 读取时还要校验 `pid` 仍存活，防止数据面进程被杀后留下「永远运行中」
  的僵尸状态。**存活判断必须用 `ProcessLiveness`（`kill(pid, 0)`），不能用
  `/proc/<pid>`**：Android 12+ 的 `/proc` 以 `hidepid=invisible` 挂载，非 debuggable
  的 release 进程彼此不可见，同 UID 的兄弟进程也会被误判为已退出——这正是
  「release 包服务一启动就显示已停止」的根因。运行时日志抓取的目标进程 watchdog
  同样使用该工具。
- 状态变化（启动 / 停止 / 失败 / 进入 reclaim）发送包内广播
  `com.haoze.diting.dataplane.STATE_CHANGED`；**统计与速率的 1Hz 刷新只写文件、
  不发广播**，避免高频广播。
- 读取在进程内缓存解析结果，以文件标识（inode/fileKey）、长度和纳秒级 mtime
  作为缓存键；写入始终使用「临时文件 + rename」，每次写入都会替换文件标识，
  同一毫秒内长度相同的两次写入也不会命中旧值。写入方在写完后主动失效缓存。
  高频读取不再重复解析 JSON，跨进程读取仍能拿到最新值，不受 SharedPreferences
  的进程内缓存影响。

**SharedPreferences 的红线**：SharedPreferences 在多进程下每个进程各有一份缓存，
两个进程写同一个 key 会互相覆盖。因此运行数据全部按「单一写者」拆分：

| 文件 | 写入方 | 读取方 | 说明 |
| --- | --- | --- | --- |
| `dns_vpn_prefs` / `express_vpn_prefs` | 主进程 | 数据面（启动时） | 用户设置：协议、分流、工作模式等 |
| `filesDir/dataplane/outbound-proxy-status.json` | 数据面 | 主进程 | 出站代理引擎状态（connecting / ready / error）；原子写入，主进程每次直接读文件 |
| `?vpn_prefs_start` | 数据面 | 主进程 / 数据面 | 最近一次启动参数；启动时一次性读取 |
| `vpn_runtime_state` | 数据面 | 数据面 | `vpn_running` 运行标记 |
| `server_mode_prefs` | 主进程 | 数据面（启动时） | 服务器模式设置与 `cache_dns_config` |
| `server_runtime_prefs` | 数据面 | 主进程 / 数据面 | `prefer_root` |
| `floating_log_window` | `:overlay` | `:overlay` | 悬浮球位置；透明度等设置仍由主进程写 `dns_vpn_prefs` |

读取顺序统一为：**跨进程状态 `startConfig` → 专用运行文件 → 旧设置文件**。
`DataPlaneState.startConfig` 在数据面停止后仍然保留，因此冷启动、磁贴重放和
自动化重放都拿得到最近一次配置。

**用户设置在运行中修改**：主进程写入的设置不会主动推给数据面进程（SharedPreferences
的进程内缓存不会跨进程刷新）。依赖设置的运行期行为（如日志保留策略）在下一次
启动/重载时生效；需要立即生效的配置走 `DataPlaneQueryService` 或服务 Intent。

### 2. 实时查询：`DataPlaneQueryService`（绑定式 Messenger）

只有「必须访问运行中引擎实例」的操作才走绑定查询：

| op | 说明 |
| --- | --- |
| `flows` | 连接流快照 |
| `dnsLookup` | 经内核解析域名 |
| `applyDnsConfig` | 运行中应用新 DNS 配置 |
| `applyPause` | 应用暂停 / 仅白名单 |
| `refreshNotification` | 刷新前台通知 |
| `clearCache` | 清空服务器模式 DNS 缓存 |

- 请求 / 响应通过 `Messenger`，正文是短 JSON；不做高频轮询。
- 主进程在调用前先看 `DataPlaneState`：没有数据面在跑就立即返回「未运行」，
  避免为了回答一个问题把 `:dataplane` 拉起来。
- 每次调用绑定一次、收到结果即解绑；超时 5 秒。

### 3. 控制：Intent

启停、重载规则、切换 IPv6、应用 DNS 配置等命令继续使用显式 Intent：

- `startForegroundService` 启动前台服务；
- `startService` 下发运行中的命令；
- 命令幂等，重复下发不会破坏状态。

## SQLite 约束

- Rust bundled SQLite 与 Android 系统 SQLite **绝不能在同一进程内写同一个库**。
  订阅导入固定放在 `:ruleimport`（Rust 写），主进程与数据面只使用 Android SQLite。
- 同一进程内只允许一套 SQLite 实现访问一个库；跨进程访问由文件锁协调，
  已统一开启 WAL + busy timeout。
- **跨进程共用的库在运行期不得显式 close**：SQLite 关闭 WAL 连接时会尝试
  checkpoint 并 unlink `-wal`/`-shm`；另一个进程可能正好还握着这个 WAL，
  之后写入会落进已删除 inode，进程一死就丢失。sqflite 的原生连接缓存、
  `AppDatabase` 的连接缓存都按进程生命周期保留即可。
- Rust 的规则导入连接固定设置 `SQLITE_DBCONFIG_NO_CKPT_ON_CLOSE`，并在导入
  提交后执行一次 PASSIVE checkpoint，避免主进程承担大 WAL 的搬运。
- 订阅导入的 `ruleCount` / `lastUpdated` / `ruleSetHash` 在 Rust 的同一事务内
  写回，进程在 `markImported` 之前退出也不会丢计数；启动时还会按 `sub_<id>`
  来源计数修复 `ruleCount = 0` 的历史残留。
- 规则库、日志库在 `:dataplane` 与主进程之间是跨进程访问 → 合法；但仍要保证
  数据面进程不会同时加载 Rust 的规则写库逻辑。

## 深链入口

订阅深链（`diting://install-sub`、`diting://install-config`）统一由主进程的
`DeepLinkBridge` 处理：冷启动读取 `intent`，热启动由 `onNewIntent` 通过
`com.haoze.diting/deeplink` 通道推给 Flutter。MainActivity 显式设置
`flutter_deeplinking_enabled=false`，避免 Flutter 引擎再把原始 `diting://`
URI 作为路由信息推入 GoRouter，覆盖订阅页跳转。

## 进程初始化

`DitingApplication.onCreate` 在每个进程都会执行：

- 所有进程：`RuntimeEventLog.install`、崩溃落盘。
- 仅主进程：WorkManager、自动化监听、规则残留自检、`DataPlaneState` 观察者。
- 数据面进程：不初始化 WorkManager / 自动化。

## 故障与日志

- 数据面 Java 崩溃由各进程自己的 `Thread.setDefaultUncaughtExceptionHandler`
  写入崩溃日志；数据面进程被杀后，`DataPlaneState` 的 pid 校验（`ProcessLiveness`）
  会让界面立即看到「未运行」，不再出现僵尸运行态。
- 运行事件日志按进程拆分文件（`runtime-events-<process>.log`），读取时统一合并，
  避免两个进程同时追加/轮转同一个文件。
- 运行日志抓取默认盯主进程 pid；需要抓数据面时按 pid 或 logcat tag 扩展。

### 4. 浮窗：主进程决策 + `:overlay` 宿主

- 主进程的 `FloatingLogOverlay` 只做显示决策（VPN 运行、应用前后台、用户关闭、
  权限），通过**绑定**控制 `:overlay` 的 `OverlayHostService`。
- 用绑定而不是 `startService`：应用退到后台时正是需要显示浮窗的时刻，后台
  `startService` 会被系统限制；绑定允许后台创建服务，并在浮窗期间保持宿主存活。
- 用户关闭浮窗由宿主广播 `ACTION_DISMISSED` 回主进程，主进程记录 `dismissed`，
  不会立即重新弹出。
- 悬浮球位置写在 `floating_log_window`，只由 `:overlay` 写，避免覆盖主进程设置。

## 迁移顺序

1. 数据面 → `:dataplane`（已完成）。
2. 浮窗 → `:overlay`；规则索引 → `:ruleimport`（已完成）。
3. 小组件 / 快捷开关 → `:shortcut`；开机自启 → `:automation`（已完成）。
   自动化规则引擎与 WorkManager 待自动化偏好完成单写者拆分后再迁移。

每一步都保持 MethodChannel 语义不变，界面代码无需改动。

## 自动化状态广播

外部自动化（Tasker/adb）的 `STATE_CHANGED` 广播统一由**主进程**在
`DataPlaneState` 状态变化时发出。数据面进程不再直接广播：自动化开关等偏好由
主进程写，数据面进程的 SharedPreferences 缓存可能落后。
