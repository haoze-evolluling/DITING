library;

import 'package:flutter/services.dart';

const automationPagesChannelName = 'com.haoze.diting/automation_pages';

/// 与原生「自动化与配置」独立 Activity 的桥：
/// Dart → 原生 `open`；原生 → Dart `onDemandApply`（按需连接立即应用）。
class AutomationPagesBridge {
  AutomationPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(automationPagesChannelName);

  final MethodChannel _channel;
  Future<String> Function()? _onDemandApply;

  Future<void> open(Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>('open', payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }

  void listenOnDemandApply(Future<String> Function() apply) {
    _onDemandApply = apply;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'onDemandApply') {
        final current = _onDemandApply;
        if (current == null) return <String, Object?>{'outcome': ''};
        return <String, Object?>{'outcome': await current()};
      }
      return null;
    });
  }
}
