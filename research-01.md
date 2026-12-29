# DITING 项目排查记录 · UI 设计一致性

> 排查范围：Android 客户端（Flutter UI / Dart 状态与数据层 / Kotlin 系统集成 / Rust 工作区）。
> 约束：当前阶段只读排查，不修改任何代码、配置和依赖；仅维护本排查文档。
> 基线：`flutter analyze --no-pub` 通过（No issues found，20.0s）；工作区初始 `git status` 干净。
> 说明：每条记录包含文件位置、问题描述、判断依据、影响、修复建议、修复可能波及的功能、验证状态。未实际运行验证的结论统一标记为“待验证”，并注明依据类型（静态代码核对 / 静态对比度计算等）。
> 本文件记录 UI 设计一致性问题（UI-01 ~ UI-25）；性能/内存问题见 [research-02.md](research-02.md)，已核查项与后续计划见 [research-03.md](research-03.md)。
> 核验（2026-12-29）：逐条静态核对源码，UI-01 ~ UI-25 的问题本身均成立；其中 UI-01、UI-04、UI-05、UI-06、UI-07、UI-08、UI-09、UI-11、UI-15、UI-16、UI-22 存在个别数据、引用或表述偏差，已在对应条目末尾以“核验标注”说明；UI-10 的待确认项已补充实际调用点。

## 一、UI 设计一致性问题

### UI-01 进度条存在两套实现，视觉与动画不一致

- **文件位置**
  - `android/app/lib/widgets/note_card.dart:5-25`（`ProgressLine`）
  - `android/app/lib/ui/linear_progress.dart:6-100`（`CommonLinearProgress`）
  - 使用 `ProgressLine`：`android/app/lib/pages/system/ip_quality_page.dart:227`、`android/app/lib/pages/server/server_home_insights.dart:77`、`android/app/lib/pages/about/about_page.dart:341`
  - 使用 `CommonLinearProgress`：`android/app/lib/pages/subscriptions/subscriptions_page.dart:229`、`android/app/lib/pages/subscriptions/subscriptions_groups_sheet.dart:76`、`android/app/lib/pages/subscriptions/subscriptions_cards.dart:96`
- **问题描述**：项目设计系统已提供 `CommonLinearProgress`（自定义 `CustomPainter`、双段胶囊动画、`AppRadius.full` 圆角、轨道色 `secondaryContainer`），但 `ProgressLine` 仍直接使用 Material `LinearProgressIndicator`，并额外用 `ClipRSuperellipse(AppRadius.standard)` 裁剪。两者在圆角、轨道色、动画节奏、语义实现上均不同。
- **判断依据**：静态代码对比。`ProgressLine` 的 `LinearProgressIndicator` 使用 Material 默认动画与默认高度；`CommonLinearProgress` 使用 1800ms 自定义两段式动画与 `AppRadius.full`。
- **影响**：同一类“进度线”在 IP 质量检测、服务器洞察、关于页与订阅更新页呈现不同外观与动效；后续统一调整进度条样式时需要改两处。
- **修复建议**：保留 `ProgressLine` 的构造签名（`value`、`minHeight`、`color`），内部改为委托 `CommonLinearProgress`（必要时给 `CommonLinearProgress` 增加 `color` 参数以兼容 `ProgressLine.color`），避免改动调用方。
- **修复可能波及的功能**：IP 质量检测加载态、服务器首页洞察进度、关于页检查更新进度、订阅更新进度条。
- **回归测试**：分别打开上述页面，确认加载/更新进度条颜色、圆角、动画正常；在“减少动画”系统设置下确认不出现持续动画；确认 `minHeight` 与布局高度无跳动。
- **验证状态**：待验证（静态代码核对，未截图/未运行）。
- **核验标注（2026-12-29）**：问题属实。表述更正：`ProgressLine` 实际把 `minHeight`（默认 6）传给 `LinearProgressIndicator`（`widgets/note_card.dart:16-18`），并非“Material 默认高度”（Material 默认 4）；`CommonLinearProgress` 仅在 `value == null` 时用 `ClipRSuperellipse(AppRadius.full)` 裁剪，确定进度时由 painter 直接绘制胶囊（`ui/linear_progress.dart:75-80`、`:146-150`）。

### UI-02 顶部加载条与下拉刷新指示器仍使用 Material 原生控件

- **文件位置**
  - `android/app/lib/ui/scaffold_app_bar.dart:151`（`CommonScaffold.isLoading` 使用 `const LinearProgressIndicator()`）
  - `android/app/lib/ui/sliver_refresh.dart:332`（`CommonCircleLoading`）与 `:340`（`CircularProgressIndicator`）
- **问题描述**：设计系统已有 `CommonLinearProgress` 与 `CommonCircleLoading`，但 `CommonScaffold` 的加载态仍使用 Material `LinearProgressIndicator`；`_RefreshIndicator` 在 `held` 状态使用 `CommonCircleLoading`，在 `pulling/armed` 状态却使用 Material `CircularProgressIndicator`，同一控件内出现两种加载视觉。
- **判断依据**：静态代码核对；`CommonLinearProgress` 已导出（`ui/ui.dart`）且被订阅页使用；`sliver_refresh.dart` 同一 `build` 分支中并存两种指示器。
- **影响**：页面加载条与下拉刷新进度环的线宽、颜色、动画与设计系统不一致；在自定义主题/纯黑模式下更明显。
- **修复建议**：`scaffold_app_bar.dart` 的 `LinearProgressIndicator` 替换为 `CommonLinearProgress(minHeight: 4)`（或按设计规范调整高度）；`sliver_refresh.dart` 的 `glyph == null` 分支在 `held` 时继续用 `CommonCircleLoading`，在 `pulling/armed` 时复用现有 `_PullRingPainter` 或 `CommonCircleLoading` 的进度形态，避免 Material 默认样式。
- **修复可能波及的功能**：所有使用 `CommonScaffold.isLoading` 的页面（订阅编辑、订阅列表、HTTP 检查域名范围、IP 质量、识别页等）；所有使用 `SliverRefresh` 的下拉刷新页面。
- **回归测试**：触发各页面 `isLoading` 状态，确认顶部进度条显示/隐藏正常；在列表页下拉刷新，确认拉动、释放、刷新中三种状态的指示器样式一致且动画流畅。
- **验证状态**：待验证（静态代码核对）。

### UI-03 订阅版本页加载态使用 Material 圆形进度指示器

- **文件位置**：`android/app/lib/pages/hub/subscription/subscription_version_page.dart:39`、`:297`、`:308`
- **问题描述**：页面三处加载态直接使用 `const Center(child: CircularProgressIndicator())`，未使用项目统一的 `CommonCircleLoading` / `PageLoading`。
- **判断依据**：同项目其他页面（如 `pages/observability/requests_page.dart:185`、`pages/logs/logs_cache_page.dart:67`、`pages/server/server_settings_page.dart:23`）均使用 `PageLoading` 或 `CommonCircleLoading`。
- **影响**：订阅版本页加载时出现 Material 默认进度环，与其余页面加载视觉不一致。
- **修复建议**：将三处替换为 `PageLoading(label: ...)` 或 `const Center(child: CommonCircleLoading())`；若需要文案，使用现有 l10n 键。
- **修复可能波及的功能**：规则版本历史页的初始加载、版本列表加载、版本对比/回滚后的加载态。
- **回归测试**：进入规则版本页，确认首次加载、切换订阅、回滚后加载态均显示统一加载组件；弱网/空数据下无闪烁。
- **验证状态**：待验证（静态代码核对）。

### UI-04 错误报告 Sheet 混用原生 Scaffold / FilledButton / CircularProgressIndicator

