library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「日志模式 / 自动清理」Activity 的桥：
/// Dart → 原生只负责启动对应 Activity，页面状态由原生直接读写共享偏好。
class LogModeBridge {
  LogModeBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/log_mode';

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

final logModeBridgeProvider = Provider<LogModeBridge>((ref) => LogModeBridge());
