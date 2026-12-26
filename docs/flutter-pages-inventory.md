# Flutter 负责绘制的页面清单

本文档汇总当前 Android 客户端中仍由 Flutter 构建并绘制的页面，排查范围包括 `android/app/lib/pages/`、`router.dart` 与 `routes/*.dart`。已迁移为 Kotlin + Jetpack Compose 原生 Activity 的页面不在统计范围内。

## 根分支与主入口页

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 应用流量 | `TrafficPage` | `/traffic`、`/standalone/traffic` | `pages/traffic/traffic_page.dart` |
| 网络工具箱 | `ToolsPage` | `/tools`、`/standalone/tools` | `pages/tools/tools_page.dart` |
| 服务器模式首页 | `ServerHomePage` | `/`（服务器模式下由 `HomeLauncherPage` 直接返回） | `pages/server/server_home_page.dart` |

普通模式首页、简洁模式首页、功能中心与日志仪表盘均已改为启动页 + 原生 Compose Activity。

## 外观设置

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 外观总览 | `ThemePage` | `/theme` | `pages/appearance/theme_page.dart` |
| 日夜模式 | `ThemeDayNightPage` | `/theme/day-night` | `pages/appearance/appearance_shared_pages.dart` |
| 主题配色 | `ThemeColorPage` | `/theme/color` | `pages/appearance/appearance_color_page.dart` |
| 首页透明度 | `ThemeHomeOpacityPage` | `/theme/home-opacity` | `pages/appearance/appearance_shared_pages.dart` |
| 底部导航栏 | `ThemeBottomBarPage` | `/theme/bottom-bar` | `pages/appearance/appearance_shared_pages.dart` |
| 首页文案 | `ThemeHomeSentencePage` | `/theme/home-sentence` | `pages/appearance/appearance_shared_pages.dart` |
| 通知样式 | `ThemeNotificationPage` | `/theme/notification` | `pages/appearance/settings_parity_pages.dart` |
| 背景与壁纸 | `ThemeBackgroundPage` | `/theme/background` | `pages/appearance/wallpaper_page.dart` |
| 反馈与动效 | `ThemeFeedbackMotionPage` | `/theme/feedback-motion` | `pages/appearance/feedback_motion_page.dart` |
| 启动器图标 | `LauncherIconPage` | `/theme/launcher-icon` | `pages/appearance/launcher_icon_page.dart` |
| 字体选择 | `FontFamilyPage` | `/font-family` | `pages/appearance/font_family_page.dart` |
| 字体大小 | `FontSizePage` | `/font-size` | `pages/appearance/font_size_page.dart` |

## 自动化与配置

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 自动化 | `AutomationPage` | `/automation` | `pages/automation/automation_page.dart` |
| 自动化编辑 | `AutomationEditPage` | `/automation/edit/:id` | `pages/automation/automation_edit_page.dart` |
| 网络档案 | `ProfilesPage` | `/automation/profiles` | `pages/automation/profiles_page.dart` |
| 时间表 | `TimetablePage` | `/automation/timetable` | `pages/automation/timetable_page.dart` |
| 按需连接 | `OnDemandConfigPage` | `/automation/on-demand` | `pages/config/on_demand_page.dart` |
| User-Agent 管理 | `UserAgentsConfigPage` | `/config/user-agents` | `pages/config/user_agents_page.dart` |

## 规则与订阅

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 规则列表（拦截/放行/重写） | `RulesPage` | `/rules/:kind` | `pages/rules/rules_page.dart` |
| 批量编辑 | `BatchEditorPage` | `/rules/batch` | `pages/rules/batch_editor_page.dart` |
| 规则控制 | `RuleControlPage` | `/hub/rules` | `pages/hub/rules/rule_control_page.dart` |
| 拦截响应 | `BlockResponsePage` | `/hub/rules/block-response` | `pages/hub/rules/rule_control_page.dart` |
| 规则检测 | `RuleTestPage` | `/hub/rules/test` | `pages/rules/rule_test_page.dart` |
| 临时暂停 | `BlockPausePage` | `/hub/rules/pause` | `pages/rules/block_pause_page.dart` |
| 订阅列表 | `SubscriptionsPage` | `/subscriptions` | `pages/subscriptions/subscriptions_page.dart` |
| 订阅新增/编辑 | `SubscriptionEditPage` | `/subscriptions/add`、`/subscriptions/edit/:id` | `pages/subscriptions/subscription_edit_page.dart` |
| 规则版本历史 | `SubscriptionVersionPage` | `/hub/rules/versions` | `pages/hub/subscription/subscription_version_page.dart` |
| 自动更新 | `AutoUpdateSettingsPage` | `/hub/rules/auto-update` | `pages/hub/subscription/subscription_tools_pages.dart` |
| 镜像源模板 | `MirrorTemplatesPage` | `/hub/rules/mirrors` | `pages/hub/subscription/mirror_templates_page.dart` |

## 功能中心下属页

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| AI 分析设置 | `AgentApiPage` | `/hub/agent` | `pages/hub/agent/agent_api_page.dart` |
| AI 服务商 | `AgentProvidersPage` | `/hub/agent/providers` | `pages/hub/agent/agent_providers_page.dart` |
| AI 参数 | `AgentParamsPage` | `/hub/agent/params` | `pages/hub/agent/agent_settings_pages.dart` |
| 引导解析（Bootstrap） | `BootstrapSettingsPage` | `/hub/bootstrap` | `pages/hub/config/bootstrap_settings_page.dart` |
| 健康评估 | `HealthPage` | `/health` | `pages/health/health_page.dart` |

