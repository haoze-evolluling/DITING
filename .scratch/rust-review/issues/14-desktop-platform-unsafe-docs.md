# 14: 桌面平台 unsafe 契约

**What to build:** 为 Windows/Linux 平台层的 unsafe 调用补充安全契约：适配器枚举、DNS 设置写入、特权提升、自启动等。每个调用点写明 OS API 的调用前提、指针有效性与缓冲区生命周期、失败时的清理责任。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 每个 `unsafe` 块都有 `// SAFETY:`，覆盖指针有效性与释放责任。
- [ ] 移除该区域 crate 级 `missing_safety_doc` allow（如有）。
- [ ] 桌面平台构建与测试通过，无行为变化。
