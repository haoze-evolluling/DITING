import 'package:diting_android/data/errors/ignore_error.dart';
import 'package:diting_android/data/server/server_client.dart';
import 'package:flutter/services.dart';

Future<void> requestServerRuleReload() async {
  try {
    await const MethodChannel(
      serverChannelName,
    ).invokeMethod<bool>('reload_rules');
  } on MissingPluginException {
    ignoreError();
  } on PlatformException {
    ignoreError();
  }
}
