import 'package:diting_android/data/server/server_models.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('服务器默认配置对齐普通模式且不预置订阅', () {
    final config = ServerConfig.defaults();

    expect(config.filter.lists, isEmpty);
    expect(config.upstream.mode, 'primary_backup');
    expect(config.upstream.providers.map((provider) => provider.protocol), [
      'PLAIN',
      'PLAIN',
    ]);
    expect(config.upstream.providers.map((provider) => provider.server), [
      '223.5.5.5:53',
      '119.29.29.29:53',
    ]);
    expect(config.upstream.bootstrap.map((entry) => entry.id), [
      'preset_volcengine',
      'preset_dnspod',
      'preset_alidns',
    ]);
  });

  test('服务器监听配置默认不接管本机 DNS 且阻止 DoT', () {
    const listen = ServerListenConfig();

    expect(listen.localTakeover, isFalse);
    expect(listen.blockDot, isTrue);
  });

  test('旧版监听配置缺少本机接管字段时保持兼容', () {
    final listen = ServerListenConfig.fromJson({
      'port': 1053,
      'bindAddress': '0.0.0.0',
      'root': false,
      'lan': true,
    });

    expect(listen.localTakeover, isFalse);
    expect(listen.blockDot, isTrue);
  });

  test('服务器监听配置可往返保存本机接管与 DoT 选项', () {
    const listen = ServerListenConfig(
      port: 53,
      root: true,
      localTakeover: true,
      blockDot: false,
    );

    final decoded = ServerListenConfig.fromJson(listen.toJson());

    expect(decoded.port, 53);
    expect(decoded.root, isTrue);
    expect(decoded.localTakeover, isTrue);
    expect(decoded.blockDot, isFalse);
  });
}
