# 13: Android 引擎残余 unsafe 契约

**What to build:** 为引擎内部剩余的非句柄 unsafe 逐块补充安全契约：有界 MPMC 队列的槽位并发协议与 Send/Sync 依据、TUN 文件描述符的所有权与关闭语义、panic 日志回调的线程约束、JNI sink 的指针/生命周期前提。纯文档，不改变运行时行为。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 该区域每个 `unsafe` 块与 `unsafe impl` 都有 `// SAFETY:`，并写明具体不变量（槽位协议、fd 所有权、回调线程约束等）。
- [ ] 移除该区域 crate 级 `missing_safety_doc` allow（如有）。
- [ ] 本区域 `cargo clippy` 不再报告 missing_safety_doc。
- [ ] `cargo test` 通过，无行为变化。
