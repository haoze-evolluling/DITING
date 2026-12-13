# 06: MITM 过滤器与限流器状态加固

**What to build:** MITM 过滤器的失败表与黑名单有明确容量上限和过期清理，任意唯一主机名的流量不能使其无限增长；相关锁在中毒后统一恢复而不是永久 panic；UID 白名单解析拒绝溢出的数字；限流器改用 entry API，去掉“刚插入所以必然存在”的 expect。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 失败表与黑名单在达到上限时按时间窗口/最旧条目策略淘汰；过期条目会被清理。
- [ ] 批量不同的唯一主机名失败后，两张表的条目数保持有界（测试覆盖）。
- [ ] MITM 过滤器与桌面加密 DNS 的锁访问使用中毒恢复，不再存在会永久 panic 的 `.unwrap()`。
- [ ] 超长/溢出数字不再被当作合法 UID 插入；限流器无 `expect("just inserted")` 类断言。
- [ ] 现有测试通过，新增容量上限与锁中毒测试。
