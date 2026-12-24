library;

import 'package:diting_android/data/native/outbound_proxy_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「出站代理」Activity 的桥：把界面快照交给原生并启动 Activity。
///
/// 与 [MethodChannelOutboundProxyStore] 复用同一个 MethodChannel，原生侧
/// [OutboundProxyBridge] 同时处理配置读写与 `open`。
class OutboundProxyPageBridge {
  const OutboundProxyPageBridge({MethodChannel? channel})
    : _channel =
          channel ?? const MethodChannel(MethodChannelOutboundProxyStore.channelName);

  final MethodChannel _channel;

  Future<void> open(Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>('open', payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }
}

final outboundProxyPageBridgeProvider = Provider<OutboundProxyPageBridge>(
  (ref) => const OutboundProxyPageBridge(),
);
