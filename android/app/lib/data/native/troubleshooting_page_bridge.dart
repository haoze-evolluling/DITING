library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「故障排查」Activity 的桥：
/// - Dart → 原生：启动 Activity 与子页面；
/// - 原生 → Dart：`exportReport` 复用 Flutter 侧诊断报告导出实现。
class TroubleshootingPageBridge {
  TroubleshootingPageBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/troubleshooting_page';

  final MethodChannel _channel;
  bool _handlerInstalled = false;

  Future<void> open(String method, Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>(method, payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }

  void listenRequests(
    Future<bool> Function(
      String? selectedCode,
      String description,
      bool includeEvents,
    ) onExportReport,
  ) {
    if (_handlerInstalled) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method != 'exportReport') return null;
      final args = call.arguments is Map ? call.arguments as Map : const {};
      return onExportReport(
        args['selectedCode'] as String?,
        args['description'] as String? ?? '',
        args['includeEvents'] as bool? ?? false,
      );
    });
    _handlerInstalled = true;
  }
}

final troubleshootingPageBridgeProvider = Provider<TroubleshootingPageBridge>(
  (ref) => TroubleshootingPageBridge(),
);
