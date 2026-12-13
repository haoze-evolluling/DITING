# 12: Contract：删除裸句柄 helper 与 FFI 样板

**What to build:** 所有迁移批次完成后做收缩：删除旧的裸指针句柄辅助函数，以及各 crate 重复实现的缓冲区/输入样板，统一使用共享核心的一份实现；迁移过的 crate 不再屏蔽 `missing_safety_doc`。收缩后工作区里不应再存在把整数句柄直接转成指针的路径。

**Blocked by:** 08（迁移 log-core 到注册表）、09（迁移 rule 家族 FFI）、10（迁移其余 Android FFI）、11（迁移桌面 FFI）

**Status:** ready-for-agent

- [ ] 旧的 `with_handle`/`free_handle` 与重复的 `into_buffer`/`respond`/`input_at` 已删除，只保留共享核心一份。
- [ ] 工作区搜索不到“jlong/u64 直接转 *const T/*mut T”的句柄解引用。
- [ ] 迁移过的 crate 均无 `#![allow(clippy::missing_safety_doc)]`。
- [ ] `cargo clippy --workspace --all-targets --all-features -- -W clippy::pedantic` 不再报告 missing_safety_doc（允许有理由的模块级 allow）。
- [ ] `cargo test --workspace` 通过。
