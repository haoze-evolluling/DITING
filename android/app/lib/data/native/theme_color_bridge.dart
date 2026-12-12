library;

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const themeColorChannelName = 'com.haoze.diting/theme_color';

class ThemeColorBridge {
  ThemeColorBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(themeColorChannelName);

  final MethodChannel _channel;

  Future<int?> systemColor() async {
    try {
      return await _channel.invokeMethod<int>('systemColor');
    } catch (_) {
      return null;
    }
  }
}

final themeColorBridgeProvider = Provider<ThemeColorBridge>(
  (ref) => ThemeColorBridge(),
);
