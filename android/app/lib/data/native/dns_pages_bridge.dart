library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 与原生「解析服务商 / 解析策略 / DNS 缓存 / 服务显示」四个 Activity 的桥：
/// Dart → 原生只负责 `open` 启动对应 Activity。
class DnsPagesBridge {
  DnsPagesBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(channelName);

  static const channelName = 'com.haoze.diting/dns_pages';

  final MethodChannel _channel;

  Future<void> open(String method, Map<String, Object?> payload) async {
    try {
      await _channel.invokeMethod<void>(method, payload);
    } on MissingPluginException {
      // 没有原生 Activity（如测试环境）时忽略。
    } on PlatformException {
      // 启动失败时保持当前页面不动。
    }
  }
}

final dnsPagesBridgeProvider = Provider<DnsPagesBridge>(
  (ref) => DnsPagesBridge(),
);

/// 原生侧构建服务商目录与隧道文档所需的预设快照。
Map<String, Object?> dnsPagesPresetPayload(AppL10n l10n) {
  final providers = [
    for (final provider in defaultDnsProviders(l10n))
      {
        'id': provider.id,
        'name': provider.name,
        'protocol': provider.protocol.storageValue,
        'url': provider.url,
        'host': provider.host,
        'port': provider.port,
      },
  ];
  final bootstrap = [
    for (final entry in defaultBootstrapEntries(l10n))
      {'id': entry.id, 'name': entry.name, 'ip': entry.ip},
  ];
  return <String, Object?>{
    'presetProviders': jsonEncode(providers),
    'presetBootstrap': jsonEncode(bootstrap),
  };
}
