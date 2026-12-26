library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「应用流量 / 网络工具箱 / 服务器」页面（及其子页面）的桥：
///
/// - Dart → 原生：启动对应 Activity（携带界面快照）；
/// - 原生 → Dart：`snapshot` 拉取最新界面快照，`action` 复用 Flutter 侧既有实现。
class RootPagesBridge {
  RootPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/root_pages';

  final MethodChannel _channel;
  bool _handlerInstalled = false;

  Future<void> open(String method, Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>(method, payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }

  void listen({
    required Future<Map<String, Object?>> Function(
      String page,
      String screen,
    )
    onSnapshot,
    required Future<Map<String, Object?>> Function(
      String page,
      String screen,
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
          final screen = args['screen'] as String? ?? '';
          if (page.isEmpty || screen.isEmpty) return <String, Object?>{};
          return onSnapshot(page, screen);
        case 'action':
          final page = args['page'] as String? ?? '';
          final screen = args['screen'] as String? ?? '';
          final action = args['action'] as String? ?? '';
          if (page.isEmpty || screen.isEmpty || action.isEmpty) {
            return <String, Object?>{};
          }
          return onAction(page, screen, action, args);
        default:
          return <String, Object?>{};
      }
    });
    _handlerInstalled = true;
  }
}

final rootPagesBridgeProvider = Provider<RootPagesBridge>(
  (ref) => RootPagesBridge(),
);