- **文件位置**：`android/app/lib/pages/hub/troubleshooting/error_report_sheet.dart:58-112`
- **问题描述**：该 Sheet 内部使用 `Scaffold(backgroundColor: Colors.transparent)` 包裹 `ListView(shrinkWrap: true)`，提交按钮使用 `FilledButton.icon`，忙碌态使用 `CircularProgressIndicator(strokeWidth: 2)`。项目其他 Sheet 通常使用 `FloatingHeaderBody` / `CommonDialog` / `TonalButton` / `CommonCircleLoading`。
- **判断依据**：静态代码核对；同目录 `troubleshooting_status_cards.dart` 等使用 `CommonDialog` 与 `CommonCircleLoading`；`ui/button.dart` 提供 `TonalButton`。
- **影响**：Sheet 内多一层 Material `Scaffold`（可能带来额外背景/安全区行为），按钮与加载指示器样式与设计系统不一致；`ListView(shrinkWrap: true)` 会一次性构建全部子项（当前子项较少，性能影响有限，但属于反模式）。
- **修复建议**：将 `Scaffold` 替换为透明 `Material` 或复用项目 Sheet 内容容器；按钮改为 `TonalButton`（保留 `onPressed: _busy ? null : _export` 与图标）；忙碌态改为 `CommonCircleLoading(size: 18)`；`ListView` 在高度有界时去掉 `shrinkWrap`，或改为 `SingleChildScrollView` + `Column`。
- **修复可能波及的功能**：故障排查页“导出错误报告”Sheet 的打开、输入描述、包含事件开关、导出中状态、键盘弹起时的底部留白。
- **回归测试**：打开错误报告 Sheet，确认背景透明、圆角/安全区正常；输入多行文本并弹起键盘，确认底部不被遮挡；点击导出，确认按钮禁用与加载指示器显示正常；导出完成后 Sheet 关闭并弹出提示。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。引用更正：`troubleshooting_status_cards.dart` 使用 `CommonDialog`（`:82`），但未使用 `CommonCircleLoading`；同目录的 `CommonCircleLoading` 位于 `troubleshooting_log_content_page.dart:97`。

### UI-05 两处时间选择使用 Material `showTimePicker`，与自定义弹窗风格不一致

- **文件位置**
  - `android/app/lib/pages/hub/subscription/subscription_tools_pages.dart:196-206`
  - `android/app/lib/pages/hub/storage/auto_cleanup_category_page.dart:194-204`
- **问题描述**：项目所有确认/输入弹窗均通过 `showFloatingDialog` + `CommonDialog` 实现，但这两处定时设置直接调用 Material `showTimePicker`。`withAppShapes` 仅配置了 `timePickerTheme` 的 `shape`，未统一其颜色、字体、按钮与玻璃/表面层级。
- **判断依据**：静态代码核对；`ui/dialog.dart:42` 提供 `showFloatingDialog`；`ui/shape.dart` 中 `timePickerTheme` 仅设置 `shape` 与 `hourMinuteShape`。
- **影响**：自动更新定时与自动清理定时的时间选择器在字体、配色、按钮样式、圆角细节上与项目其他弹窗不一致，深色/纯黑/壁纸背景下更明显。
- **修复建议**：方案 A（推荐）：基于 `CommonDialog` + 现有 `SegmentedControl`/滚轮实现统一风格的时间选择器；方案 B：保留 `showTimePicker`，但在 `buildAppTheme` 中补齐 `timePickerTheme` 的 `dialBackgroundColor`、`dialHandColor`、`entryModeIconColor`、`helpTextStyle`、`cancelButtonStyle`/`confirmButtonStyle` 等，使其与 `ColorScheme`/`AppTextRole` 对齐。两种方案均不改变保存的时间值语义。
- **修复可能波及的功能**：订阅自动更新的定时时间选择、自动清理分类的定时时间选择。
- **回归测试**：分别打开两处时间选择，确认 24 小时制、初始时间回显、取消不保存、确认后保存并触发调度；在浅色/深色/纯黑主题下检查对比度与圆角。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。表述更正：“所有确认/输入弹窗均通过 `showFloatingDialog` + `CommonDialog` 实现”有一处例外：`InitialAgreementDialog`（`app/initial_agreement.dart:50-55`、`:111`）是内联覆盖层中的 `CommonDialog`，未经过 `showFloatingDialog`；其余确认/输入弹窗均走 `showFloatingDialog`。

### UI-06 分割线颜色/透明度不统一

- **文件位置**
  - `android/app/lib/ui/divider.dart:5-29`（`CommonDivider`，颜色 `onSurface.withValues(alpha: 0.14)`）
  - `android/app/lib/pages/mode/mode_select_page.dart:247-251`（`Divider`，`onSurface.withValues(alpha: 0.08)`）
  - `android/app/lib/pages/observability/request_export_page.dart:340-345`（`Divider`，`outlineVariant`）
  - `android/app/lib/pages/hub/agent/agent_markdown_view.dart:104`、`:222`（`Divider`，`outlineVariant`）
  - `android/app/lib/pages/traffic/traffic_bars.dart:51`（`Divider(height: 1)`，走主题 `dividerTheme`，即 `onSurface alpha 0.14`）
  - 其它 `onSurface alpha 0.08` 分隔线/底色：`pages/home/dashboard/detail/dashboard_detail_chart.dart:48`、`pages/home/dashboard/detail/dashboard_detail_stats.dart:141`、`pages/home/dashboard/detail/site_latency_category_section.dart:79`、`pages/logs/logs_row_marks.dart:59`、`pages/server/server_home_parts.dart:61`、`pages/tools/speed_test_page.dart:288`、`pages/traffic/traffic_rows.dart:113`
- **问题描述**：项目中同时存在 `CommonDivider`、主题默认 `Divider`、`outlineVariant`、`onSurface alpha 0.08` 四种分割线样式；`CommonDivider` 仅在弹窗菜单与侧栏中使用，页面内大多直接使用 Material `Divider`；另有多个页面以 `onSurface.withValues(alpha: 0.08)` 手写 1px 分隔线/行底色，与主题 `dividerTheme`（0.14）不一致。
- **判断依据**：静态代码核对；`ui/surface.dart` 的 `withAppSurfaces` 将 `dividerTheme.color` 设为 `onSurface alpha 0.14`，与 `CommonDivider.colorOf` 一致，但页面中出现了 0.08 与 `outlineVariant` 两种偏离值。
- **影响**：不同页面分隔线深浅不一，在深色/纯黑主题下 `outlineVariant` 与 0.08 透明度差异更明显，削弱整体层次一致性。
- **修复建议**：统一以 `CommonDivider.colorOf(context)`（或主题 `dividerTheme.color`）为基准；`mode_select_page.dart` 改用 `CommonDivider` 或统一透明度；`request_export_page.dart` 与 `agent_markdown_view.dart` 若需更弱分隔，建议新增语义化 token（如 `AppDivider.subtle`）并在设计系统中集中定义，而不是页面内硬编码。
- **修复可能波及的功能**：模式选择页功能列表、请求导出页分区、AI 分析 Markdown 渲染、流量图表基线。
- **回归测试**：在浅色/深色/纯黑主题下检查上述页面分割线可见度与一致性；确认 Markdown 表格/代码块分隔线不消失、不抢眼。
- **验证状态**：待验证（静态代码核对）。
- **核验标注（2026-12-29）**：问题属实。补充更正：`CommonDivider.colorOf` 还被 `ui/list_row_separator.dart:20` 用于列表行分隔线，并非“仅在弹窗菜单与侧栏中使用”；`pages/server/server_home_parts.dart:61` 使用的是 `onSurfaceVariant.withValues(alpha: 0.08)`（图标容器底色），不是 `onSurface`。

### UI-07 AI 分析 Markdown 风险徽标颜色硬编码，深色模式对比度不足

- **文件位置**：`android/app/lib/data/agent/markdown/markdown_inline.dart:36-47`（`badgeColorOf`）
- **问题描述**：`badgeColorOf` 对“中风险/低风险/安全/正常放行”等文本返回硬编码颜色 `0xFFE65100`、`0xFFF57F17`、`0xFF2E7D32`、`0xFF1976D2`，未从 `ColorScheme` 派生；这些颜色会作为 Markdown 加粗文本/【】徽标的文字颜色直接绘制在页面表面色上（`agent_markdown_view.dart:107-160`）。
- **判断依据**：静态代码核对 + 对比度计算。以深色主题典型表面色 `#1A1A1A`（亮度约 0.010）估算：
  - `#2E7D32`（安全/健康良好/白名单）相对亮度约 0.158，对比度约 3.5:1；
  - `#1976D2`（正常放行）相对亮度约 0.174，对比度约 3.7:1；
  - `#E65100`（中风险）相对亮度约 0.181，对比度约 3.8:1；
  - 均低于 WCAG AA 普通文本 4.5:1 要求；`#F57F17`（低风险）约 6.3:1 达标。
