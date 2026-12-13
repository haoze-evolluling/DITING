# 参考项目 UI 更新对齐

来源：FlClash 0.9.6-pre.3 与其 `prism_ui` 底座（快照中的 `plugins/prism_ui` 为空；已对照公开仓库 `chen08209/prism_ui`，更新截至 2026-12-11）。

目标：把参考项目中用户可见的 UI 更新分阶段移植到 DITING 的 Material 适配 UI 层，并接入现有页面。

## 约束

- DITING 的 `lib/ui` 是 `prism_ui` 的 Material 适配分支，移植时沿用 `material_ui`、`AppCorner` 等现有命名，不整文件覆盖。
- 每个 ticket 是一条可独立验收的纵向切片；输入框迁移按 expand–contract 分成两批。
- 不改变现有页面的信息架构；颜色、间距、动效遵循 DITING 现有设计语言。

## Ticket 顺序

依赖关系见 `issues/` 中每个文件的 `Blocked by`。

## 暂不成票

- 折叠分组整组展开：组件已移植，但全项目没有页面使用，先等真实落点。
- `SizedSegmentedControl`：当前没有“详情 tabs”这类合适落点。
- `PopupMenuItem.detail`：请求页改用按钮组后，计数不再需要菜单 detail。
- `FadeThroughBox` / `Card.fill`：低优先，等有页面需要。
