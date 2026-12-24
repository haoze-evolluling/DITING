library;

import 'package:diting_android/state/system_providers.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「关于」Activity 的桥：
///
/// - Dart → 原生：`open` 启动 Activity，`updateState` 推送更新状态；
/// - 原生 → Dart：`checkUpdate` / `downloadUpdate` / `installUpdate` 复用 Flutter
///   侧既有的更新检查、下载与安装实现并回传最新状态。
class AboutBridge {
  AboutBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/about';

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

  Future<void> publishUpdateState(Map<String, Object?> state) async {
    try {
      await _channel.invokeMethod<void>('updateState', state);
    } on MissingPluginException {
      // 没有原生监听端时忽略。
    } on PlatformException {
      // 推送失败不影响 Flutter 侧状态。
    }
  }

  void listenUpdateRequests({
    required Future<Map<String, Object?>> Function() onCheckUpdate,
    required Future<Map<String, Object?>> Function() onDownloadUpdate,
    required Future<Map<String, Object?>> Function() onInstallUpdate,
  }) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      switch (call.method) {
        case 'checkUpdate':
          return onCheckUpdate();
        case 'downloadUpdate':
          return onDownloadUpdate();
        case 'installUpdate':
          return onInstallUpdate();
      }
      return null;
    });
    _handlerInstalled = true;
  }
}

Map<String, Object?> updateStatePayload(UpdateState state) => <String, Object?>{
  'stage': state.stage.name,
  'progress': state.progress,
  'infoVersion': state.info?.version,
  'currentVersion': state.currentVersion,
  'error': state.error,
  'apkPath': state.apkPath,
};

final aboutBridgeProvider = Provider<AboutBridge>((ref) => AboutBridge());