- **影响**：深色/纯黑主题下风险等级文字偏暗、可读性下降；主题切换时这些颜色不随主题变化，与 `colors.error`/`colors.tertiary` 等主题色混用产生割裂感。
- **修复建议**：将风险徽标颜色纳入 `MarkdownColors`（由 `ColorScheme` 派生，例如使用 `colorScheme.error`、`colorScheme.tertiary`、以及设计系统已有的 `success`/`warning` 扩展色），或提供 `badgeColorOf(text, colors, brightness)` 按亮度选择浅/深两套色值；保持现有文本匹配规则与返回语义不变。
- **修复可能波及的功能**：AI 分析结果 Markdown 渲染、域名风险等级徽标、复制/选择文本样式。
- **回归测试**：在浅色、深色、纯黑主题下分别渲染包含“高危/中风险/低风险/安全/正常放行/旁路直连”的 AI 分析文本，检查颜色对比度与语义区分；确认加粗/斜体/代码/链接等其他 Markdown 样式不受影响。
- **验证状态**：待验证（静态代码核对 + 静态对比度估算，未在真机取色）。
- **核验标注（2026-12-29）**：问题部分属实，对比度数据有误。按文档采用的 `#1A1A1A`（相对亮度约 0.0103）复算：`#E65100`（中风险）相对亮度约 0.227，对比度约 4.59:1，已达到 WCAG AA 普通文本 4.5:1，并非 0.181 / 3.8:1；应用深色表面由动态取色生成（`ui/color.dart` 中 `surface` 取 tone 约 6，比 `#1A1A1A` 更暗），对比度只会更高。实际低于 4.5:1 的是 `#2E7D32`（约 3.39:1）和 `#1976D2`（约 3.78:1）；`#F57F17` 约 6.57:1。另：徽标着色实际发生在 `markdown_inline.dart:105-113`（加粗文本）与 `:154-162`（【】标签），`agent_markdown_view.dart:107-160` 主要是 `_Rich`/`_Heading` 组件定义（徽标着色不在此处）。问题本身（硬编码颜色不随主题变化、部分颜色深色下对比度不足）仍成立。

### UI-08 Agent 默认提示词硬编码中文，未接入本地化

- **文件位置**：`android/app/lib/pages/hub/agent/agent_settings_pages.dart:13-18`
- **问题描述**：默认 Agent 提示词以中文字符串常量硬编码在页面文件中，未通过 `AppL10n` 提供英文版本。
- **判断依据**：静态代码核对；同文件其余界面文案均使用 `context.l10n`，而这三段默认提示词为裸中文字符串。
- **影响**：应用切换到英文（或其它支持语言）时，Agent 设置页的默认提示词仍显示中文，属于界面文案一致性/本地化缺口。
- **修复建议**：将默认提示词移入 `app_zh.arb` / `app_en.arb`（或现有 l10n 批次文件）并生成访问器；保留现有中文文案作为 `zh` 值，避免改变默认行为；若提示词属于“模型输入”而非界面文案，至少提供本地化默认值并允许用户覆盖。
- **修复可能波及的功能**：Agent 设置页默认提示词展示、恢复默认提示词、AI 分析请求内容。
- **回归测试**：切换中/英文语言，进入 Agent 设置页确认默认提示词语言正确；点击恢复默认后内容与语言一致；发起一次 AI 分析确认请求体提示词未丢失。
- **验证状态**：待验证（静态代码核对；需确认这些常量是否直接展示在 UI 及是否已有英文默认值）。
- **核验标注（2026-12-29）**：问题属实，但表述需更正：`_templatePrompts`（`agent_settings_pages.dart:12-18`）是“模板提示词”，点击 `TonalChip` 后写入 `systemPrompt`（`:59-67`），并非默认提示词——`systemPrompt` 默认值为空（`state/hub_settings_providers.dart:193`），空值时界面提示“未设置（将使用各分析场景的内置提示词）”；页面也没有“恢复默认提示词”操作。常量确为裸中文，未接入 l10n。

### UI-09 `PopupSelectButton` 使用 `InkWell` 且最小高度仅 24，点击目标偏小

- **文件位置**：`android/app/lib/ui/select_field.dart:40-60`
- **问题描述**：`PopupSelectButton` 用 `InkWell` 包裹文本与箭头，`ConstrainedBox(minHeight: 24)`，无额外垂直 padding；设计系统其他可点击控件（`CommonCard`、`PressSurface`、`TonalButton`）普遍保证 48dp 点击目标并使用自定义按压反馈。
- **判断依据**：静态代码核对；`ui/card.dart:118-135` 中 `_minimumTapTarget = 48.0`；`ui/select_field.dart` 未设置 `MaterialTapTargetSize` 或最小 48 高度。
- **影响**：作为列表行 trailing 使用时实际可点击高度可能不足 48dp，不符合无障碍触控目标建议；Material 水波纹与项目自定义按压反馈不一致。
- **修复建议**：保留紧凑视觉，但用 `ConstrainedBox(minHeight: 48)` + 透明/内边距扩展命中区域，或改用 `PressRegion`/`PressSurface` 提供统一按压反馈；若列表行本身可点击，确保整行点击也能打开菜单。
- **修复可能波及的功能**：规则版本页订阅选择、所有使用 `PopupSelectButton` 的列表行。
- **回归测试**：在规则版本页点击选择器，确认弹出菜单、选择后回显正确；用无障碍检查/开发者选项“显示布局边界”确认点击区域不小于 48dp；确认列表行布局未因高度增加而溢出。
- **验证状态**：待验证（静态代码核对；实际渲染尺寸未测量）。
- **核验标注（2026-12-29）**：问题属实，但对照依据不准确：`TonalButton` 并不保证 48dp 点击目标——`TonalButtonSize` 为 bar 44 / section 36 / compact 32（`ui/button.dart:19-23`），且 `TonalButtonTheme` 设置 `tapTargetSize: MaterialTapTargetSize.shrinkWrap`（`ui/button.dart:268`、`:288`）；`PressSurface` 默认 `tapTarget: Size.zero`、`minimum: BoxConstraints()`（`ui/press_surface.dart:27-28`）。设计系统中只有 `CommonCard` 通过 `_tapTargetOf` 保证 48dp（`ui/card.dart:139-149`、`:203`）。`PopupSelectButton` 的 `InkWell` + `minHeight: 24` 属实。

### UI-10 `ListItem` 在无 `ItemPositionProvider` 时回退为 Material `ListTile`

- **文件位置**：`android/app/lib/ui/list_item.dart:169-183`
- **问题描述**：`ListItem._buildListTile` 在 `position == null` 时直接返回 Material `ListTile`，而分组列表内使用自定义 `DecorationListItem`。两者在最小高度、标题/副标题样式、水波纹、分隔线处理上不同。
- **判断依据**：静态代码核对；`ItemPositionProvider` 由 `generateSection`/`generateGroup` 提供，页面若直接使用 `ListItem` 且未包裹 provider 会走 `ListTile` 分支。
- **影响**：若存在未包裹 `ItemPositionProvider` 的调用点，同一列表行会出现 Material 默认样式（水波纹、高度、文字样式）与设计系统不一致。
- **修复建议**：先排查所有 `ListItem` 调用点是否都在 `generateSection`/`ItemPositionProvider` 内；对确实需要独立使用的场景，让 `position == null` 也走 `DecorationListItem`（使用 `ItemPosition.single` 或显式 `position` 默认值），而不是回退 Material `ListTile`。
- **修复可能波及的功能**：所有使用 `ListItem` 的页面（设置、规则、订阅、服务器设置等）。
- **回归测试**：抽查设置页、规则页、订阅页列表行，确认圆角分组、分隔线、点击反馈一致；确认独立 `ListItem`（如错误报告 Sheet 内 `ListItem.toggle`）布局正常。
- **验证状态**：待验证（静态代码核对；需确认是否存在 `position == null` 的实际调用点）。
- **核验补充（2026-12-29）**：问题属实；`position == null` 的实际调用点确实存在，例如 `pages/hub/troubleshooting/error_report_sheet.dart:93`、`pages/home/dashboard/cards/site_latency_sheet.dart:32-74`、`pages/home/dashboard/edit/dashboard_edit_sheet.dart:49`、`pages/hub/troubleshooting/troubleshooting_status_cards.dart:145`、`:155`、`:191`、`pages/observability/request_export_page.dart:213`、`:267`，这些位置会走 Material `ListTile` 分支。

### UI-11 Kotlin 系统通知与通知通道名称硬编码中文，未随应用语言本地化

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnModeNotification.kt:46-66`（`"运行中"`、`"停止"`、`"暂停1小时"`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/vpn/VpnModeProfile.kt:44-47`、`:68-71`（`channelName`、`channelDescription`、`modeTitle` 均为中文）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/watchdog/VpnWatchNotification.kt:42-53`（状态文案与 `"停止"`）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/log/RuntimeLogService.kt:211-214`、`:228-231`（通知标题/正文/操作/通道名与描述）
  - 对照：`android/app/android/app/src/main/kotlin/com/haoze/diting/server/ServerNotification.kt:12-65`、`tile/DitingTileService.kt:78-90` 已使用 `R.string.*`，且 `res/values/strings.xml` 与 `res/values-en/strings.xml` 均存在对应翻译。
