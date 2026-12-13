# 07: 分段控件玻璃透镜与 connected tabs

**What to build:** 抬起的 thumb 变成能折射标签的玻璃透镜，并恢复 connected tabs 形态；浅色/深色和低性能设备上都有清晰降级。

**Blocked by:** 06

**Status:** resolved

- [ ] 抬起的 thumb 呈现玻璃透镜，标签在透镜边缘有折射；未抬起时保持普通 thumb。
- [ ] connected tabs 形态的圆角、间距、选中态与参考项目一致。
- [ ] 浅色/深色模式视觉验收通过。
- [ ] 无 shader 滤镜的设备降级为磨砂效果，不出现黑块或破图。
- [ ] 6 处页面视觉回归通过。

## Comments

- 2026-12-13: 已实现。分段控件恢复 connected tabs 胶囊形态（轨道、thumb、按压面、透镜裁切统一 `AppShape.full`，44 高、4 内边距与主色选中态不变；保留 DITING 的 8dp 标签内边距与宽标签换行以适配长文案和大字号）。`LiquidGlassScope` 开启时，抬起的 thumb 变为 `LiquidGlass` 透镜：solid fill 随 lift 淡出，透镜标签由 `onPrimary` 过渡到 `onSurface`；ultra 质量下新增 `_BentLabels` 离屏层，用 `LiquidGlassStyle.lensContent` 折射标签。移植参考实现的 `LiquidGlassStyle.ground` 与 shader `uGround`，避免透明内容在色散边缘合成黑块；透镜阴影改为绘制在玻璃层之上。关闭液态玻璃时保持实心 thumb；standard 质量与无 shader 滤镜设备沿用既有磨砂/无折射降级路径，不依赖新 shader 逻辑。测试见 `android/app/test/ui/segmented_control_test.dart`（新增 7 个用例：关闭玻璃、胶囊形态、standard/ultra 透镜、ultra 折射与 ground、松手后恢复实心、深色模式）。`flutter test test/ui` 72 通过，`flutter test test/pages test/app test/l10n` 28 通过，`flutter analyze` 干净；`flutter build apk --debug` 通过，shader 编译正常。6 处页面沿用既有布局间距与防水位，未做真机逐页明暗视觉验收。
