library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「语言设置」Activity 的桥。
class LanguageSettingsBridge {
  const LanguageSettingsBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/language_settings';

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

final languageSettingsBridgeProvider = Provider<LanguageSettingsBridge>(
  (ref) => const LanguageSettingsBridge(),
);
