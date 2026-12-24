library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「HTTPS 检查」Activity 的桥：把界面快照交给原生并启动 Activity。
class HttpsInspectionPageBridge {
  const HttpsInspectionPageBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/https_inspection_page';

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

final httpsInspectionPageBridgeProvider = Provider<HttpsInspectionPageBridge>(
  (ref) => const HttpsInspectionPageBridge(),
);
