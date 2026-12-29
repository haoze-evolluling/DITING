# Android 数据库检查、快照与恢复

适用于普通、简洁、服务器模式的规则库/日志库及全局自动化库；数据库身份和 schema 版本遵循 `StorageContract`。

## 打开与错误策略

- Flutter 打开前执行原生 `preflight`，只接受 `ok`、`absent`、`restored`、`rebuilt`。
- `failed`、`unavailable` 不缓存为成功，不继续交给 sqflite 打开，可在条件恢复后重试。
- 只读、锁冲突、IO/空间不足、外来应用标识或未来 schema 均不是物理损坏证据，不能触发回退或删库。
- 原生连接使用保留文件的 corruption handler，损坏后清除检查缓存；初始化失败关闭连接。
- Flutter 先补齐缺失表，再执行版本迁移，最后补齐索引；唯一索引不得在重复数据迁移之前创建。
- 原生侧只修补当前版本的日志/自动化表与索引，旧版本数据迁移仍由 Flutter 完成。

## 一致性快照

存放在 `databases/database-backups/<数据库名>/`：

- `current.sqlite`：最近一次校验成功的快照。
- `previous.sqlite`：更新 current 前再次校验成功的上一份快照。
- `candidate.sqlite`：临时副本，不能作为恢复来源。

快照过程持有进程内互斥锁及跨进程文件锁，复制主库和 WAL 到独立副本，在副本上完成检查点，再转为 rollback journal 模式。复制期间不打开活动库连接：读/写连接关闭时 SQLite 会尝试 checkpoint 并 unlink WAL，而另一个进程可能仍在写这个 WAL。Android 35 之前没有 deferred 事务接口，`BEGIN` 一律按 EXCLUSIVE 执行，因此改为在复制前后比较主库文件长度与 mtime，被并发 checkpoint 改写时重试，最多三次。源库与 WAL 都未变化的快照会记录一份 `source.stamp` 并跳过重复复制。进程启动时的自动快照（`backupIfDue`）在最近 24 小时内已有快照时跳过，避免每次启动都全量复制；显式备份（`backup`）仍按源文件变化立即刷新。验证完整性、应用标识和版本后才替换 current：先把校验通过的 current 移动到 previous（不再复制），再把新快照移动到 current；current 与 previous 总大小超过 2GB 时删除 previous。不使用 Android 旧 SQLite 不支持的 `VACUUM INTO`，也不以“文件大小未变”判断内容未变。

规则库快照在 JSON 兜底/预设初始化完成后创建；日志库与全局库在成功打开、修补后创建。备份失败不影响有效数据库的正常使用。快照只覆盖最近成功备份时的数据，并非逐事务实时备份。

## 损坏恢复

1. 检查 SQLite 文件头、WAL 可读性及 `PRAGMA quick_check(1)`。WAL 头不完整或 magic 异常是并发写入中的正常瞬态，SQLite 会把它当作空 WAL；只有 WAL 完全不可读才视为 `unavailable`，不能据此恢复或删库。
2. 先检查是否有同 UID 的其他进程：有就直接返回 `unavailable`，不关闭本进程连接（close 可能删除对方仍在写的 WAL），等待退出/重启。没有其他进程时才关闭本进程缓存连接，再检查残留 fd；仍被占用则同样返回 `unavailable`，禁止强行替换活动 inode。
3. 把主库、WAL、SHM、journal 完整复制至 `databases/recovery/<数据库名>-<唯一标识>/`。
4. 固定先 current、再 previous 选择明确通过校验的快照；轮换复制会更新文件时间，不能按 mtime 排序。替换前清理活动 sidecar，原子替换主库，随后再校验。
5. 没有有效快照时才移走活动文件组，返回 `rebuilt`，由 Flutter 初始化 schema。
6. 替换/IO 失败返回 `failed`，尝试回滚完整文件组；隔离原件始终保留，不能因失败退化为静默空库。

`recovery/` 为故障现场，不自动清理。用户手动清理或导出前应确认已恢复所需数据。

## JSON 兜底范围

规则库仅在 `rebuilt` 时尝试应用私有目录中的自动 JSON 备份，按时间从新到旧：

- 仅导入规则、订阅、订阅分组与镜像模板。
- 不回退 DNS、代理、外观、系统或其他当前设置。
- 无数据库内容、格式/版本不支持、分组解析失败的候选不视为完整恢复。
- 数据库操作在一个事务内应用；失败回滚后才能尝试更旧备份。
- JSON 导入提交后，即使创建 SQLite 快照失败，也不继续合并更旧备份。
- JSON 中只保存用户规则和订阅配置，不包含完整的订阅下载规则；订阅内容需后续更新。
- 空库/JSON 重建后重新初始化预设白名单；SQLite 快照恢复不覆盖其已有预设数据。

提示沿用现有顶部横幅，区分备份恢复与无备份重建。

## 验证

Flutter：`database_recovery_test.dart`、`app_database_recovery_test.dart`、`rule_backup_restore_test.dart`、`database_schema_test.dart`、`backup_test.dart`，以及恢复提示测试。

原生：`DatabaseRecoveryStoreTest` 使用 Robolectric 的 Android SQLite API，覆盖文件组隔离、WAL 快照、同大小更新、快照时间戳倒置、旧快照回退、同 UID 其他进程保护（模拟进程列表）、身份/未来版本保护、日志/全局 schema 修补及非法库名。

清理回归：`data_cleanup_test.dart` 验证缺失日志表可跳过，但真实删除异常必须报告失败而非静默成功。

2026-12-06 本机验证：Flutter 全量 766 项通过、4 项跳过；Android 应用侧单元测试 23 项通过（含 10 项恢复测试）；静态分析无问题，相关 Dart 文件格式检查通过。

2026-12-07 模拟器验证（API 37 x86_64）：导入 3000 条订阅规则后计数为 3000；强杀进程再打开计数保持 3000，WAL 未被删除；手工把 `ruleCount` 置 0 后重启，启动修复恢复为 3000；快照 `current.sqlite` 通过 `quick_check` 且包含 3000 条来源记录。同轮 Flutter 全量 773 项通过、4 项跳过，Android 应用侧单元测试全量通过（含 13 项恢复测试）。

真实 Android 设备的多进程服务退出/恢复行为仍需设备级验证；单测与模拟器不能完全替代该验证。
