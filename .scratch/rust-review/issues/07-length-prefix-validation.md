# 07: 编码边界长度校验

**What to build:** 所有带长度前缀的编码路径在超限时显式返回错误，而不是用 `as` 回绕：FFI payload 的 u16 长度前缀、SOCKS5 用户名/密码（255 字节上限）、SVCB ALPN 协议名（255 字节上限）。调用方必须处理错误路径，不能静默写出损坏的帧。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 超过 65535 字节的 payload 编码返回错误，不再写出错误的长度字段。
- [ ] 超过 255 字节的 SOCKS5 凭据返回错误，不生成认证帧。
- [ ] SVCB ALPN 超限在 release 构建下也返回错误，不静默截断。
- [ ] 覆盖 255/256 与 65535/65536 边界的测试；现有测试通过。
