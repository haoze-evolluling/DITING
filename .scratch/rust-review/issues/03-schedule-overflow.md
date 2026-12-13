# 03: schedule-core 溢出防护

**What to build:** 调度核心对来自请求的 cron step、时间戳、间隔小时数做有界运算。超大 step 的 cron 表达式、i64 边界附近的 `nowMs`、以及极大的间隔值都会让求值安全返回错误或无结果，而不是 panic 或中止进程（panic 从 C ABI 展开会直接 abort）。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] cron step 与起始值相加溢出时不会 panic：debug 与 release 构建都验证（例如 `1-59/<i64::MAX>` 的 step）。
- [ ] 极端 `nowMs`（i64 边界附近）在前进/回退时间轴时不会溢出 panic。
- [ ] 间隔小时数极大时使用饱和运算，不产生负值、回绕或 panic。
- [ ] 新增回归测试覆盖以上输入；现有调度测试全部通过。
