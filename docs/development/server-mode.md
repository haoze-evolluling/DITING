# Android 服务器模式

服务器模式是第三种工作模式，和普通/简洁模式共用同一个 Rust 内核，不再有独立的 Rust 进程：

- DNS 解析、上游调度、缓存、阻断与查询日志全部由进程内 `Engine` 完成。
- 对局域网提供 DNS 由内核的 standalone 监听（`Engine.startStandalone`）承担，日志写进服务器模式
  自己的日志库，和普通/简洁模式共用同一套表结构。
- Android 前台服务 `ServerDnsService` 只负责内核生命周期、监听端口监督与 Root 端口重定向。
- Flutter 侧通过 MethodChannel `com.haoze.diting/server` 启停服务；配置、订阅、统计和日志直接读写
  服务器模式的数据集，不再有控制 Socket。

## 数据集

服务器模式的数据集（`DataSet.server`）与普通/简洁模式平级：

| 项目 | 位置 |
| --- | --- |
| 偏好 | `diting_server_prefs` |
| 规则与订阅 | `diting_server_rules_v2`（`StorageContract.serverRulesDatabase`） |
| 日志与缓存镜像 | `diting_server_logs_v2`（`StorageContract.serverLogsDatabase`） |
| 规则索引 | `files/rule-index/server` |

规则表、订阅表、`dns_log`、`dns_race_log`、`bootstrap_log`、`dns_cache` 的结构与其他数据集完全
一致，后续新增字段只需改一处 schema。`dns_log` 额外记录服务器模式需要的客户端与链路字段：
`clientIp`、`clientName`、`protocol`、`upstreamProvider`、`rcode`、`cacheHit`、`durationMs`、`ttl`。

## 配置

- 上游、缓存、Bootstrap、阻断响应、过滤开关与日志保留直接复用普通模式的配置页与偏好键，
  写入服务器数据集容器 `diting_server_prefs`；Flutter 通过 `tunnelDocument` 生成内核的
  `DnsConfig` 文档，启动和修改配置时都走同一条 `apply_dns_config` 路径。
- 监听身份、本机接管、启动开关等服务器专属字段仍保存在
  `diting_server_prefs/server_config_json`，由设置页的服务器分组维护。
- 旧版 `server_config_json` 中的上游、缓存、过滤等字段在首次读取时一次性补写进普通模式偏好，
  之后以普通模式页面写入的值为准；服务器模式特有的 `filter.lists` 仍来自订阅表。

## 监听与 Root

监听端口保存在服务器配置的 `listen.port`，可在服务器设置中自定义（1–65535）。默认 Root 模式为
`53`，非 Root 模式为 `1053`。内核（应用 UID）实际监听的端口由 `ServerPorts.enginePortFor` 决定：
配置端口不小于 1024 时直接监听 `0.0.0.0:<port>`（含 IPv6），无论是否开启 Root 模式；只有特权端口
（如 Root 模式的默认 53）才回落到 1053，再由 `su` 把配置端口重定向进来。开启本机接管时再额外启动
一个只绑定 `127.0.0.1:1054`（含 `::1`）的监听；若局域网监听端口为 1054，则本机监听自动改用 1055
避免冲突。

| 启动方式 | 对外端口 | 行为 |
| --- | --- | --- |
| 非 Root | `<port>`（默认 `1053`，需 ≥ 1024） | 直接监听 `<port>`，客户端需显式指定端口 |
| Root | `<port>`（默认 `53`） | 通过 `su` 执行一段极小的 iptables 脚本，把入站 UDP/TCP `<port>` REDIRECT 到内核监听端口 |
| Root + 本机接管 | `<port>` / `1054` | 入站 `<port>` 重定向到内核监听端口（`<port>` ≥ 1024 时直接监听，无入站规则）；本机 `nat OUTPUT` 53 → 1054（仅回环） |

Root 模式下只有特权端口需要重定向：配置端口 ≥ 1024 时内核直接监听它，脚本只在开启本机接管时
安装本机规则，不再占用 1053。这样其它常驻程序占用 1053（例如 Tailscale 的 MagicDNS 代理）
不会影响自定义端口的服务器模式启动。

端口重定向由 `ServerPortRedirect` 完成，脚本来自应用私有目录（默认 Root 模式即
`PORT=1053`、`PUBLIC_PORT=53`）：

```text
iptables  -t nat -I PREROUTING -p udp --dport 53 -j REDIRECT --to-ports 1053
iptables  -t nat -I PREROUTING -p tcp --dport 53 -j REDIRECT --to-ports 1053
ip6tables -t nat -I PREROUTING -p udp --dport 53 -j REDIRECT --to-ports 1053
ip6tables -t nat -I PREROUTING -p tcp --dport 53 -j REDIRECT --to-ports 1053
```

