library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「备份与迁移」Activity 的桥：
///
/// - Dart → 原生：`open` 启动 Activity，`updateState` 推送自动备份、历史与
///   WebDAV 状态；
/// - 原生 → Dart：`request` 复用 Flutter 侧既有的导出、导入、自动备份、
///   历史恢复与 WebDAV 实现，并回传界面文案与结果对话框数据。
class ConfigTransferBridge {
  ConfigTransferBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/config_transfer';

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

  Future<void> publishState(Map<String, Object?> state) async {
    try {
      await _channel.invokeMethod<void>('updateState', state);
    } on MissingPluginException {
      // 没有原生监听端时忽略。
    } on PlatformException {
      // 推送失败不影响 Flutter 侧状态。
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

final configTransferBridgeProvider = Provider<ConfigTransferBridge>(
  (ref) => ConfigTransferBridge(),
);