- **问题描述**：应用支持中/英文本地化，但 VPN 普通/简洁模式通知、VPN 看门狗通知、运行日志抓取通知的标题、正文、操作按钮、通知通道名称与描述均直接写死中文；`VpnModeNotification` 的 `modeTitle` 直接拼入通知标题，`NotificationSettings.runningText` 的兜底值也是 `"运行中"`。英文界面下这些系统通知仍显示中文，且通道名称在系统通知设置中创建后不会随语言切换更新。
- **判断依据**：静态代码核对；`res/values/strings.xml` 与 `res/values-en/strings.xml` 仅包含 `quick_settings_tile_*` 与 `server_*` 字符串，没有 VPN/运行日志/看门狗通知字符串；`ServerNotification` 与 `DitingTileService` 已采用资源字符串，说明项目已有本地化约定。
- **影响**：英文（或其它语言）界面下，VPN 运行通知、暂停/停止按钮、看门狗提示、运行日志抓取通知仍为中文，与 Flutter 页面语言不一致；通知通道名称在系统设置中显示中文。
- **修复建议**：在 `res/values/strings.xml` 与 `res/values-en/strings.xml` 增加 VPN 普通/简洁模式标题、运行状态兜底、停止/暂停操作、看门狗三种状态、运行日志抓取通知与通道名称/描述等字符串；`VpnModeProfile` 改为保存字符串资源 id（或由 `Context.getString` 解析），`VpnModeNotification`/`VpnWatchNotification`/`RuntimeLogService` 使用 `context.getString(...)`；保留用户自定义运行文案（`NotificationSettings.runningText`）优先级，仅替换兜底值与固定按钮/通道文案。注意已创建的通知通道名称在 Android 上需通过删除重建或版本化通道 id 才能更新，需评估是否影响用户已设置的通知偏好。
- **修复可能波及的功能**：VPN 普通/简洁模式前台通知、暂停 1 小时/停止操作、VPN 看门狗通知、运行日志抓取前台通知与通道、通知设置页自定义文案、系统通知设置中的通道显示。
- **回归测试**：分别在中文/英文系统语言下启动普通模式、简洁模式、触发 VPN 看门狗、开启运行日志抓取，确认通知标题/正文/按钮/通道名称语言正确；设置自定义运行文案后确认仍优先显示自定义文案；确认暂停/停止按钮功能不变；切换语言后确认新创建的通知与通道显示正确。
- **验证状态**：待验证（静态代码核对，未在真机切换语言验证）。
- **核验标注（2026-12-29）**：问题属实。引用更正：`res/values/strings.xml` 与 `res/values-en/strings.xml` 除 `quick_settings_tile_*`、`server_*` 外，还包含 `app_name` 与 `widget_*` 字符串（仍无 VPN/看门狗/运行日志通知字符串）；`DitingTileService.kt` 的 `R.string.*` 实际位于 `:75-78`（`:78-90` 只覆盖了其中一部分）。

### UI-12 空状态/错误态操作按钮样式不统一

- **文件位置**
  - `android/app/lib/pages/rules/rules_page.dart:391`（`NullStatus.action` 使用 `FilledButton`）
  - `android/app/lib/pages/observability/requests_page.dart:206`（`FilledButton`）
  - `android/app/lib/pages/subscriptions/subscriptions_page.dart:271`（`FilledButton`）
  - `android/app/lib/pages/logs/log_dashboard_board.dart:34`、`pages/home/dashboard/dashboard_board.dart:104`（`FilledButton.tonal`）
  - `android/app/lib/pages/appearance/wallpaper_page.dart:221`（`FilledButton.tonalIcon`）
  - `android/app/lib/pages/hub/recognition/recognition_common.dart:228`、`:245`、`widgets/app_list_error_state.dart:82`（`TextButton`）
  - `android/app/lib/pages/observability/observability_common.dart:58`（`ObsFailure` 重试使用 `FilledButton`）
  - `android/app/lib/pages/rules/rule_test_page.dart:127`（直接使用 `FilledButton`）
  - 对照设计系统：`android/app/lib/ui/button.dart:111-150`（`TonalButton` 内部为 `FilledButton` + `TonalButtonTheme` + `ElasticPress`/玻璃/果冻动效），项目无 `CommonButton`。
- **问题描述**：空状态与错误态的操作按钮混用 Material 原生 `FilledButton`、`FilledButton.tonal`、`FilledButton.tonalIcon`、`TextButton`，未统一走设计系统按钮组件（`TonalButton` 或 `PrimaryButton` 等），导致主/次操作层级、圆角、按压动效、玻璃质感与主题色在不同页面表现不一致；同为“错误重试”，`ObsFailure` 用 `FilledButton`，`AppListErrorState` 用 `TextButton`。
- **判断依据**：静态代码核对；`ui/button.dart` 提供统一按钮组件与主题，上述调用点绕过设计系统直接使用 Material 按钮；`NullStatus.action` 仅接受 `Widget`，各页面自行传入不同按钮类型。
- **影响**：空状态/错误态按钮视觉与交互反馈不统一（圆角、按压动效、颜色层级、最小点击高度），与项目整体 UI 规范不一致；深色/主题切换下部分 Material 按钮颜色与设计 token 不一致。
- **修复建议**：梳理空状态/错误态按钮语义（主操作/次操作/文字链接），统一使用设计系统按钮组件（如主操作 `TonalButton`、次操作 `TonalButton` 的次级变体或设计系统提供的文字按钮）；若 `NullStatus` 需要统一，可在 `ui/null_status.dart` 增加 `actionLabel`/`onAction` 便捷参数或约定统一按钮类型；保留各页面原有回调与文案，不改变布局结构。
- **修复可能波及的功能**：规则页/请求页/订阅页/日志仪表盘/首页仪表盘/壁纸页/识别页/规则测试页的空状态与错误态操作按钮，以及 `AppListErrorState`、`ObsFailure` 的通用错误重试交互。
- **回归测试**：逐页触发空状态与错误态（无数据、加载失败），确认按钮可点击、回调行为不变；检查浅色/深色主题下按钮圆角、颜色、按压动效一致；确认按钮高度满足最小点击目标；确认 `NullStatus` 布局无溢出。
- **验证状态**：待验证（静态代码核对，未真机截图对比）。

### UI-13 仪表盘编辑列表“添加卡片”按钮使用 Material `OutlinedButton.icon`

- **文件位置**
  - `android/app/lib/widgets/dashboard/dashboard_edit_list.dart:79-86`（`OutlinedButton.icon`，`minimumSize: Size.fromHeight(48)`）
  - 调用方：`android/app/lib/pages/home/dashboard/dashboard_board.dart:124`、`android/app/lib/pages/logs/log_dashboard_board.dart:71`
  - 对照：全项目 `OutlinedButton` 仅此一处（其余为 `ui/surface.dart:189`、`ui/shape.dart:266` 的主题配置）。
- **问题描述**：仪表盘编辑列表底部的“添加卡片”按钮是全项目唯一直接使用 Material `OutlinedButton.icon` 的按钮，未使用设计系统按钮组件，边框、圆角、按压动效与主题色不统一。
- **判断依据**：静态代码核对；全项目搜索 `OutlinedButton` 仅命中该调用点与主题配置；设计系统 `ui/button.dart` 未提供 Outlined 变体。
- **影响**：首页仪表盘与日志仪表盘编辑态的“添加卡片”按钮与其它按钮视觉/交互不一致；主题切换时边框与文字颜色可能偏离设计 token。
- **修复建议**：在 `ui/button.dart` 增加设计系统风格的次级/描边按钮变体（或复用现有 `TonalButton` 的次级样式），替换 `dashboard_edit_list.dart` 中的 `OutlinedButton.icon`，保持 48 高度、图标+文案与点击回调不变。
- **修复可能波及的功能**：首页仪表盘编辑列表、日志仪表盘编辑列表的“添加卡片”入口。
- **回归测试**：进入两个仪表盘编辑态，确认“添加卡片”按钮可点击、弹出卡片选择、添加后列表刷新；检查浅色/深色主题下按钮样式与其它按钮一致；确认 48 高度与布局无溢出。
- **验证状态**：待验证（静态代码核对）。

### UI-14 IP 质量检测源详情硬编码中文

- **文件位置**
  - `android/app/lib/data/tools/ip_quality_checker.dart:199-219`（`'失败'`、`'超时'`、`detail: '无法连接'`、`detail: '响应不是合法 JSON'`）
  - `android/app/lib/pages/system/ip_quality_page.dart:403-404`（`_SourceRow` 直接显示 `source.detail`）
  - `rust/crates/android/diting-ip-quality-core/src/source.rs:58-64`（`failure` 状态 `"失败"`、`invalid_json` detail `"响应不是合法 JSON"`）
  - 对照：`ip_quality_page.dart:51-58` 状态标签已本地化，但 `detail` 未本地化。
