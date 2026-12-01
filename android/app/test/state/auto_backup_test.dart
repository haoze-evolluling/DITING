import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('自动备份设置', _settings);
  group('自动备份到期判断', _due);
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
