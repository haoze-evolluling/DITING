# 11: 迁移桌面 FFI

**What to build:** 桌面侧 filter、rewrite、stamp 的 FFI 句柄统一走共享注册表，过期或伪造句柄安全失败；桌面调用方行为保持不变。

**Blocked by:** 08（迁移 log-core 到注册表）

**Status:** ready-for-agent

- [ ] 桌面 FFI 句柄通过注册表获取，不存在裸指针句柄解引用。
- [ ] 过期/伪造句柄返回空或错误，不崩溃。
- [ ] 桌面相关测试通过。
- [ ] 触及的 unsafe 有 SAFETY 说明；对应 crate 移除 crate 级 `missing_safety_doc` allow。
