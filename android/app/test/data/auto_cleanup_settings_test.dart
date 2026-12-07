import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('自动清理策略', _settings);
}

void _settings() {
  test('默认值沿用日志与流量的历史保留天数', () {
    final settings = AutoCleanupSettings.defaults(
      logKeepDays: 14,
      trafficKeepDays: 60,
    );

    expect(settings.enabledCount, 5);
    for (final category in [
      AutoCleanupCategory.dnsLogs,
      AutoCleanupCategory.httpLogs,
      AutoCleanupCategory.raceLogs,
      AutoCleanupCategory.bootstrapLogs,
    ]) {
      final policy = settings.policy(category);
      expect(policy.enabled, isTrue);
      expect(policy.keepDays, 14);
    }
    expect(settings.policy(AutoCleanupCategory.trafficStats).keepDays, 60);
    for (final category in [
      AutoCleanupCategory.runtimeLogs,
      AutoCleanupCategory.crashLogs,
      AutoCleanupCategory.dnsCache,
    ]) {
      expect(settings.policy(category).enabled, isFalse);
    }
    expect(
      settings.policy(AutoCleanupCategory.dnsLogs).timeMinutes,
      AutoCleanupPolicy.defaultTimeMinutes,
    );
  });

  test('数值会被夹到有效范围', () {
    const raw = AutoCleanupPolicy(
      intervalDays: 0,
      timeMinutes: -1,
      keepDays: 999,
      useMaxRows: true,
      maxRows: 0,
    );
    final policy = raw.normalized(AutoCleanupCategory.dnsLogs);
    expect(policy.intervalDays, AutoCleanupPolicy.minIntervalDays);
    expect(policy.timeMinutes, 0);
    expect(policy.keepDays, AutoCleanupPolicy.maxKeepDays);
    expect(policy.maxRows, 1);

    final files = const AutoCleanupPolicy(
      useMaxRows: true,
      maxRows: 100000,
    ).normalized(AutoCleanupCategory.runtimeLogs);
    expect(files.maxRows, AutoCleanupCategory.runtimeLogs.maxRowsLimit);
  });

  test('编码解码保持每个类别的设置', () {
    final settings =
        AutoCleanupSettings.defaults(
          logKeepDays: 7,
          trafficKeepDays: 30,
        ).withPolicy(
          AutoCleanupCategory.trafficStats,
          const AutoCleanupPolicy(
            enabled: true,
            intervalDays: 7,
            timeMinutes: 125,
            useDays: false,
            keepDays: 90,
            useMaxRows: true,
            maxRows: 5000,
          ),
        );

    final decoded = AutoCleanupSettings.decode(settings.encode());
    expect(decoded, isNotNull);
    final policy = decoded!.policy(AutoCleanupCategory.trafficStats);
    expect(policy.intervalDays, 7);
    expect(policy.timeMinutes, 125);
    expect(policy.useDays, isFalse);
    expect(policy.useMaxRows, isTrue);
    expect(policy.maxRows, 5000);
  });

  test('缺失类别用默认策略补齐，损坏内容返回 null', () {
    final decoded = AutoCleanupSettings.decode(
      '{"version":1,"categories":{"dnsLogs":{"enabled":false,"keepDays":3}}}',
    );
    expect(decoded, isNotNull);
    expect(decoded!.policy(AutoCleanupCategory.dnsLogs).enabled, isFalse);
    expect(decoded.policy(AutoCleanupCategory.dnsLogs).keepDays, 3);
    expect(decoded.policy(AutoCleanupCategory.httpLogs).enabled, isTrue);

    expect(AutoCleanupSettings.decode('not-json'), isNull);
    expect(AutoCleanupSettings.decode('{"version":2,"categories":{}}'), isNull);
    expect(AutoCleanupSettings.decode('{"categories":[]}'), isNull);
  });
}