- **问题描述**：`IpSourceResult.detail` 由 Dart 与 Rust 两侧直接写入中文（`'无法连接'`、`'响应不是合法 JSON'`），`_SourceRow` 原样显示；英文界面下源错误详情显示中文。内部状态/类型/等级字符串（`'命中'`、`'住宅'`、`'商业'`、`'优秀'` 等）虽经 `_statusOf`/`_typeOf`/`_levelOf` 映射为本地化标签，但作为数据契约硬编码中文，易与 Rust 侧不一致。
- **判断依据**：静态代码核对；`_SourceRow` 第 403-404 行直接 `Text(detail)`；Rust `invalid_json()` 返回中文 detail；Dart `_get` 的 `SocketException`/`FormatException` 分支返回中文 detail。
- **影响**：英文界面下 IP 质量检测源错误详情显示中文，与页面其余本地化文案不一致；内部状态字符串硬编码中文增加维护风险。
- **修复建议**：将 `detail` 改为错误码/枚举（如 `connectFailed`、`invalidJson`）由 UI 本地化，或由 Dart 侧根据错误类型生成 `l10n` 文案；Rust 侧返回稳定错误码而非中文文案；内部状态/类型/等级也建议改为稳定 token 并由 Dart 映射，保留现有展示逻辑。
- **修复可能波及的功能**：IP 质量检测页、源结果列表、检测失败提示、Rust `diting-ip-quality-core` 输出契约。
- **回归测试**：中文/英文界面下分别模拟超时、连接失败、非法 JSON、限流、IP 不一致，确认源状态与详情文案语言正确；正常命中时类型/等级/组织/ASN 显示不变；检测汇总逻辑不变。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。

### UI-15 全局搜索关键词硬编码中文，英文界面下英文关键词命中率低

- **文件位置**
  - `android/app/lib/data/search/global_search_route_keywords.dart:3-...`（`_routeKeywords` 834 个关键词中 724 个不含 ASCII 字母，全部为中文）
  - `android/app/lib/data/search/global_search_settings_ui.dart:12-530`（113 组 keywords 中 25 组仅中文，如 `fontSizePresets` 的 `['字号预设','快速预设','字号','字体大小']`、`backgroundEffectSection` 的 `['显示效果','背景','壁纸','效果']`）
  - `android/app/lib/data/search/global_search_index.dart:33-63`（`matchScore` 匹配 title/subtitle/keywords/group）
  - 对照：`global_search_data_pages.dart` 16 组、`global_search_pages.dart` 71 组 keywords 均含 ASCII 英文词。
- **问题描述**：全局搜索的 route keywords 与部分设置项 keywords 硬编码中文，未随语言本地化；英文界面下标题/副标题为英文，但同义词/别名仍是中文。例如英文界面搜索 "font size"：`fontSizePresets` 标题为 "Quick presets"、副标题为 "Text size"、keywords 仅中文、`/font-size` route keywords 仅中文，token "font" 无法命中；搜索 "transparency" 无法命中 `homeOpacityComponents`（标题 "Interactive components"、副标题 "Home opacity"、keywords 仅中文）。
- **判断依据**：静态代码核对；统计 `global_search_route_keywords.dart` 834 个关键词中 724 个不含 ASCII；`global_search_settings_ui.dart` 25 组 keywords 不含 ASCII；`matchScore` 对 token 逐项匹配 title/subtitle/keywords/group，无本地化关键词来源。
- **影响**：英文界面下大量英文同义词/别名搜索无结果，搜索体验与中文界面不一致；用户只能依赖精确标题词。
- **修复建议**：将 route/settings keywords 按语言提供（如 `Map<String, List<String>>` 按 locale 选择，或在 l10n 中提供关键词表）；至少为英文补充常用英文同义词（font size、wallpaper、transparency、battery optimization 等）；保留中文关键词作为补充，确保中英文搜索都能命中。
- **修复可能波及的功能**：全局搜索页、搜索结果排序/分组、各设置项与页面入口的可发现性。
- **回归测试**：中文界面搜索原有中文关键词结果不变；英文界面搜索 "font size"、"wallpaper"、"transparency"、"battery optimization" 等能命中对应设置项；搜索结果排序与跳转正确；切换语言后关键词随之切换。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。
- **核验标注（2026-12-29）**：问题属实，但示例与统计有误：
  - “搜索 `font size` 无法命中”不准确：`fontSizePresets` 设置项本身确实无法被 token `font` 命中，但同一路由 `/font-size` 在 `global_search_pages.dart:548-555` 还有一个页面条目（英文标题 `Text size`，keywords 含 `font size`、`text size`），搜索 `font size` 会命中该条目；`transparency` 示例属实（全部搜索关键词中均无 `transparency`）。
  - `global_search_settings_ui.dart` 的 keywords 实际分布在第 12-941 行（文件共 944 行），不是 `12-530`。
  - `global_search_data_pages.dart` 实际有 19 组 keywords（16 组 `const` 列表 + 3 组动态列表，见 `:109`、`:118`、`:127`），不是 16 组；均含 ASCII 英文词这一点属实。
  - 其余统计（route keywords 834 个、724 个不含 ASCII；settings_ui 113 组中 25 组仅中文；pages 71 组）核对一致。

### UI-16 请求日志筛选/导出状态与来源标签硬编码中文

- **文件位置**
  - `android/app/lib/data/db/http_request_repository.dart:7-38`（`RequestStatus` 的 `label`/`explanation`：'全部','通过','覆写','过滤','失败','旁路'；`RequestSource` 的 `label`：'全部','DNS','HTTPS'）
  - `android/app/lib/pages/observability/requests_page.dart:119-154`（筛选菜单与 filterLabel 使用 `source.label`/`status.label`）
  - `android/app/lib/pages/observability/request_export_page.dart:239-262`（导出范围 FilterPill 使用 `option.label`）
  - `android/app/lib/overlay/floating_log_panel.dart:488`（悬浮窗 footer 使用 `_source.label`）
  - 对照：`requests_detail.dart:4-17` 已使用 `l10n.obsPassedHttps` 等本地化文案。
- **问题描述**：请求日志的来源/状态枚举把中文标签直接存在枚举里，筛选菜单、筛选摘要、导出页 FilterPill、悬浮窗 footer 直接显示这些 label；英文界面下显示中文。`explanation` 字段目前未被引用，但同样是硬编码中文。
- **判断依据**：静态代码核对；上述调用点直接使用 `.label`；`requests_detail.dart` 已有本地化映射，说明项目已有对应 l10n 文案可复用。
- **影响**：英文界面下请求日志筛选与导出选项显示中文，与详情页本地化文案不一致；悬浮窗 footer 也显示中文来源标签。
- **修复建议**：将 `RequestStatus`/`RequestSource` 的 label/explanation 改为通过 `AppL10n` 映射（复用 `obsSource*`/`obsStatus*` 或新增 l10n key），枚举只保留稳定 token；更新 `requests_page.dart`、`request_export_page.dart`、`floating_log_panel.dart` 调用点；保留现有筛选逻辑与 token 存储格式。
- **修复可能波及的功能**：请求日志页筛选菜单/筛选摘要、请求导出页来源/状态选择、悬浮窗来源筛选 footer、请求详情状态文案。
- **回归测试**：中文/英文界面下打开请求日志筛选菜单与导出页，确认来源/状态标签语言正确；筛选结果与导出结果不变；悬浮窗 footer 显示正确；请求详情状态文案不变。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。
- **核验标注（2026-12-29）**：问题属实，调用点列表不完整：除所列位置外，`pages/observability/requests_rows.dart:76`、`:91`，`pages/observability/requests_detail.dart:84`、`:88`、`:139`，`overlay/floating_log_rows.dart:191`、`:235`、`:337` 也直接使用 `.label`；`requests_detail.dart:4-17` 的本地化仅覆盖 `requestHandlingOf` 的处理说明，详情页徽标与基本信息仍显示中文 `label`。

### UI-17 英文界面下多处拼接文案使用中文标点/中文连接词

