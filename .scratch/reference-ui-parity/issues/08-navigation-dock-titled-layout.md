# 08: 导航栏按标题分配宽度

**What to build:** 底部导航栏按每个 tab 的标题宽度分配空间，五个 tab 在最窄/最宽手机上都不挤，点按边缘也能选中正确 tab。

**Blocked by:** 无（可立即开始）

**Status:** resolved

- [ ] cell 宽度由标题宽度决定，短标题不再被等距拉伸。
- [ ] 五个 tab 在窄屏收进一行，不重叠、不截断关键文字。
- [ ] 点按 tab 边缘按 cell 命中，不再按等距位置取整。
- [ ] 现有 dock 的透镜、发光、拖拽行为不回归。
- [ ] 组件测试覆盖标题宽度分配和边缘点按。

## Comments

- 2026-12-13: 已实现。导航栏布局改为参考实现的 `_DockLayout`：每个目的项占一个按标题宽度分配、可压缩但不下于图标宽度的 cell，cell 依次铺满栏内宽度；空间充足时透镜等宽停在 cell 中心，拥挤时 cell 按标题比例分配、相邻透镜重叠 8.25。移植 iOS 27 的四/五项间距常量与最宽手机 398 上限。标签测量按标签、样式、字号缩放、方向与 locale 缓存，并在系统字体变化时重测。按下、拖动、悬停按实际 cell 命中（`indexAt`），透镜、悬停高亮与 fling 使用 cell 中心与相邻间距，不再按等距位置取整。新增 `NavigationDock.restingLensesOf` 测试入口。测试见 `android/app/test/ui/navigation_dock_test.dart`（5 个用例：标题宽度分配、cell 边缘点按、窄屏五项单行不重叠、宽屏 398 上限、拖拽选中）。`flutter test test/ui` 77 通过，`flutter test test/pages test/app test/l10n` 28 通过，`flutter analyze` 干净。DITING 当前 `maxDockDestinations` 为 4，五项布局按参考实现保留；未做真机视觉验收。
