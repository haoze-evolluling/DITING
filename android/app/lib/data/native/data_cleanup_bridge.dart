library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「数据清理」Activity 的桥：
/// - Dart → 原生：启动 Activity；
/// - 原生 → Dart：`runCleanup` 复用 Flutter 侧既有清理实现并回传结果文案。
class DataCleanupBridge {
  DataCleanupBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/data_cleanup';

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

  void listenRequests(
    Future<Map<String, Object?>> Function(String action) onRun,
  ) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method != 'runCleanup') return null;
      final args = call.arguments;
      final action = args is Map ? args['action'] as String? : null;
      if (action == null || action.isEmpty) return <String, Object?>{};
      return onRun(action);
    });
    _handlerInstalled = true;
  }
}

final dataCleanupBridgeProvider = Provider<DataCleanupBridge>(
  (ref) => DataCleanupBridge(),
);
