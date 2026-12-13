# 02: rustfmt 基线

**What to build:** 对全工作区执行一次 rustfmt，使 `cargo fmt --check` 通过。该提交只包含格式化改动，不含逻辑变化，避免后续工单的 diff 混入无关空白。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 在工作区根目录执行 `cargo fmt --check`，退出码为 0。
- [ ] 本次 diff 仅包含格式化改动，没有逻辑或行为变化。
- [ ] `cargo test --workspace` 保持通过。
- [ ] 后续工单的改动不会因为本工单产生冲突（建议尽早合入）。
