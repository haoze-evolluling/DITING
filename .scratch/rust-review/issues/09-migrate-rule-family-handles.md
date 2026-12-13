# 09: 迁移 rule 家族 FFI

**What to build:** 规则相关 crate 的对外句柄（规则流式解析、搜索、导入、存储、版本、订阅）全部改用共享句柄注册表；过期或伪造句柄安全失败，正常调用行为与错误返回保持不变。

**Blocked by:** 08（迁移 log-core 到注册表）

**Status:** ready-for-agent

- [ ] 规则家族所有对外句柄通过注册表获取，不存在把 jlong/u64 直接转成引用的路径。
- [ ] 过期/伪造句柄返回空或错误，不崩溃。
- [ ] 流式解析、搜索、导入、存储、版本、订阅的现有测试/语料通过。
- [ ] 触及的 unsafe 有 SAFETY 说明；对应 crate 移除 crate 级 `missing_safety_doc` allow。
