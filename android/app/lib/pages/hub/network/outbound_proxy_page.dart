library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/fonts/font_repository.dart';
import 'package:diting_android/data/native/outbound_proxy_page_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/appearance_extra_providers.dart';
import 'package:diting_android/state/font_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「出站代理」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 主页面与两个应用选择子页面都在该 Activity 内实现，界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/outboundproxy/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体、排除应用列表与本地化文案组装成界面快照并
/// 启动该 Activity；配置读写与校验由原生侧直接完成。
Map<String, Object?> outboundProxyPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final scheme = Theme.of(context).colorScheme;
  final media = MediaQuery.of(context);
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  final fontFamily = container.read(selectedFontFamilyProvider);
  final fonts = container.read(importedFontsProvider);
  final excluded = container.read(legacySettingsProvider).excludedPackages;
  return <String, Object?>{
    'title': l10n.hubOutboundProxy,
    'resetMenu': l10n.outboundResetMenu,
    'sectionProxy': l10n.outboundSectionProxy,
    'enable': l10n.outboundEnable,
    'app': l10n.outboundApp,
    'noApp': l10n.outboundNoApp,
    'scopeTitle': l10n.outboundScopeTitle,
    'scopeAll': l10n.outboundScopeAll,
    'scopeApps': l10n.outboundScopeApps,
    'targets': l10n.outboundTargets,
    'targetsTitle': l10n.outboundTargetsTitle,
    'targetsEmpty': l10n.appSelectionNoAppsYet,
    'targetsCount': l10n.appSelectionCount('{count}'),
    'proxyServerSection': l10n.outboundProxyServerSection,
    'protocol': l10n.obsProtocol,
    'hostLabel': l10n.outboundHostLabel,
    'hostHelper': l10n.outboundHostHelper,
    'port': l10n.commonPort,
    'username': l10n.outboundUsernameLabel,
    'password': l10n.outboundPasswordLabel,
    'save': l10n.commonSave,
    'resetTitle': l10n.outboundResetTitle,
    'resetBody': l10n.outboundResetBody,
    'cancel': l10n.uiCancel,
    'reset': l10n.uiReset,
    'saved': l10n.outboundSaved,
    'resetDone': l10n.outboundResetDone,
    'statusOff': l10n.outboundStatusOff,
    'statusConnecting': l10n.outboundStatusConnecting,
    'statusReady': l10n.outboundStatusReady,
    'statusFailed': l10n.outboundStatusFailed,
    'footerError': l10n.outboundFooterError,
    'footerReady': l10n.outboundFooterReady,
    'footerConnecting': l10n.outboundFooterConnecting,
    'errorHost': l10n.outboundProxyHostInvalid,
    'errorPort': l10n.outboundProxyPortRange,
    'errorAppRequired': l10n.outboundProxyAppRequired,
    'errorAppSelf': l10n.outboundProxySelfNotAllowed,
    'errorAppMissing': l10n.outboundProxyAppMissing,
    'errorCredentials': l10n.outboundProxyCredentialsTooLong,
    'errorTargets': l10n.outboundProxyTargetsRequired,
    'showPassword': ui.showPassword,
    'hidePassword': ui.hidePassword,
    'appsTitle': l10n.outboundAppsTitle,
    // 以占位数字取得含 {count} 的模板，由原生侧替换为实际数量。
    'appsCount': l10n.outboundAppsCount(123456789).replaceAll('123456789', '{count}'),
    'appsEmpty': l10n.outboundAppsEmpty,
    'noAppsAvailable': l10n.appSelectionNoAppsAvailable,
    'noMatch': l10n.appSelectionNoMatch,
    'filter': l10n.commonFilter,
    'sort': l10n.commonSort,
    'filterAll': l10n.appListFilterAll,
    'filterSystem': l10n.appListFilterSystem,
    'filterUser': l10n.appListFilterUser,
    'filterSelected': l10n.appListFilterSelected,
    'sortLabelAsc': l10n.appListSortLabelAsc,
    'sortLabelDesc': l10n.appListSortLabelDesc,
    'sortPackageAsc': l10n.appListSortPackageAsc,
    'sortPackageDesc': l10n.appListSortPackageDesc,
    'selectAll': l10n.commonSelectAll,
    'clear': l10n.commonClear,
    'invert': l10n.commonInvertSelection,
    'search': ui.search,
    'clearSearch': ui.clearSearch,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
    'pageColor': SurfaceLevel.page.colorOf(scheme).toARGB32(),
    'cardColor': SurfaceLevel.card.colorOf(scheme).toARGB32(),
    'blockColor': SurfaceLevel.block.colorOf(scheme).toARGB32(),
    'insetColor': SurfaceLevel.inset.colorOf(scheme).toARGB32(),
    'floatingColor': SurfaceLevel.floatingOf(scheme).colorOf(scheme).toARGB32(),
    'onSurface': scheme.onSurface.toARGB32(),
    'onSurfaceVariant': scheme.onSurfaceVariant.toARGB32(),
    'primary': scheme.primary.toARGB32(),
    'onPrimary': scheme.onPrimary.toARGB32(),
    'primaryContainer': scheme.primaryContainer.toARGB32(),
    'onPrimaryContainer': scheme.onPrimaryContainer.toARGB32(),
    'tertiary': scheme.tertiary.toARGB32(),
    'tertiaryContainer': scheme.tertiaryContainer.toARGB32(),
    'error': scheme.error.toARGB32(),
    'onError': scheme.onError.toARGB32(),
    'errorContainer': scheme.errorContainer.toARGB32(),
    'onErrorContainer': scheme.onErrorContainer.toARGB32(),
    'success': scheme.success.toARGB32(),
    'successContainer': scheme.successContainer.toARGB32(),
    'onSuccessContainer': scheme.onSuccessContainer.toARGB32(),
    'warning': scheme.warning.toARGB32(),
    'warningContainer': scheme.warningContainer.toARGB32(),
    'onWarningContainer': scheme.onWarningContainer.toARGB32(),
    'destructive': scheme.destructive.toARGB32(),
    'outline': scheme.outline.toARGB32(),
    'surface': scheme.surface.toARGB32(),
    'surfaceContainerHighest': scheme.surfaceContainerHighest.toARGB32(),
    'shadow': scheme.shadow.toARGB32(),
    'scrim': scheme.scrim.toARGB32(),
    'brightnessDark': scheme.brightness == Brightness.dark,
    'textScale': media.textScaler.scale(1),
    'topInset': media.padding.top,
    'listTopPadding': context.appBarInset,
    'bottomInset': DockInsetScope.of(context),
    'showBack': true,
    'fontFamily': fontFamily,
    'fontPath': fontPathOf(fonts, fontFamily),
    'excludedPackages': excluded.join('\n'),
  };
}

/// 启动「出站代理」Activity。
Future<void> openOutboundProxy(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(outboundProxyPageBridgeProvider)
      .open(outboundProxyPayload(context, container));
}
