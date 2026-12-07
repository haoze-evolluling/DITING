library;

import 'package:flutter/services.dart';

const autoCleanupChannelName = 'com.haoze.diting/auto_cleanup';

class AutoCleanupBridge {
  AutoCleanupBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(autoCleanupChannelName);

  final MethodChannel _channel;

  Future<void> sync(String policies) async {
    try {
      await _channel.invokeMethod<void>('sync', {'json': policies});
    } on MissingPluginException {
      return;
    } on PlatformException {
      return;
    }
  }
}
