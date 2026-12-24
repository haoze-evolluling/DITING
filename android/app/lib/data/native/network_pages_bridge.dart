library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「连接限速 / 隐私保护 / 连接监控」Activity 的桥：把界面快照交给原生并启动
/// 对应的独立 Activity。
class NetworkPagesBridge {
  const NetworkPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/network_pages';

  final MethodChannel _channel;

  Future<void> openRateLimit(Map<String, Object?> payload) =>
      _open('openRateLimit', payload);

  Future<void> openPrivacy(Map<String, Object?> payload) =>
      _open('openPrivacy', payload);

  Future<void> openConnectionMonitor(Map<String, Object?> payload) =>
      _open('openConnectionMonitor', payload);

  Future<void> _open(String method, Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>(method, payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }
}

final networkPagesBridgeProvider = Provider<NetworkPagesBridge>(
  (ref) => const NetworkPagesBridge(),
);