- **文件位置**
  - `android/app/lib/data/subscriptions/subscription_url.dart:8-9`（`_placeholderList` 使用 `、` 与 `或`，被 `subsErrMirrorPlaceholder` 拼入本地化错误文案）
  - `android/app/lib/state/subscription_update_providers.dart:497-505`（`parts.join('，')`）
  - `android/app/lib/pages/system/developer_page.dart:172`（`touched.join('、')`）
  - `android/app/lib/data/cleanup/cleanup_models.dart:99-106`（`'（$detail）'`）
  - `android/app/lib/data/backup/backup_exporter.dart:160-166`（`'$title：...'`）
  - `android/app/lib/pages/hub/troubleshooting/troubleshooting_status_cards.dart:212-237`（`'（$cause）'`、`'（${parts.join(' · ')}）'`）
  - `android/app/lib/pages/hub/network/http_inspection_host_scope.dart:163-168`（`result.errors.join('；')`）
  - `android/app/lib/pages/home/dashboard/cards/site_latency_sheet.dart:64`（`'（${summary.received}/${summary.transmitted}）'`）
  - `android/app/lib/pages/hub/recognition/recognition_common.dart:253`（`'${widget.sectionTitle}（${visible.length}）'`）
  - `android/app/lib/pages/home/dashboard/cards/memory_card.dart:176-178`（`'（${...}%）'`）
  - `android/app/lib/pages/hub/feature_hub/feature_hub_grid.dart:110`（semantics label `'${card.title}，${card.description}'`）
  - `android/app/lib/overlay/floating_log_panel.dart:489`（`'“$_query”'`）
- **问题描述**：多处 UI 拼接文案直接写死中文标点（全角括号、中文逗号/顿号/分号/冒号、中文引号）或中文连接词“或”，在英文界面下与英文文案混排；其中 `subscription_url.dart` 的 `_placeholderList` 直接作为参数传入本地化错误文案，英文界面也会出现“、”和“或”。
- **判断依据**：静态代码核对；上述字符串均直接进入 `Text`/`l10n` 参数/semantics label；项目 l10n 已提供英文文案，但拼接分隔符未本地化。
- **影响**：英文界面文案标点不符合英文排版，视觉不一致；部分错误提示（如镜像模板占位符提示）中英混排明显。
- **修复建议**：将分隔符/括号/引号改为按 locale 选择（如 `l10n.listSeparator`、`l10n.enumSeparator`、`l10n.parenthesized(text)` 或直接使用英文半角标点）；`subscription_url.dart` 的占位符列表改为 l10n 文案或按 locale 拼接；保留中文界面现有标点风格。
- **修复可能波及的功能**：订阅镜像 URL 错误提示、订阅更新结果提示、开发者页清理结果、数据清理结果、备份导出跳过原因、故障排查状态卡、HTTP 检查主机范围错误、站点延迟/内存卡片、识别成员分组标题、功能网格语义标签、悬浮窗搜索 footer。
- **回归测试**：中文界面确认原有标点显示不变；英文界面检查上述页面/提示标点为英文半角且无中文连接词；确认文案完整、无布局溢出；语义标签读屏正常。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。

### UI-18 自动备份/备份导入错误文案未本地化（中文与英文硬编码混用）

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/platform/AutoBackupStore.kt:43-66`、`:83-105`、`:141-170`（`"另一个自动备份正在写入"`、`"无法创建自动备份目录"`、`"无法写入自动备份"`、`"自动备份会话已关闭"`、`"保存自动备份失败"`、`"无法读取自动备份列表"`、`"备份文件不存在"`、`"备份文件过大，无法恢复"`、`"无法读取自动备份"`）
  - `android/app/lib/data/native/auto_backup_bridge.dart:98`、`:147`、`:180`（`'native auto backup unavailable'`）、`:163`、`:198`、`:241`（直接透传 `map['error']`）
  - `android/app/lib/pages/hub/config/auto_backup_page.dart:174-175`（`showAppSnack(context, run.error!)`）
  - `android/app/lib/pages/hub/config/config_transfer_webdav.dart:232-235`（`_DavImportDialog` 直接显示 `result.fatalError!`）
  - `android/app/lib/data/backup/backup_importer.dart:139-143`（`'backup contains no recoverable database records'`）、`:209-228`（未知错误 `_ => kind` 直接显示英文 token）
  - `android/app/lib/pages/hub/troubleshooting/troubleshooting_status_cards.dart:207-210`（`'busy ${health.probeBusyTimeoutMs}ms'` 英文片段进入中文文案）
- **问题描述**：自动备份 Kotlin 侧返回的错误文案全部硬编码中文，Dart `AutoBackupBridge` 直接透传 `error` 字段，`AutoBackupPage`/`_DavImportDialog` 原样显示；英文界面下显示中文。插件不可用时 Dart 侧 fallback 为英文 `'native auto backup unavailable'`，中文界面显示英文。`BackupImporter` 在 `requireComplete` 且无 ops 时返回英文硬编码错误，未知错误 kind 直接显示英文 token；故障排查状态卡把英文 `busy` 拼入中文文案。
- **判断依据**：静态代码核对；`AutoBackupBridge.fromMap` 未调用 `presentNativeError`，直接取 `map['error']`；`AutoBackupPage` 与 `_DavImportDialog` 直接展示该字符串；`backup_importer.dart:140-142` 为英文常量；`troubleshooting_status_cards.dart:209` 为英文片段。
- **影响**：中英文界面下均可能出现语言不一致的错误提示；用户难以理解错误原因，降低本地化质量。
- **修复建议**：Kotlin 侧返回稳定错误码（如 `busy`、`mkdirFailed`、`writeFailed`、`sessionClosed`、`saveFailed`、`listFailed`、`notFound`、`tooLarge`、`readFailed`），Dart 侧通过 `AppL10n` 映射为本地化文案；`AutoBackupBridge` 的 fallback 与 `backup_importer.dart` 的英文常量改为 l10n 文案；未知错误 kind 使用通用本地化错误文案而不是直接显示 token；`busy ...ms` 改为本地化格式。保留原有错误语义与重试/提示流程。
- **修复可能波及的功能**：自动备份立即备份/恢复上次备份、WebDAV 恢复结果对话框、备份导入错误提示、故障排查数据库健康状态卡。
- **回归测试**：中文/英文界面下分别触发自动备份成功/失败/文件不存在/文件过大/会话关闭、备份导入空数据/未知错误、数据库健康异常，确认错误提示语言正确且语义不变；正常备份/恢复流程不变。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。

### UI-19 AI 分析标题提取与风险徽标解析仅匹配中文关键词

- **文件位置**
  - `android/app/lib/pages/logs/ai_insight_card.dart:99-113`（`_headlineOf` 仅跳过 `^【?(?:近期|总体|摘要|结论|分析)` 开头行）
  - `android/app/lib/data/agent/markdown/markdown_inline.dart:22-50`（`_inlineTokenRegex` 仅匹配中文 `【高危|高风险可疑|中风险|...】`；`badgeColorOf` 仅判断中文关键词）
  - `android/app/lib/pages/hub/agent/agent_settings_pages.dart:13-18`（默认提示词为中文，已记录为 UI-08）
- **问题描述**：AI 分析卡片标题提取只过滤中文标题词；英文 AI 输出时，`Conclusion`/`Analysis` 等英文标题（长度≥8）会被当作正文摘要显示在卡片上。Markdown 风险徽标解析只识别中文 `【...】` 标签与中文关键词，英文输出（如 `[High risk]`）不会获得徽标加粗/着色。
- **判断依据**：静态代码核对；`_headlineOf` 正则仅中文；`_inlineTokenRegex` 与 `badgeColorOf` 仅中文关键词；`agent_settings_pages.dart` 默认提示词为中文，但用户可自定义英文提示词或在英文界面使用英文输出。
- **影响**：英文 AI 输出时卡片摘要可能显示标题而非正文首句；风险徽标样式失效，与中文输出体验不一致。
- **修复建议**：`_headlineOf` 增加英文标题词过滤（Summary/Conclusion/Analysis/Overview 等）或改为跳过 Markdown 标题行（`#` 开头）与常见标题词；`markdown_inline.dart` 增加英文风险标签/关键词映射（High risk/Medium risk/Low risk/Safe/Allowlist/Block 等），保留中文匹配；默认提示词本地化可结合 UI-08 一并处理。
- **修复可能波及的功能**：日志仪表盘 AI 洞察卡片、AI 分析 Sheet 的 Markdown 渲染与风险徽标。
- **回归测试**：中文 AI 输出下卡片摘要与风险徽标与修复前一致；英文 AI 输出下卡片摘要取正文首句、风险徽标正确着色；Markdown 加粗/链接/代码等其它语法不受影响。
- **验证状态**：待验证（静态代码核对，未真机英文 AI 输出验证）。

### UI-20 网络配置解析失败原因硬编码中文并直接显示

- **文件位置**
  - `android/app/lib/state/net_profile_providers.dart:33-49`（catch 返回 `'reason': 'netprofile 内核不可用：$error'`）
  - `android/app/lib/pages/network/profiles/net_profile_page.dart:52-64`（`subtitle: Text('${answer['reason'] ?? ''}')` 直接显示）
