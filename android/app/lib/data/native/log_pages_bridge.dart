library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「日志仪表盘」子页面（缓存表 / 竞速 / Bootstrap / 订阅拦截 / 命中排行）的桥。
/// Dart → 原生只负责启动对应页面，页面内容由原生向 Dart 拉取快照。
class LogPagesBridge {
  LogPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/log_pages';

  final MethodChannel _channel;

  Future<void> open(String method, Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>(method, payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }
}

final logPagesBridgeProvider = Provider<LogPagesBridge>(
  (ref) => LogPagesBridge(),
);
