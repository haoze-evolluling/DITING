# Android 错误码与诊断

## 编码规则

错误码采用 `XXNN` 四位格式：前两位是功能域，后两位是稳定原因序号，例如 `DN01`。
编码发布后不得复用或改变含义；严重级别、可重试性和处理建议作为元数据维护，不写入编码。

| 功能域 | 范围 | 未分类兜底 |
| --- | --- | --- |
| `DN` | DNS 上游、协议与解析 | `DN99` |
| `NW` | 网络、TLS、HTTP、代理 | `NW99` |
| `RU` | 规则解析、导入、索引与回滚 | `RU99` |
| `DB` | SQLite、本地读写、完整性 | `DB99` |
| `SY` | Android 权限、服务、系统桥接 | `SY99` |
| `CF` | 配置、备份、恢复、文件 | `CF99` |
| `AI` | 用户自行配置的 AI 接口 | `AI99` |
| `UP` | 更新检查、下载与安装 | `UP99` |
| `UI` | Flutter 界面和未捕获异常 | `UI99` |

`01–98` 是具体原因，`99` 保留为该功能域的未分类兜底。新增原因不能仅靠异常字符串猜测：
优先从明确的技术原因映射，无法识别时使用兜底码并保留诊断日志，后续再注册新原因。

## 代码契约

- `lib/data/errors/error_catalog.dart` 是错误码唯一真源，登记编码、功能域、内部原因、严重级别、重试属性、双语含义和排查建议。
- `AppErrorMapper` 将 Dart 异常、PlatformException 和明确技术原因映射到注册码。业务调用方必须提供正确的功能域。
- `AppException` 是业务层与 UI 的稳定异常对象，其 `toString()` 只含错误码，不暴露底层原因。
- `presentAppError` / `presentNativeError` 用于同步生成用户文案并记录异常；`showCaughtAppError` 用于 SnackBar。不要在 UI 中直接展示 `$error`、`error.toString()` 或 `PlatformException.message`。
- `AppErrorJournal` 保留进程内最近 100 条错误索引，并写入既有 RuntimeEvents。日志路径遵守多进程单写者约束，不新增 SharedPreferences 或数据库写入方。

```dart
try {
  await operation();
} on Object catch (error, stackTrace) {
  if (!mounted) return;
  showCaughtAppError(
    context,
    error,
    domain: 'RU',
    source: 'rule_import',
    stackTrace: stackTrace,
  );
}
```

用户主动输入的校验提示不是系统异常，可以继续展示明确、可操作的表单提示。诊断详情与日志页属于
用户主动进入的排障界面，不受普通业务提示的限制；分享前必须提示检查敏感信息。

## 原生通道

Kotlin `ChannelResults.error` 将原始异常原因写入 `RuntimeEventLog`，MethodChannel 只返回稳定技术
`code`，不返回原始 message。Dart 侧使用 `presentNativeError` 转为四位错误码。对原生通过成功响应
Map 返回 `error` 的历史契约，也必须在模型解析层转换，不能将 Map 中的原始原因直接传给 UI。

Rust 和 Kotlin 的错误应保持明确、稳定的内部原因标识。修改或新增标识时必须同步注册映射和测试；
禁止只凭英文 message 的长关键词匹配代替明确的跨层原因。HTTP 状态、域名、上游地址、路径、密钥和
原始异常正文只属于诊断信息，不能拼入用户错误提示。

## 查询与反馈

入口位于「功能中心 → 故障排查 → 错误码」，与运行事件、日志管理同处一页的分段标签中，支持编码/关键词查询、
模块筛选、错误详情和复制；也可从运行事件行直接进入对应错误码详情。
普通用户只能查询，错误码定义由开发者通过注册表维护。

「导出诊断报告」默认包含应用版本、生成时间、近期错误码索引和用户主动填写的问题描述；不包含原始
异常或运行日志。只有用户明确勾选后才附加近期运行事件。报告通过系统分享由用户选择保存或发送位置，
应用不会自动上传。

## 验证要求

- 运行 `flutter analyze --no-pub` 和 `flutter test --no-pub test/data/error_code_test.dart test/pages/error_codes_page_test.dart`。
- 新增或修改编码必须验证格式、唯一性、模块兜底、双语文案、技术原因映射和报告隐私边界。
- 修改 UI 后运行相关页面测试；修改通道后至少编译 Kotlin，并完成相应桥接与业务回归测试。
- 发布前搜索 `error.toString()`、`'$error'` 和 `error.message`，逐个判断其是否仍可能进入用户界面。