## 首页图表明细页

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 运行状态明细 | `StatusDetailPage` | `/home/status` | `pages/home/dashboard/detail/status_detail_page.dart` |
| 网速明细 | `NetworkSpeedDetailPage` | `/home/speed` | `pages/home/dashboard/detail/network_speed_detail_page.dart` |
| 站点延迟明细 | `SiteLatencyDetailPage` | `/home/latency` | `pages/home/dashboard/detail/site_latency_detail_page.dart` |
| 站点延迟列表 | `SiteLatencySitesPage` | `/home/latency/sites` | `pages/home/dashboard/detail/site_latency_sites_page.dart` |
| 内存明细 | `MemoryDetailPage` | `/home/memory` | `pages/home/dashboard/detail/memory_detail_page.dart` |
| 内网 IP 明细 | `IntranetIpDetailPage` | `/home/intranet-ip` | `pages/home/dashboard/detail/intranet_ip_detail_page.dart` |

## 网络、可观测性与搜索

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| DNS64 | `Dns64Page` | `/network/dns64` | `pages/network/dns64_page.dart` |
| 网络档案 | `NetProfilePage` | `/network/profiles` | `pages/network/profiles/net_profile_page.dart` |
| 请求记录 | `RequestsPage` | `/requests` | `pages/observability/requests_page.dart` |
| 请求应用列表 | `RequestAppsPage` | `/requests/apps` | `pages/observability/requests_apps.dart` |
| 单应用请求 | `AppRequestsPage` | `/requests/apps/:packageName` | `pages/observability/requests_apps.dart` |
| 请求日志导出 | `RequestLogExportPage` | `/requests/export` | `pages/observability/request_export_page.dart` |
| 全局搜索 | `GlobalSearchPage` | `/search` | `pages/search/global_search_page.dart` |

## 服务器模式

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 服务器设置 | `ServerSettingsPage` | `/server/settings` | `pages/server/server_settings_page.dart` |
| 服务器首页 | `ServerHomePage` | `/`（服务器模式） | `pages/server/server_home_page.dart` |

## 网络工具箱子页

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| 测速 | `SpeedTestPage` | `/tools/speed-test` | `pages/tools/speed_test_page.dart` |
| Ping | `PingTestPage` | `/tools/ping` | `pages/tools/ping_test_page.dart` |
| DNS 查询 | `DnsLookupPage` | `/tools/dns-lookup` | `pages/tools/dns_lookup_page.dart` |
| Traceroute | `TraceroutePage` | `/tools/traceroute` | `pages/tools/traceroute_page.dart` |
| DNS 泄漏检测 | `DnsLeakPage` | `/tools/dns-leak` | `pages/tools/dns_leak_page.dart` |
| Captive Portal 检测 | `CaptivePortalPage` | `/tools/captive-portal` | `pages/tools/captive_portal_page.dart` |

## 系统与异常页

| 页面 | 类 | 路由 | 文件 |
|---|---|---|---|
| IP 质量检查 | `IpQualityPage` | `/ip-quality` | `pages/system/ip_quality_page.dart` |
| 未知路由错误页 | `UnknownRoutePage` | 路由错误回退 | `pages/system/unknown_route_page.dart` |

## Flutter 内部子页面与非路由界面

| 页面 | 类 | 进入方式 | 文件 |
|---|---|---|---|
| 流量总量 | `_TrafficTotalPage` | 流量页内 `BaseNavigator.push` | `pages/traffic/traffic_total_page.dart` |
| 流量全部记录 | `_TrafficAllPage` | 流量页内 `BaseNavigator.push` | `pages/traffic/traffic_all_page.dart` |
| 悬浮日志窗 | `FloatingLogPanel` 等 | 独立 Flutter 引擎 `runFloatingLog()` | `overlay/floating_log_main.dart`、`overlay/floating_log_panel.dart` |
| 首次启动协议弹窗 | `InitialAgreementGate`、`InitialAgreementDialog` | 启动时覆盖层 | `app/initial_agreement.dart` |
| 壁纸选择面板 | `WallpaperGallerySheet` | 背景页内弹窗 | `pages/appearance/wallpaper_gallery.dart` |
| AI 分析面板 | `AgentAnalysisSheet` | 底部弹窗 | `pages/hub/agent/agent_analysis_sheet.dart` |
| IP 质量面板 | `IpQualitySheet` | IP 质量页内弹窗 | `pages/system/ip_quality_page.dart` |

## 特别说明

1. **日志子页**：`LogsCachePage`、`LogsRacePage`、`LogsBootstrapPage`、`LogsSubscriptionStatsPage`、`HitRankingPage` 的 Flutter 文件仍存在，但已无路由或导入引用，实际由 Compose 的 `LogSubpageActivity` 绘制，因此不计入现存 Flutter 页面。
2. **已完全原生化的页面**：普通/简洁模式首页、功能中心、日志仪表盘、关于、其他设置、备份与迁移、应用规则、解析服务商、解析策略、DNS 缓存、服务显示、出站代理、HTTPS 检查、隐藏功能、连接限速、连接监控、隐私保护、运行模式、使用向导、语言设置、开发者选项、前后台行为、日志模式、数据清理、故障排查，均只保留 Flutter 侧的数据组装与启动，界面由 Kotlin + Compose 绘制。
3. `pages/forms/form_page.dart` 是公共表单组件，不属于独立页面。
