# 04: 输入框统一选中菜单（共享组件 + 主要页面）

**What to build:** 规则批量编辑、表单、订阅编辑等主要输入场景统一使用自定义选中菜单、手柄和放大镜；密码/URL/密钥字段关闭自动纠错、输入建议和键盘学习。

**Blocked by:** 01、02

**Status:** resolved

- [ ] 共享输入组件默认接入自定义选中菜单、手柄和放大镜。
- [ ] 规则、表单、订阅编辑页的输入框全部完成验证。
- [ ] 密码/URL/密钥类字段关闭自动纠错、自动建议和键盘学习。
- [ ] 粘贴、撤销、键盘避让和提交行为不回归。
- [ ] 组件测试覆盖输入框使用自定义菜单和敏感字段的键盘配置。

## Comments

- 2026-12-13: 已实现。新增 `AppTextField` / `AppTextFormField`，默认接入自定义选中菜单、手柄与放大镜，并提供 `sensitive` 选项关闭自动纠错、输入建议、智能标点与键盘学习。`SearchField`、`SecretTextFormField`、`InputDialog`、`LabeledInputField`、`FormRowTextField` / `FormRowSecretTextField` 全部接入；规则（批量编辑、规则弹窗、应用规则存储、动态参数、暂停时长、规则测试）、表单行与订阅编辑（URL/名称、镜像模板、自动更新间隔）完成迁移。测试见 `android/app/test/ui/text_field_test.dart`（8 个用例，含目录守卫）。`flutter test test/ui` 53 通过，`flutter test test/pages test/app test/l10n` 28 通过，`flutter analyze` 干净。未做真机逐页抽验；设置、网络、系统等剩余页面留给 ticket 05。
