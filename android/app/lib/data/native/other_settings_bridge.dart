library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const otherSettingsChannelName = 'com.haoze.diting/other_settings';

/// 与原生「其他设置」Activity 的桥：
///
/// - `open`：把界面快照交给原生并启动 Activity；
/// - `consumeInitialRoute` / `onRoute`：接收 Activity 子入口要求推入的 Flutter 路由。
class OtherSettingsBridge {
  OtherSettingsBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(otherSettingsChannelName);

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

  Future<String?> consumeInitialRoute() async {
    try {
      return await _channel.invokeMethod<String>('consumeInitialRoute');
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  void listen(void Function(String route) onRoute) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'onRoute') {
        final route = call.arguments;
        if (route is String && route.isNotEmpty) onRoute(route);
      }
      return null;
    });
    _handlerInstalled = true;
  }
}

final otherSettingsBridgeProvider = Provider<OtherSettingsBridge>(
  (ref) => OtherSettingsBridge(),
);
