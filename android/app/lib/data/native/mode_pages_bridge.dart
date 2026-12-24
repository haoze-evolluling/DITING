library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「运行模式 / 使用向导」Activity 的桥：把界面快照交给原生并启动 Activity。
class ModePagesBridge {
  const ModePagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/mode_pages';

  final MethodChannel _channel;

  Future<void> openModeSelect(Map<String, Object?> payload) =>
      _open('openModeSelect', payload);

  Future<void> openModeOnboarding(Map<String, Object?> payload) =>
      _open('openModeOnboarding', payload);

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

final modePagesBridgeProvider = Provider<ModePagesBridge>(
  (ref) => const ModePagesBridge(),
);
