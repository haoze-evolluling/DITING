library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「规则与订阅」独立 Activity 的桥：
///
/// - Dart → 原生：`open` 启动 Activity，`confirmLarge` 请求原生弹出大订阅确认框；
/// - 原生 → Dart：`request` 复用 Flutter 侧既有规则库、订阅与设置实现。
class RulesPagesBridge {
  RulesPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/rules_pages';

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

  Future<bool> confirmLarge(int byteLength) async {
    try {
      final result = await _channel.invokeMethod<bool>('confirmLarge', {
        'byteLength': byteLength,
      });
      return result ?? false;
    } on MissingPluginException {
      return false;
    } on PlatformException {
      return false;
    }
  }

  void listenRequests(
    Future<Map<String, Object?>> Function(
      String method,
      Map<String, Object?> args,
    )
    onRequest,
  ) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method != 'request') return null;
      final arguments = call.arguments;
      if (arguments is! Map) return null;
      final method = arguments['method'];
      if (method is! String || method.isEmpty) return null;
      final rawArgs = arguments['args'];
      final args = rawArgs is Map
          ? Map<String, Object?>.from(rawArgs)
          : const <String, Object?>{};
      return onRequest(method, args);
    });
    _handlerInstalled = true;
  }
}

final rulesPagesBridgeProvider = Provider<RulesPagesBridge>(
  (ref) => RulesPagesBridge(),
);