- **问题描述**：网络配置解析 Provider 在 Rust 内核不可用时返回硬编码中文原因，页面直接显示 `reason`；英文界面下显示中文。
- **判断依据**：静态代码核对；`net_profile_providers.dart:46` 中文字符串；`net_profile_page.dart:63` 直接渲染 `answer['reason']`。
- **影响**：英文界面下网络配置页显示中文错误原因，与页面其余本地化文案不一致。
- **修复建议**：Provider 返回稳定错误码（如 `coreUnavailable`）或由页面根据错误状态生成 `l10n` 文案；保留原始 `$error` 作为技术详情（可折叠/日志），不直接作为主文案；保留解析成功时的 `reason` 显示逻辑。
- **修复可能波及的功能**：网络配置页（Network profiles）解析结果展示、Rust netprofile 内核不可用提示。
- **回归测试**：中文/英文界面下模拟 netprofile 内核不可用，确认提示语言正确；正常解析时显示匹配配置名称/原因不变；页面布局无溢出。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。

### UI-21 外观页操作按钮仍直接使用 Material `FilledButton` / `FilledButton.tonalIcon`

- **文件位置**
  - `android/app/lib/pages/appearance/wallpaper_gallery.dart:273-285`（删除所选壁纸按钮 `FilledButton.tonalIcon`，自定义 error 背景/前景色）
  - `android/app/lib/pages/appearance/appearance_color_page.dart:140-153`（`_DynamicColorButton` 禁用态色块 `FilledButton`）
  - `android/app/lib/pages/appearance/appearance_color_page.dart:414-424`（颜色预览/编辑按钮 `FilledButton`，背景为当前颜色）
  - 对照：`android/app/lib/ui/button.dart:111-150` `TonalButton` 为设计系统按钮；`appearance_color_page.dart:392-400` 弹窗操作使用 `TextButton`（CommonDialog 约定）。
- **问题描述**：外观页中壁纸删除、颜色预览/编辑等操作按钮直接使用 Material `FilledButton`/`FilledButton.tonalIcon` 并手写 `styleFrom`，未走设计系统 `TonalButton`（缺少 ElasticPress/玻璃/果冻动效与统一圆角/按压反馈）；`_DynamicColorButton` 作为禁用态色块可视为特殊展示，但同样未复用设计系统样式。
- **判断依据**：静态代码核对；上述调用点直接使用 Material 按钮；设计系统 `ui/button.dart` 提供 `TonalButton`/`TonalButtonGroup`，无 destructive/outlined 变体。
- **影响**：外观页操作按钮与其它页面按钮在按压动效、圆角、颜色层级上不一致；主题切换/玻璃模式下样式不统一。
- **修复建议**：为设计系统增加 destructive/tonal 变体或允许 `TonalButton` 接收自定义前景/背景色，替换壁纸删除与颜色预览按钮；`_DynamicColorButton` 可保留为色块展示或改用设计系统 chip/button；保留原有回调、禁用态与颜色语义。
- **修复可能波及的功能**：壁纸图库删除所选、主题色页动态色/颜色预览/编辑、外观页按钮视觉。
- **回归测试**：中文/英文界面下检查壁纸删除、颜色预览/编辑按钮可点击且行为不变；浅色/深色/玻璃主题下样式与其它 `TonalButton` 一致；禁用态颜色正确；布局无溢出。
- **验证状态**：待验证（静态代码核对）。

### UI-22 Kotlin 网络诊断/延迟探测返回的提示文案硬编码中文（或英文异常信息），英文界面直接显示

- **文件位置**
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/net/DnsLookupProbe.kt:21`、`:27`、`:29`、`:33`、`:37`、`:62`、`:67`、`:70`、`:88`、`:99`、`:125-135`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/net/DnsServerProbe.kt:22-26`、`:38-45`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/net/PingProbe.kt:17`、`:23`、`:80`、`:145`、`:147`、`:170`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/net/TraceProbe.kt:15`、`:19`、`:25`、`:33`、`:44`、`:56`、`:60`、`:65`
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/net/DnsLatencyTester.kt:72`、`:110`、`:126`（`"无响应"`、`"响应异常"` 及 `e.message` 英文异常）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/DataPlaneQueryService.kt:78`、`:80`（`dnsLookup` 返回的中文错误 JSON）
  - `android/app/android/app/src/main/kotlin/com/haoze/diting/dataplane/DataPlaneClient.kt:36`、`:55`、`:58`、`:76`、`:77`（`errorOrNull()` 中文错误）
  - Dart 直接展示点：`android/app/lib/pages/tools/dns_lookup_page.dart:212-215`、`lib/pages/tools/ping_test_page.dart:177`、`lib/pages/tools/traceroute_page.dart:166`、`lib/pages/tools/speed_test_page.dart:322-327`、`lib/pages/hub/provider/provider_editor.dart:194-197`
- **问题描述**：网络工具页直接展示 Kotlin 探测层返回的 `error`/`message` 字段：DNS 查询页显示 `DnsLookupProbe`/`DnsServerProbe`/`DataPlaneQueryService.dnsLookup`/`DataPlaneClient` 的中文错误（如“请输入要查询的域名”“自定义 DNS 服务器须为有效 IP 地址”“隧道未运行，无法经内核解析（可用系统解析）”“域名不存在（NXDOMAIN）”等）；Ping 页显示 `PingProbe` 的中文 `message`（“请输入 Ping 目标”“无法解析目标地址”“未收到任何回复”“系统 ICMP 受限，已用 TCP/Reachable 回退测量时延”等）；路由追踪页显示 `TraceProbe` 的中文 `message`（“到达目标，共 N 跳”“目标在第 N 跳不可达”“经 N 跳仍未到达目标”等）；DNS 延迟测试在测速页/服务商编辑页显示 `DnsLatencyTester` 的“无响应”“响应异常”以及 Java 网络异常 `e.message`（通常为英文如 `Connection refused`、`HTTP 403`）。英文界面下这些提示仍为中文或中英混杂。
- **判断依据**：静态代码核对；上述 Dart 页面直接渲染 `result.error`/`result.message`/`sample.message`，未经过 `presentNativeError`/`AppL10n` 映射；Kotlin 侧字符串均为硬编码字面量。
- **影响**：英文界面下网络工具页出现中文错误/提示或中英混杂，与页面其余本地化文案不一致；异常 `e.message` 直接暴露英文技术信息，降低可读性与一致性。
- **修复建议**：Kotlin 探测层返回稳定错误码/结构化结果（如 `errorCode` + 可选参数），Dart 侧通过 `AppL10n` 映射为本地化文案；或由 Dart 侧按结果状态（空域名、解析失败、超时、无记录、NXDOMAIN、回退测量等）生成文案，Kotlin 仅返回状态与数据；`DnsLatencyTester` 的异常消息映射为错误码而非直接透传 `e.message`。保留原有探测结果字段与页面展示逻辑。
- **修复可能波及的功能**：DNS 查询页、Ping 测试页、路由追踪页、测速页 DNS 延迟结果、服务商编辑页探测结果、隧道内 DNS 查询错误提示。
- **回归测试**：中/英文界面下分别触发空域名、非法自定义 DNS、解析失败、NXDOMAIN、SERVFAIL、超时、无回复、ICMP 受限回退、追踪到达/不可达、DNS 延迟失败等场景，确认提示语言正确且语义不变；正常查询/测试结果展示不变。
- **验证状态**：待验证（静态代码核对，未真机切换语言验证）。
- **核验标注（2026-12-29）**：问题属实。引用小误：`DnsLookupProbe.kt:70` 是 `translateEngineError(message)` 的调用点，中文文案实际在 `:125-135`。

### UI-23 自动化编辑页顶栏保存/删除按钮未使用 `CommonScaffold` 的 `confirmationAction`/`iconActions` 约定

- **文件位置**
  - `android/app/lib/pages/automation/automation_edit_page.dart:146-157`（`actions` 中直接放 `IconButton` 删除与 `TextButton` 保存）
  - 对照：`android/app/lib/pages/subscriptions/subscription_edit_page.dart:247-251`、`android/app/lib/pages/config/on_demand_ssid_form.dart:73-77`（使用 `confirmationAction: IconButtonData(glyph: TablerIcons.check, ...)`）
  - `android/app/lib/ui/scaffold_build.dart:232-254`（`actions` 不参与 `_foldBarActions` 折叠与 `isLoading` busy 指示；`confirmationAction` 才进入折叠/加载态处理）
