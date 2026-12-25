library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const tabPagesChannelName = 'com.haoze.diting/tab_pages';

/// tab 页面在桥上的键名（与 Kotlin 侧 `TabPageKey` 一致）。
abstract final class TabPageKey {
  static const home = 'home';
  static const hub = 'hub';
  static const logs = 'logs';
}

/// 与原生「首页 / 功能中心 / 日志仪表盘」三个 tab Activity 的桥：
///
/// - Dart → 原生：`open` 启动对应 Activity（参数为界面快照）；
/// - 原生 → Dart：`snapshot` 拉取最新快照、`route` 推入 Flutter 路由、
///   `action` 复用 Flutter 侧既有实现（电源开关、卡片编辑等）。
class TabPagesBridge {
  TabPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(tabPagesChannelName);

  final MethodChannel _channel;
  bool _handlerInstalled = false;

  Future<void> open(Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>('open', payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }

  void listen({
    required Future<Map<String, Object?>> Function(String page) onSnapshot,
    required void Function(String route) onRoute,
    required Future<Map<String, Object?>> Function(
      String action,
      Map<String, Object?> args,
    )
    onAction,
  }) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      final args = call.arguments is Map
          ? Map<String, Object?>.from(call.arguments as Map)
          : <String, Object?>{};
      switch (call.method) {
        case 'snapshot':
          final page = args['page'] as String? ?? '';
          if (page.isEmpty) return <String, Object?>{};
          return onSnapshot(page);
        case 'route':
          final route = args['route'] as String? ?? '';
          if (route.isNotEmpty) onRoute(route);
          return null;
        case 'action':
          final action = args['action'] as String? ?? '';
          if (action.isEmpty) return <String, Object?>{};
          return onAction(action, args);
        default:
          return null;
      }
    });
    _handlerInstalled = true;
  }
}

final tabPagesBridgeProvider = Provider<TabPagesBridge>(
  (ref) => TabPagesBridge(),
);

/// 底部 dock 的界面快照（与 Flutter `DockShell` 的 `NavigationDock` 一致）。
Map<String, Object?> tabDockPayload(
  ProviderContainer container,
  AppL10n l10n,
  String selectedKey,
) {
  final destinations = container.read(bottomBarProvider);
  return <String, Object?>{
    'dock': [
      for (final destination in destinations)
        {
          'key': _dockKeyOf(destination),
          'label': destination.label(l10n),
          'glyph': destination.icon.codePoint,
          'filledGlyph': destination.filledIcon?.codePoint,
        },
    ],
    'selectedKey': selectedKey,
  };
}

String _dockKeyOf(BottomBarDestination destination) => switch (destination) {
  BottomBarDestination.home => TabPageKey.home,
  BottomBarDestination.featureHub => TabPageKey.hub,
  BottomBarDestination.logDashboard => TabPageKey.logs,
  BottomBarDestination.appTraffic => 'traffic',
  BottomBarDestination.networkTools => 'tools',
  BottomBarDestination.settings => 'settings',
};
