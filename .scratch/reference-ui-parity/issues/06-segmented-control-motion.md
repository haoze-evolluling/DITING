# 06: 分段控件按压与拖拽选中

**What to build:** 现有 6 处分段控件升级为 iOS 27 手感：按下 thumb 抬起，拖动跟手并产生恒定面积拉伸，松手选中手指下的分段；系统开启“减少动态效果”时直接落位。

**Blocked by:** 无（可立即开始）

**Status:** resolved

- [ ] 按下 thumb 抬起，拖动跟手并有恒定面积拉伸；松手选中指下分段。
- [ ] 切换分段时选中值在松手时更新，不再等位移动画结束。
- [ ] 减少动态效果开启时无弹簧动画，直接显示目标分段。
- [ ] 6 处现有页面逐一验证，无溢出、无裁切。
- [ ] 组件测试覆盖按下、拖动、松手、越界和减少动态效果。

## Comments

- 2026-12-13: 已实现。`SegmentedControl` 由 `AnimatedAlign` 改为 `Ticker` + 弹簧积分的物理状态机：按下 thumb 抬起，拖动跟手并按速度做恒定面积拉伸，松手按手指位置选中并立即回调 `onChanged`；越界拖动限制在首尾分段中心外 12 逻辑像素；`MediaQuery.disableAnimations` 开启时直接落位。新增 `segmented_control_boxes.dart` 的 `OutsideLens` 与透镜标签绘制，使 thumb 经过的标签以选中样式显示；分段改用 `PressSurface`（去除涟漪）并保留非选中分段的按压压暗、焦点环和 `selected` 语义。保留原有 44 高、4 内边距、宽标签换行与 `AppShape.standard` 视觉。测试见 `android/app/test/ui/segmented_control_test.dart`（12 个用例：等宽、抬起、拖动、松手回调、越界、回弹、非 thumb 起拖、按压压暗、减少动态效果、松手即更新、RTL、外溢范围、读屏语义）。`flutter test test/ui` 65 通过，`flutter test test/pages test/app test/l10n` 28 通过，`flutter analyze` 干净。6 处页面（流量、Provider、应用规则弹窗、排障、连接监控、订阅编辑）按布局间距静态核对，透镜上下外溢不超过 10 逻辑像素；未做真机逐页视觉验收。ticket 07 的玻璃透镜未包含在本提交中。