自定义端口时脚本使用 `--dport "$PUBLIC_PORT"` 与 `--to-ports "$PORT"`；当两者相等时跳过局域网
重定向规则。REDIRECT 只改目的地址，源地址保持不变，所以内核日志里的客户端 IP 是真实值。脚本在
`su` 会话里阻塞读取 stdin；App 进程退出后 stdin 关闭，脚本的 EXIT trap 会删除规则，不会残留
“把 DNS 指向死端口”的规则。Root 不可用、`iptables` 缺失或规则校验失败时：自定义端口 ≥ 1024
改为直接监听该端口，特权端口（如 53）自动回退到 1053，并在日志中说明。

Root 探测仍是带 6 秒超时的 `su -c id -u`。启动偏好 `prefer_root` 保存在 `server_mode_prefs`。

## 本机 DNS 接管（无需 VPN）

服务器模式可以在 Root 下同时接管本机 DNS，不建立 VPN 通道，因此可以和其它 VPN 应用同时运行。
设置入口：服务器设置 → 监听 → **接管本机 DNS**；开启时会自动打开 Root 模式。规则机制移植自
BlockAds 7.2.1 的 Root Proxy Mode（GPL-3.0）：

| 项目 | 规则 |
| --- | --- |
| 本机 DNS | `nat OUTPUT` 自定义链 `DITING_LOCAL_DNS`：UDP/TCP 53 → `REDIRECT --to-ports 1054`（仅回环监听） |
| 自身放行 | 链首按本应用 UID `RETURN`，避免内核的上游查询被再次重定向 |
| VPN 应用放行 | 链首同时按当前生效 VPN 的属主 UID `RETURN`，避免代理类 VPN 的上游 DNS 与内核互相重定向（Android 11+ 优先读 `ownerUid`，脱敏时由 Root 读取 `dumpsys connectivity`） |
| DoT 拦截 | 可选 `filter OUTPUT` 自定义链 `DITING_LOCAL_DOT`：TCP 853 → `REJECT` |
| Private DNS | 接管前读取 `private_dns_mode` 原值并写入 `files/server_private_dns.state`，然后置为 `off`；停止时恢复 |
| IPv6 | `ip6tables nat` 可用时与 IPv4 同构；内核缺少 IPv6 NAT 时不动 IPv6 DNS，避免 netd 解析器持续选中被拒绝的服务器 |

本机接管必须使用单独的 `127.0.0.1:1054`（局域网监听端口为 1054 时为 1055）监听：`REDIRECT` 在
`nat OUTPUT` 里会把目的地址改成 `127.0.0.1`，应答源地址也必须是 `127.0.0.1` 才能被 conntrack
还原成原始 DNS 服务器。若与局域网共用 `0.0.0.0:<port>`，内核会按客户端地址选择源地址（例如
VPN 隧道地址 `198.18.0.1`），客户端会把应答当成伪造包丢弃并回 ICMP 不可达，表现为“解析成功写入
日志但本机仍然拿不到结果”。

VPN 应用放行的原因是：Clash 一类代理会把自身发往上游的 UDP/TCP 53 从本机 socket 发出。
如果这些查询也被重定向回内核，内核查上游时又会进入 VPN 隧道、再次被 VPN 的 DNS 劫持，
双方互相重定向直到超时，日志里会出现大量 `context deadline exceeded`。归属 UID 优先通过
`NetworkCapabilities.ownerUid`（Android 11+）读取，但系统只对本应用拥有的网络公开该字段，
第三方 VPN 会被脱敏；拿不到时由 Root 执行 `dumpsys connectivity`，从当前 VPN 网络的
`NetworkAgentInfo` 读取 `OwnerUid`。结果按 VPN 网络句柄缓存，服务运行期间 VPN 连上或断开时
自动重装一次规则；解析失败时退回只放行本应用自身。

规则和局域网入站规则由同一段 `su` 脚本安装。脚本仍然阻塞读取 stdin，App 进程退出后
EXIT trap 会删除本机与入站规则、恢复 Private DNS。若进程被强制杀死导致 trap 未执行，
下次启动会读取状态文件恢复 Private DNS。

能力边界：

- 只接管本机 53 端口。应用内置的 DoH 或硬编码加密解析不会被 53 重定向捕获；开启 DoT 拦截可以
  阻止使用 853 的应用，但自行使用 DoH 的应用仍可绕过。
- 内核缺少 `ip6tables nat`（`CONFIG_IP6_NF_NAT` 未编译）时只能重定向 IPv4 DNS。若当前网络
  下发 IPv6 DNS，Android 会优先走 IPv6，这部分本机查询绕过接管与日志；服务会在状态里回报
  `localTakeoverIpv6Bypass`，设置页与首页显示「IPv6 未接管」提示。不会封禁 IPv6 DNS 强行回退
  （netd 会把 ICMP 拒绝当作内部错误，可能持续选中被拒的服务器导致整机解析中断）。
- 本机查询在日志里的客户端 IP 是手机自身的地址（REDIRECT 只改目的地址，不改源地址）；
  服务器模式暂不做 UID 归属，因此日志不会显示具体来源应用。
- 同时运行其它 VPN 时，VPN 应用自身的上游 DNS 会被放行、不经过本机过滤（否则会成环）；
  被该 VPN 代理的普通应用查询仍由内核拦截与记录。
