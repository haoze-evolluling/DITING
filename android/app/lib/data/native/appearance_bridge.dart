library;

import 'package:flutter/services.dart';

const appearanceChannelName = 'com.haoze.diting/appearance';

/// 与原生外观设置 Activity 的桥：Dart → 原生 `open`，原生 → Dart `snapshot`。
class AppearanceBridge {
  AppearanceBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(appearanceChannelName);

  final MethodChannel _channel;
  Future<Map<String, Object?>> Function()? _snapshotBuilder;

  Future<void> open(Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>('open', payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }

  void listenSnapshot(Future<Map<String, Object?>> Function() builder) {
    _snapshotBuilder = builder;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'snapshot') {
        final current = _snapshotBuilder;
        if (current == null) return <String, Object?>{};
        return current();
      }
      return null;
    });
  }
}
