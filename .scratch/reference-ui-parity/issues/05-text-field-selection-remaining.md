# 05: 输入框统一选中菜单（其余页面迁移）

**What to build:** 设置、网络、系统等剩余页面的输入框完成迁移，应用内不再混用两套选中工具栏。

**Blocked by:** 04

**Status:** resolved

- [ ] 剩余输入框全部迁移，按页面类别抽验。
- [ ] 代码库中不再有直接依赖 Material 默认选中工具栏的输入框，或明确列出有意保留的例外。
- [ ] 全量测试与静态检查通过。

## Comments

- 2026-12-13: 已实现。剩余 26 处输入框全部迁移到 `AppTextField` / `AppTextFormField`，覆盖外观、设置/路由、自动化配置、按需 SSID、User-Agent、Agent Provider、提示词、Bootstrap、HTTP 检查绕过、Provider、错误报告、网络配置、服务器地址/数值、工具输入与 WebDAV 等；URL、密钥、SSID、IP、端口等字段继续启用 `sensitive`。全库仅 `lib/ui/text_field.dart` 内部使用 Material 输入框，守卫测试已扩展至整个 `lib`，没有保留例外。`flutter test test/ui` 53 通过，`flutter test test/pages test/app test/l10n` 28 通过，`flutter analyze` 干净。未做真机逐页抽验。