- 本机接管与局域网监听共用服务器模式的配置、规则库和日志库；切换开关需要重启 DNS 服务后生效。
- Private DNS 是系统全局设置，接管期间会被关闭；停止服务时恢复。

调试：

```bash
adb shell su -c 'iptables -t nat -S DITING_LOCAL_DNS'
adb shell su -c 'iptables -t filter -S DITING_LOCAL_DOT'
adb shell su -c 'settings get global private_dns_mode'
adb logcat -s ServerDnsService ServerPortRedirect
```

## 日志链路

`Engine` 的 `LogItem` 增加客户端与链路字段后，经 `batch_payload` → `diting-log-core` →
Kotlin `DnsLogWriter` 写入 `diting_server_logs_v2.dns_log`。`EngineLogCallbacks` 以 `all` 模式挂载，
`LogRetention` 按 `queryLog.retentionDays` 清理；服务器模式不写 HTTP 流量表。

统计与查询日志由 Flutter 直接读 `dns_log`，字段和普通模式的日志页一致，可按域名、客户端、类型、
状态、rcode 与时间范围筛选。缓存命中来自内核返回的 `HIT` / `STALE` / `SHARED` / `MISS`。

## 规则订阅

订阅定义保存在 `ServerConfig.filter.lists`，迁移后写入 `diting_server_rules_v2.subscription`，
复用普通/简洁模式的订阅仓库、下载器、镜像模板与自动更新逻辑：

- `group` 映射到 `subscription_group`；
- `kind` 为 `domain` 或 `hosts`；
- `sourceType` 为 `remote` 或 `local`；
- `mirrorTemplate` / `mirrorFallback` 原样保留；
- 规则正文由订阅更新重新导入到同一张 `block_rule` 表，内核通过 `EngineRuleLoader` 装载
  `RuleDataset.SERVER` 快照。

## 界面

服务器模式完全并入普通 Shell，不再有独立的 `/server` 导航壳，也不再保留服务器专属页面：

- `/` → 服务器首页（`ServerHomePage`），其余页面直接复用普通模式实现：`/hub` 功能中心、
  `/logs` 日志仪表盘、`/settings` 设置、`/subscriptions` 订阅、`/rules/:kind` 规则等。
- 功能中心的「服务器设置」模块（`/server/settings`）集中承载监听、启动保活与运行信息；
  该模块只在服务器模式出现，其余模式不展示。
- 底部 Dock 隐藏“流量”入口。
- 上游、缓存、Bootstrap、阻断响应、日志保留等配置入口复用普通模式页面；服务器首页的
  快捷入口也改为跳转这些普通页面。

## 升级迁移

`migrateLegacyServerData` 在启动时、且当前工作模式为服务器模式时运行一次：

1. 读取旧 `files/server/config.json`，不存在则读取旧 `files/server/server.db` 的
   `meta.server_config`。
2. 转成新的 `ServerConfig` JSON 写入 `diting_server_prefs/server_config_json`。
3. 把 `filter.lists` 写入 `diting_server_rules_v2` 的订阅表（保留分组、镜像与启用状态）。
4. 迁移成功后删除旧 `server.db`、`config.json`、`server.log`、`control.sock` 以及旧的
   `querylog/`、`rules/` 目录；旧查询日志按约定丢弃。
5. 写入 `server_legacy_migrated=1`，之后不再扫描。

规则正文不迁移（旧桌面格式已不再支持），订阅会在下次更新或自动更新时重新下载导入。

## 启动与保活

启动偏好保存在原生 `server_mode_prefs`：

- 开机自启动：`auto_start`。设备重启或应用更新后，若当前工作模式仍为 `server`、已同意用户协议
  且开关开启，`BootAutoStartReceiver` 启动前台服务。
- 异常退出自动重启：`auto_restart`，默认开启。监控每秒检查 `Engine.isRunning()`，按
  1.5s / 3s / 6s / 12s / 24s 退避重启，最多 5 次；期间状态为 `restarting`。
- 这两个开关通过 `launch_settings` / `set_launch_settings` 读写，不写入 `ServerConfig`。

服务启动顺序：创建前台通知 → 新建 `Engine` → 应用 DNS 配置 → 挂载日志、分辨率、Bootstrap 与缓存
镜像 → 装载服务器规则 → 视 Root 情况安装端口重定向 → `startStandalone(监听端口)` → 上报
`ServerProcessState.ready`。失败时保留错误并停止。

## 调试

```bash
adb shell run-as com.haoze.diting ls -l files/server
adb shell run-as com.haoze.diting ls -l databases | grep server
adb logcat -s ServerDnsService ServerPortRedirect DataPlaneControl
```

确认规则是否生效：`adb shell iptables -t nat -L PREROUTING -n -v`。停止服务后这些规则应自动消失。

## 首版边界

不包含 DHCP、入站 DoH/DoT、按客户端分组策略、访问控制与 Web 管理台。服务运行期间订阅自动更新
由 Flutter 侧的共享更新器负责；应用退到后台后前台服务继续监听，切换工作模式或手动停止会结束服务。
