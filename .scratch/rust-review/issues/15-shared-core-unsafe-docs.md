# 15: 共享核心 unsafe 契约

**What to build:** 把 FFI 共享核心的指针入参、所有权转移与释放契约全部文档化：调用方必须满足的指针/长度/生命周期条件；`write_owned` 与 `free_owned` 必须成对且长度一致；`alloc_zeroed` 返回指针的释放方式；零长度与空指针的既定行为。提供 `# Safety` 文档而不是靠 crate 级 allow。

**Blocked by:** 12（Contract：删除裸句柄 helper 与 FFI 样板）

**Status:** ready-for-agent

- [ ] 每个 public unsafe fn 有 `# Safety` 文档；安全但转移所有权的分配函数说明释放契约。
- [ ] 共享 FFI 模块无 crate 级 `missing_safety_doc` allow。
- [ ] 文档与实现一致（空指针、零长度、长度匹配），并有对应测试。
- [ ] `cargo test` 通过。
