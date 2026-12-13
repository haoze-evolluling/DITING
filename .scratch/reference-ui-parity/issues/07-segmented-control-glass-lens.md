# 07: 分段控件玻璃透镜与 connected tabs

**What to build:** 抬起的 thumb 变成能折射标签的玻璃透镜，并恢复 connected tabs 形态；浅色/深色和低性能设备上都有清晰降级。

**Blocked by:** 06

**Status:** ready-for-agent

- [ ] 抬起的 thumb 呈现玻璃透镜，标签在透镜边缘有折射；未抬起时保持普通 thumb。
- [ ] connected tabs 形态的圆角、间距、选中态与参考项目一致。
- [ ] 浅色/深色模式视觉验收通过。
- [ ] 无 shader 滤镜的设备降级为磨砂效果，不出现黑块或破图。
- [ ] 6 处页面视觉回归通过。
