# 10: 迁移其余 Android FFI

**What to build:** 其余 Android 核心 crate 的对外句柄统一走共享注册表，不再将 jlong 直接转成引用；无状态 FFI 调用保持原样。覆盖 agent、app-update、backup、captive、cleanup、dns-config、hit、ip-quality、leak、log-query、netprofile、outbound-proxy、recognition、schedule、vpn-config 等。

**Blocked by:** 08（迁移 log-core 到注册表）

**Status:** ready-for-agent

- [ ] 所有对外句柄通过注册表获取；过期/伪造句柄安全失败。
- [ ] 各 crate 现有测试通过；有句柄生命周期的 crate 补失效测试。
- [ ] 触及的 unsafe 有 SAFETY 说明；对应 crate 移除 crate 级 `missing_safety_doc` allow。
- [ ] 不再新增 `Box::into_raw` 形式的句柄泄漏点。
