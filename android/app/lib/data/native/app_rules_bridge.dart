library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「应用规则」Activity 的桥：
///
/// - Dart → 原生：`open` 启动 Activity；
/// - 原生 → Dart：`request` 复用 Flutter 侧既有的规则库读写与索引刷新实现。
class AppRulesBridge {
  AppRulesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/app_rules';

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

final appRulesBridgeProvider = Provider<AppRulesBridge>(
  (ref) => AppRulesBridge(),
);
