library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「开发者选项」Activity 的桥：
///
/// - Dart → 原生：`open` 启动 Activity；
/// - 原生 → Dart：`perform` 复用 Flutter 侧既有的清理/压测实现并回传结果文案。
class DeveloperSettingsBridge {
  DeveloperSettingsBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/developer_settings';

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

  void listenActions(Future<String> Function(String action) onAction) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method != 'perform') return null;
      final args = call.arguments;
      final action = args is Map ? args['action'] as String? : null;
      if (action == null || action.isEmpty) return '';
      return onAction(action);
    });
    _handlerInstalled = true;
  }
}

final developerSettingsBridgeProvider = Provider<DeveloperSettingsBridge>(
  (ref) => DeveloperSettingsBridge(),
);
