# 02: 选区手柄与放大镜

**What to build:** 拖选任意可选文本时，显示 iOS 27 实测尺寸的放大镜和自绘选择手柄；选区底色随主题深浅变化，桌面端不出现放大镜。先在一个只读文本页面完成可演示的接入。

**Blocked by:** 无（可立即开始）

**Status:** resolved

- [ ] 触摸端手柄为 16.5dp 圆头、2dp 竖杆、主色填充并带投影；左右手柄朝向与锚点正确。
- [ ] 放大镜为 115×85，跟随手指时有弹簧跟随，出现/收回有动画；桌面端隐藏。
- [ ] 选区底色在浅色模式使用主色 0.2、深色模式使用主色 0.35 透明度。
- [ ] 至少一个只读文本页面完成接入，长按/拖选可演示。
- [ ] 组件测试覆盖手柄几何、放大镜显隐和选区颜色。

## Comments

- 2026-12-13: 已实现。新增 `text_selection_controls.dart`（16.5dp 圆头、2dp 竖杆、主色填充带投影、左右朝向与锚点）与 `selectable_text.dart`（`AppSelectableText` / `AppSelectionArea`）；`TextLoupe` 升级为 115×85、弹簧跟随与出现/收回动画，桌面端不提供；应用主题统一选区底色（浅色 0.2、深色 0.35）。演示接入排障日志内容页。测试见 `android/app/test/ui/text_selection_controls_test.dart`、`text_loupe_test.dart`、`selectable_text_test.dart`。未做真机截图验收。
