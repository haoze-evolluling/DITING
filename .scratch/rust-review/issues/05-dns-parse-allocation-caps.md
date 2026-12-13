# 05: DNS 解析分配上限

**What to build:** DNS 报文解析的预分配与实际报文长度成比例。带伪造计数（全部 0xFFFF）的 12 字节报文在解析失败前不会触发与计数等量的 MB 级分配；合法的大报文仍能正常解析。问题、答案、权威、附加四个区段都适用。

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] 12 字节且计数全为 0xFFFF 的报文不会产生 MB 级预分配（用容量上限断言或分配计数测试验证）。
- [ ] questions/answers/authorities/additionals 四处预分配都按剩余字节数夹紧。
- [ ] 合法多问题、多记录报文的解析结果与现有行为一致。
- [ ] 现有 DNS wire 语料测试全部通过。
