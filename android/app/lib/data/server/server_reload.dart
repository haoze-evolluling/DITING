import 'package:diting_android/data/errors/ignore_error.dart';
import 'package:diting_android/data/server/server_client.dart';
import 'package:flutter/services.dart';

/// 规则库更新后让运行中的服务器内核重建规则快照。
///
/// 服务未运行、非 Android 平台或通道不可用时原生侧直接忽略，规则会在下次
/// 启动服务时生效，因此这里不返回结果也不抛错。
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
