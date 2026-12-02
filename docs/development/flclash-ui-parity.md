# FlClash 界面复刻对照

参考副本：`LearningObjects/FlClash-0.9.5`，设计系统来自其 `plugins/prism_ui`。
本文记录 Android 端（`android/app/lib/ui`）与参考项目的组件对照，以及本轮的补全项。

## 已复刻

| FlClash / prism_ui | DITING |
| --- | --- |
| BannerHost | `ui/banner.dart` |
| SnapSheet、PagedSheet、FormSheetRoute | `ui/snap_sheet.dart`、`ui/paged_sheet.dart`、`ui/form_sheet.dart` |
| SheetHeader、SideSheet、SheetNavigator | `ui/sheet_header.dart`、`ui/side_sheet.dart`、`ui/sheet_navigator.dart` |
| OpenContainer / 共享元素展开 | `ui/open_container.dart` |
| NavigationDock、FloatingNavigationBar、Sidebar | `ui/navigation_dock*.dart`、`ui/sidebar.dart` |
| Scaffold、搜索栏、标题菜单、批量操作 | `ui/scaffold*.dart` |
| Popup、ContextMenu、CaretPopup | `ui/popup*.dart`、`ui/context_menu.dart`、`ui/caret_popup.dart` |
| ListItem、CollapsibleSection、Sortable | `ui/list*.dart`、`ui/collapsible_section.dart`、`ui/sortable*.dart` |
| Slider、Switch、Checkbox、SegmentedControl | `ui/slider.dart`、`ui/switch.dart`、`ui/checkbox.dart`、`ui/segmented_control.dart` |
| Skeleton、ProportionBar、TabView、QR Code | `ui/skeleton.dart`、`ui/proportion_bar.dart`、`ui/tab_view.dart`、`ui/qr_code.dart` |
| LiquidGlass（标准 / ultra） | `ui/liquid_glass*.dart` |
| DragBack、PageTransition、DeferredPush | `ui/drag_back.dart`、`ui/page_transition.dart`、`ui/deferred_push.dart` |
| Focus / FocusRing / 远程焦点 | `ui/focus*.dart`、`ui/surface.dart` |

## 本轮补全（2026-12-02）

| 组件 | 说明 |
| --- | --- |
| `PressSurface` / `PressLook` | iOS 27 式按压表面：ink / tint / none 三种反馈、焦点环、悬停、最小点击区 |
| `CardSurface` / `RenderCardSurface` | 按压表面的渲染层，负责填充过渡、裁剪、点击与语义 |
| `PressSparkles` | Android 上的 Material InkSparkle 闪点，使用 `shaders/ink_sparkle.frag` |
| `PressRegion` | 轻量可按压区域，仅处理点击、悬停、焦点和键盘激活 |
| `CommonLinearProgress` | FlClash 的胶囊进度条，支持确定值与双线不确定态 |
| `ActivateBox` | 延迟到页面进入后再激活子树，避免提前响应 |
| `FloatingFootBar` / foot presence | 页面底部浮动胶囊：dock 样式或液态玻璃、阴影，随页面推入抬起并在缩放时留在原位 |
| `ListRow` / `ListTextScope` | iOS 27 式列表行布局与常规/紧凑两档文字；宽尾值优先占位，标题自动省略 |
| `BarItemPresence` / `BarItemGlyph` | 栏位 presence 的 item/held/title/foot 四种形态：推入时就地抬起、缩放时淡出、同槽位互换字形 |
| `EditMenuRoute` / `TextSelectionMenu` | iOS 27 式编辑菜单：选区旁胶囊标签，放不下时展开为卡片，随选区变化更新 |
| `CommonTooltip` / `CommonDivider` | 浮动提示与 14% onSurface 发丝分隔线；重命名以避开 `material_ui` 的同名导出 |

接入位置：

- `CommonCard` 由 `FilledButton` 改为 `PressSurface`，保留 Material 祖先、选中语义、
  高度/点击区与右方向键进入操作区。
- `DashboardCard` 由 `InkWell` 改为 `PressSurface`，仪表盘卡片使用统一按压反馈。
- `TonalChip` 由 `InkWell` 改为 `PressSurface`。
- 标题菜单由透明 `InkWell` 改为 `PressRegion`（无墨水，聚焦时才显示状态层）。
- 订阅批量更新与卡片内进度条改用 `CommonLinearProgress`。
- 应用选择页由列表内保存按钮改为 `FloatingFootBar`，底栏常驻显示已选数量与保存操作，并让列表滚动避开底栏。
- 分组 `ListItem` 的行布局改用 `ListRow`；列表标题、副标题、表头与行高统一读取 `ListTextScope`，IP 质量页的源列表使用紧凑档位。
- 底栏改用 `BarItemPresence.foot`，删除原先私有的 foot presence 副本；标题、返回键与栏按钮分别使用 `title`、`item` 形态，栏图标包在 `BarItemGlyph` 中以便互换。
- 浮动导航栏使用 `BarItemPresence.held`，页面缩放覆盖时收起内容只留玻璃；`LiquidGlassGroup` 支持共享分组，避免两页栏位叠加玻璃层级。
- 规则批量编辑页的文本框通过 `contextMenuBuilder` 使用 `TextSelectionMenu`，以 `EditMenuRoute` 取代系统选择工具栏；剪切、复制、粘贴、全选沿用系统本地化标签。
- 导航栏溢出标签与侧栏条目改用 `CommonTooltip`；侧栏边框、弹出菜单分隔线与列表行分隔线改用 `CommonDivider` 的配色。

## 尚未复刻

| 组件 | 原因 / 建议 |
| --- | --- |
| `NavigatorResizable` | 桌面窗口缩放专用，Android 客户端不需要 |
| Glyph 图标系统 | DITING 统一使用 Tabler Icons，不复刻 prism_ui 自带字形 |
| `ConnectedButton` | DITING 已有 `widgets/dashboard/dashboard_connected_buttons.dart` 等价实现 |
| `TableLayout` | FlClash 页面未使用，暂不移植 |
| `common_button`、`hct`、`theme_data` | DITING 依赖 `material_ui`、`material_color_utilities` 与自有主题，不重复实现 |

后续若继续补全，优先级建议为：其余页面级动效与组件细节（随具体页面需要再评估）。
