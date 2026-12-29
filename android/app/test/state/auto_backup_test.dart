import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  group('自动备份设置', _settings);
  group('自动备份到期判断', _due);
  group('自动备份历史桥接', _bridge);
}

void _settings() {
  test('默认每天一次并保留十天', () {
    final settings = LegacySettings(MemoryLegacyPrefsStore());
    expect(settings.autoBackupEnabled, isTrue);
    expect(settings.autoBackupIntervalHours, 24);
    expect(settings.autoBackupRetentionDays, 10);
    expect(settings.autoBackupLastRunMs, 0);
  });

  test('读写落在 dns_vpn_prefs 容器', () {
    final store = MemoryLegacyPrefsStore();
    final settings = LegacySettings(store);
    settings.setAutoBackupEnabled(false);
    settings.setAutoBackupIntervalHours(6);
    settings.setAutoBackupRetentionDays(30);
    settings.setAutoBackupLastRunMs(1234);

    expect(store.read('dns_vpn_prefs', 'auto_backup_enabled'), isFalse);
    expect(store.read('dns_vpn_prefs', 'auto_backup_interval_hours'), 6);
    expect(store.read('dns_vpn_prefs', 'auto_backup_retention_days'), 30);
    expect(store.read('dns_vpn_prefs', 'auto_backup_last_run_ms'), 1234);
  });

  test('越界值按上下限钳位', () {
    final settings = LegacySettings(
      MemoryLegacyPrefsStore({
        'dns_vpn_prefs': {
          'auto_backup_interval_hours': 0,
          'auto_backup_retention_days': 9999,
        },
      }),
    );
    expect(settings.autoBackupIntervalHours, 1);
    expect(settings.autoBackupRetentionDays, 365);

    settings.setAutoBackupIntervalHours(9999);
    settings.setAutoBackupRetentionDays(0);
    expect(settings.autoBackupIntervalHours, 720);
    expect(settings.autoBackupRetentionDays, 1);
  });
}

void _bridge() {
  const channel = MethodChannel(autoBackupChannelName);

  void mock(Future<Object?> Function(MethodCall call) handler) {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, handler);
  }

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(channel, null);
  });

  test('list 解析记录并跳过坏行', () async {
    mock((call) async {
      expect(call.method, 'list');
      return {
        'items': [
          {
            'name': 'DITING-backup-auto-1.json',
            'sizeBytes': 2048,
            'modifiedMs': 1000,
          },
          {'name': '', 'sizeBytes': 1, 'modifiedMs': 0},
          'bad row',
        ],
      };
    });

    final entries = await AutoBackupBridge().list();
    expect(entries, hasLength(1));
    expect(entries.single.name, 'DITING-backup-auto-1.json');
    expect(entries.single.sizeBytes, 2048);
    expect(entries.single.modifiedAt.millisecondsSinceEpoch, 1000);
  });

  test('read 按名称取回正文', () async {
    mock((call) async {
      expect(call.method, 'read');
      expect(call.arguments, {'name': 'DITING-backup-auto-1.json'});
      return {'content': '{"format":"diting-backup"}', 'error': null};
    });

    final result = await AutoBackupBridge().read('DITING-backup-auto-1.json');
    expect(result.isOk, isTrue);
    expect(result.content, '{"format":"diting-backup"}');
  });

  test('read 失败时按当前语言映射原生错误码', () async {
    mock((call) async => {'content': null, 'error': 'notFound'});

    final result = await AutoBackupBridge().read('missing.json');
    expect(result.isOk, isFalse);
    expect(result.error, '备份文件不存在');
  });

  test('read 失败时英文界面显示英文错误', () async {
    mock((call) async => {'content': null, 'error': 'notFound'});
    setCurrentL10n(lookupAppL10n(const Locale('en')));
    addTearDown(() => setCurrentL10n(lookupAppL10n(const Locale('zh'))));

    final result = await AutoBackupBridge().read('missing.json');
    expect(result.isOk, isFalse);
    expect(result.error, 'The backup file does not exist');
  });
}

void _due() {
  const settings = AutoBackupSettings(
    enabled: true,
    intervalHours: 24,
    retentionDays: 10,
    lastRunMs: 0,
  );

  test('从未备份时视为到期', () {
    expect(settings.isDueAt(DateTime.now().millisecondsSinceEpoch), isTrue);
    expect(settings.nextDueMs, isNull);
  });

  test('未到间隔时不到期', () {
    const ranAt = 1000000;
    const recent = AutoBackupSettings(
      enabled: true,
      intervalHours: 24,
      retentionDays: 10,
      lastRunMs: ranAt,
    );
    final justBefore = ranAt + 24 * 3600 * 1000 - 1;
    final exactly = ranAt + 24 * 3600 * 1000;
    expect(recent.isDueAt(justBefore), isFalse);
    expect(recent.isDueAt(exactly), isTrue);
    expect(recent.nextDueMs, exactly);
  });
}