- **问题描述**：`AutomationEditPage` 在 `CommonScaffold.actions` 中直接放置 `IconButton`（删除）与 `TextButton`（保存），而其它编辑页（订阅编辑、按需 SSID 表单）使用 `confirmationAction: IconButtonData` 渲染顶栏确认按钮。`actions` 中的自定义控件不参与 `_foldBarActions` 的图标折叠/溢出菜单逻辑，也不显示 `isLoading` 的 busy 指示；保存按钮为文字按钮，与其它编辑页的勾选图标按钮在位置、尺寸、按压反馈上不一致。
- **判断依据**：静态代码核对；`CommonScaffold` 提供 `confirmationAction`/`iconActions`/`primaryAction` 等结构化入口，`scaffold_build.dart:232-247` 将 `actions` 原样附加在折叠按钮之后；`automation_edit_page.dart` 未使用这些入口。
- **影响**：自动化编辑页顶栏按钮样式、位置与加载态反馈与其它编辑页不一致；窄屏/多操作时 `actions` 不参与折叠，可能挤压标题或溢出。
- **修复建议**：将保存改为 `confirmationAction: IconButtonData(glyph: TablerIcons.check, tooltip: ..., onPressed: _loaded ? _save : null)`，删除改为 `iconActions` 中的 `IconButtonData`（或 `menuItems`）；保留原有保存/删除逻辑与禁用态。
- **修复可能波及的功能**：自动化规则新建/编辑页顶栏保存、删除、加载态。
- **回归测试**：新建/编辑自动化规则时顶栏保存按钮可点击且保存成功；未加载完成时保存禁用；删除按钮正常弹出确认/删除；窄屏下顶栏不溢出；与订阅编辑页顶栏样式一致。
- **验证状态**：待验证（静态代码核对）。

### UI-24 自动化规则/配置与镜像模板删除缺少二次确认，与其它破坏性操作不一致

- **文件位置**
  - `android/app/lib/pages/automation/automation_edit_page.dart:135-138`（`_delete` 直接 `deleteRule` 后 `pop`）
  - `android/app/lib/pages/automation/profiles_page.dart:66-70`（`IconButton` 直接 `deleteProfile`）
  - `android/app/lib/pages/hub/subscription/mirror_templates_page.dart:76-87`（`IconButton` 直接 `remove(row.id)`）
  - 对照：`android/app/lib/widgets/confirm_dialog.dart:7`（`showDestructiveConfirm`）及使用点 `pages/appearance/font_family_page.dart:127`、`pages/config/user_agents_page.dart:29`、`pages/hub/rules/app_rules_page.dart:344`、`pages/appearance/wallpaper_gallery.dart:168`；`CommonDialog(destructive: true)` 使用点 `pages/subscriptions/subscriptions_page.dart:32`、`pages/hub/agent/agent_providers_page.dart:183`、`pages/hub/provider/provider_management_page.dart:73` 等
- **问题描述**：自动化规则删除、自动化配置删除、镜像模板删除均为单击即删除，没有二次确认；而应用内其它破坏性操作（删除订阅、删除 AI 服务商、删除字体、删除壁纸、清空日志、删除用户代理、删除应用规则等）统一使用 `showDestructiveConfirm` 或 `CommonDialog(destructive: true)` 确认。删除按钮图标也不统一（自动化规则/配置使用 `TablerIcons.minus`，镜像模板/字体/服务商使用 `TablerIcons.trash`）。
- **判断依据**：静态代码核对；上述三处 `onPressed` 直接调用删除方法，未经过确认弹窗；其余破坏性操作均先弹确认。
- **影响**：误触即永久删除自动化规则/配置或镜像模板，且无撤销入口；破坏性操作的确认习惯与图标语义不一致，降低用户预期一致性。
- **修复建议**：为三处删除接入 `showDestructiveConfirm`（或 `CommonDialog(destructive: true)`），确认后再执行删除；统一删除图标为 `TablerIcons.trash`（或统一 `minus` 并同步其它页面）；保留原有删除逻辑与列表刷新。
- **修复可能波及的功能**：自动化规则删除、自动化配置删除、镜像模板删除、确认弹窗交互。
- **回归测试**：点击删除弹出确认框，取消不删除、确认后删除并刷新列表；删除当前正在使用的配置/模板后相关页面状态正确；中/英文界面下确认框文案正确。
- **验证状态**：待验证（静态代码核对）。

### UI-25 多个页面顶栏操作仍使用 `actions: [IconButton]`，未走 `iconActions: [IconButtonData]` 约定

- **文件位置**
  - `android/app/lib/pages/network/profiles/net_profile_page.dart:25-31`（添加配置 `IconButton`）
  - `android/app/lib/pages/server/server_home_page.dart:101-107`（切换工作模式 `IconButton`）
  - `android/app/lib/pages/automation/timetable_page.dart:23-29`（添加定时规则 `IconButton`）
  - `android/app/lib/pages/automation/profiles_page.dart:24-30`（添加配置 `IconButton`）
  - `android/app/lib/pages/hub/feature_hub/feature_hub_page.dart:25-31`（搜索 `IconButton`）
  - `android/app/lib/pages/home/dashboard/detail/memory_detail_page.dart:78-84`（重新采样 `IconButton`）
  - `android/app/lib/pages/home/dashboard/detail/site_latency_sites_page.dart:23-29`（恢复默认 `IconButton`）
  - `android/app/lib/pages/home/dashboard/detail/intranet_ip_detail_page.dart:37-43`（刷新 `IconButton`）
  - `android/app/lib/pages/home/dashboard/detail/site_latency_detail_page.dart:83-94`（全部测速/自定义站点两个 `IconButton`）
  - 对照：约 18 个页面使用 `iconActions: [IconButtonData(...)]`（如 `pages/tools/tools_page.dart:60`、`pages/settings/settings_page.dart:19`、`pages/rules/rules_page.dart:290`、`pages/subscriptions/subscriptions_page.dart:167`、`pages/hub/agent/agent_providers_page.dart:24`、`pages/hub/provider/provider_management_page.dart:108` 等）
  - `android/app/lib/ui/scaffold_build.dart:232-291`（`actions` 仅包一层 `ElasticPress`，不进入 `_foldBarActions` 折叠与 `AppBarActionButton` 样式）
  - `android/app/lib/ui/scaffold_actions.dart:37-77`（`_foldBarActions` 只折叠 `primaryAction`/`iconActions`，`actions` 作为固定 widget 计数）、`:137-175`（`AppBarActionButton` 使用 `BarItemGlyph`、选中态样式与 `isLoading` 忙碌态）
  - 说明：`pages/automation/automation_edit_page.dart:146-157` 的保存/删除按钮已记录为 UI-23，本条覆盖其余 9 个页面。
- **问题描述**：上述 9 个页面的顶栏操作仍通过 `CommonScaffold.actions: [IconButton(...)]` 直接放置原始 `IconButton`，未使用 `iconActions: [IconButtonData(...)]` 约定。`actions` 中的控件只被 `ElasticPress` 包裹，缺少 `AppBarActionButton` 的 `BarItemGlyph` 图标动效、选中态样式（`isSelected` 时 primary 背景/onPrimary 前景）、`isLoading` 忙碌态（`CommonCircleLoading`）与溢出折叠（`_foldBarActions` 只折叠 `iconActions`，`actions` 作为固定 widget 计数，操作多时不会收进溢出菜单）；与使用 `iconActions` 的页面在顶栏按钮视觉、按压反馈、折叠行为上不一致。
- **判断依据**：静态代码核对；`ui/scaffold_build.dart:232-291`、`ui/scaffold_actions.dart:137-175`、`ui/scaffold_actions.dart:36-77`；上述 9 个页面 `actions: [IconButton(...)]`。
- **影响**：顶栏操作按钮样式/动效/折叠行为不统一，窄屏或操作较多时按钮不折叠可能挤压标题或溢出；忙碌态无法显示加载指示。
- **修复建议**：将上述 `actions: [IconButton(...)]` 改为 `iconActions: [IconButtonData(glyph: ..., tooltip: ..., onPressed: ...)]`（`site_latency_detail_page.dart` 两个按钮改为两个 `IconButtonData`），保留原有图标、tooltip、回调与禁用逻辑（如 `_anyProbing ? null : ...`、`_memory == null ? null : ...` 映射为 `onPressed: null`）；若某按钮需要自定义 widget 再保留 `actions`。
- **修复可能波及的功能**：网络配置页、服务器首页、自动化定时/配置页、功能中心搜索入口、内存详情页重新采样、站点延迟设置/详情页、内网 IP 详情页刷新。
- **回归测试**：逐页确认顶栏按钮图标、tooltip、点击回调与禁用态与修复前一致；窄屏/多按钮时确认折叠进溢出菜单且可点击；浅色/深色/玻璃主题下按钮样式与其它页面一致；忙碌/加载态显示正常。
- **验证状态**：待验证（静态代码核对，未真机截图对比）。
