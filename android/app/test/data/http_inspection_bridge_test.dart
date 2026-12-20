import 'package:diting_android/data/native/ca_bridge.dart';
import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('HTTPS 检查域名范围设置', _hostScopeSettings);
  group('主机范围结果解析', _hostListResult);
  group('HTTPS 检查桥接通道', _methodChannelService);
}

void _hostScopeSettings() {
  LegacySettings settingsWith(Map<String, Object?> seed) => LegacySettings(
    MemoryLegacyPrefsStore({LegacySettings.uiContainer: seed}),
  );

  test('没有配置时返回空列表，不伪造默认规则', () {
    final settings = settingsWith(const {});
    expect(settings.httpsHostScopeRaw, '');
    expect(settings.httpsHostScopeRules, isEmpty);
  });

  test('写回普通容器的新键，用换行分隔并保留顺序', () {
    final store = MemoryLegacyPrefsStore();
    final settings = LegacySettings(store);

    settings.setHttpsHostScopeRules([
      '!bank.example',
      'example.com',
      '*.android.com:443',
      '<ip-address>',
    ]);

    expect(
      store.read(LegacySettings.uiContainer, 'https_host_scope'),
      '!bank.example\nexample.com\n*.android.com:443\n<ip-address>',
    );
    expect(settings.httpsHostScopeRules, [
      '!bank.example',
      'example.com',
      '*.android.com:443',
      '<ip-address>',
    ], reason: '排除项必须能排在更宽的包含项之前');
  });

  test('空白行与首尾空格被过滤，重复项只保留首次出现', () {
    final settings = settingsWith(const {});
    settings.setHttpsHostScopeRules([
      '',
      '  example.com  ',
      '   ',
      'other.example',
      'example.com',
      '\t',
    ]);

    expect(settings.httpsHostScopeRules, ['example.com', 'other.example']);
    expect(settings.httpsHostScopeRaw, 'example.com\nother.example');
  });

  test('写入空列表会清空键值，回到引擎默认行为', () {
    final store = MemoryLegacyPrefsStore({
      LegacySettings.uiContainer: {'https_host_scope': 'example.com'},
    });
    final settings = LegacySettings(store);

    settings.setHttpsHostScopeRules(const []);

    expect(settings.httpsHostScopeRaw, '');
    expect(settings.httpsHostScopeRules, isEmpty);
  });

  test('读取时容忍多余空行与 Windows 换行', () {
    final settings = settingsWith(const {
      'https_host_scope': 'a.example\r\n\r\n  b.example  \n',
    });

    expect(settings.httpsHostScopeRules, ['a.example', 'b.example']);
  });

  test('绕过规则与主机范围互不影响', () {
    final settings = settingsWith(const {});
    settings.setHttpsBypassRules({'bank.example'});
    settings.setHttpsHostScopeRules(['example.com']);

    expect(settings.httpsBypassRules, {'bank.example'});
    expect(settings.httpsHostScopeRules, ['example.com']);

    settings.setHttpsBypassRules({'other.example'});
    expect(settings.httpsHostScopeRules, ['example.com']);
  });
}

void _hostListResult() {
  test('解析接受条数与逐条错误', () {
    final result = MitmHostListResult.fromJson(
      '{"accepted":2,"errors":["hostname line 3 item 1: empty host"],'
      '"error":null}',
    );

    expect(result.accepted, 2);
    expect(result.errors, ['hostname line 3 item 1: empty host']);
    expect(result.error, isNull);
    expect(result.failed, isFalse);
    expect(result.rejectedAny, isTrue);
  });

  test('接受全部规则时 errors 为空且不算失败', () {
    final result = MitmHostListResult.fromJson(
      '{"accepted":2,"errors":[],"error":null}',
    );

    expect(result.accepted, 2);
    expect(result.rejectedAny, isFalse);
    expect(result.failed, isFalse);
  });

  test('隧道未运行时的错误字段被保留', () {
    final result = MitmHostListResult.fromJson(
      '{"accepted":0,"errors":[],"error":"隧道未运行"}',
    );

    expect(result.accepted, 0);
    expect(result.errors, isEmpty);
    expect(result.error, '隧道未运行');
    expect(result.failed, isTrue);
  });

  test('缺省字段与空错误集合安全回退', () {
    final result = MitmHostListResult.fromJson('{"accepted":1}');

    expect(result.accepted, 1);
    expect(result.errors, isEmpty);
    expect(result.error, isNull);
    expect(result.failed, isFalse);
  });

  test('非法 JSON 与空串走统一错误文案而不是抛异常', () {
    for (final text in ['', '   ', 'not json', '[]']) {
      final result = MitmHostListResult.fromJson(text);
      expect(result.failed, isTrue, reason: text);
      expect(result.error, isNotEmpty, reason: text);
      expect(result.accepted, 0, reason: text);
    }
  });
}

void _methodChannelService() {
  const channel = MethodChannel(httpsInspectionChannelName);

  void mock(Future<Object?> Function(MethodCall call) handler) {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, handler);
    addTearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(channel, null);
    });
  }

  test('主机范围调用透传 content 并按 JSON 解析回答', () async {
    final calls = <MethodCall>[];
    mock((call) async {
      calls.add(call);
      return '{"accepted":1,"errors":[],"error":null}';
    });

    final result = await MethodChannelMitmInspectionService().setHostScope(
      'example.com\n!bank.example',
    );

    expect(calls.single.method, 'setMitmHostScope');
    expect(calls.single.arguments, {'content': 'example.com\n!bank.example'});
    expect(result.accepted, 1);
    expect(result.failed, isFalse);
  });

  test('通道异常被映射成错误文案，调用方无需捕获', () async {
    mock(
      (call) async => throw PlatformException(code: 'mitm_host_scope_failed'),
    );

    final result = await MethodChannelMitmInspectionService().setHostScope(
      'example.com',
    );

    expect(result.failed, isTrue);
    expect(result.error, matches(RegExp(r'[A-Z]{2}\d{2}')));
  });

  test('插件缺失时同样给出行文案', () async {
    final service = MethodChannelMitmInspectionService(
      channel: const MethodChannel('com.haoze.diting/missing_channel'),
    );

    final result = await service.setHostScope('example.com');

    expect(result.failed, isTrue);
    expect(result.error, isNotEmpty);
  });

  test('空回答不会伪造成功状态', () async {
    mock((call) async => null);

    final result = await MethodChannelMitmInspectionService().setHostScope(
      'example.com',
    );

    expect(result.failed, isTrue);
    expect(result.accepted, 0);
  });

  test('通道不可用的兜底实现只返回错误文案', () async {
    const service = UnavailableMitmInspectionService();

    expect((await service.setHostScope('example.com')).failed, isTrue);
  });
}
