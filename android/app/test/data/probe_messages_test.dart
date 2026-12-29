import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_test/flutter_test.dart';

void main() {
  tearDown(() => setCurrentL10n(lookupAppL10n(const Locale('zh'))));

  test('DNS 查询错误码按语言映射', () {
    final zh = DnsLookupResult.fromMap({
      'domain': 'example.com',
      'source': 'error',
      'answers': const [],
      'elapsedMs': 12.0,
      'errorCode': 'nxdomain',
    });
    expect(zh.error, '域名不存在（NXDOMAIN）');
    expect(zh.success, isFalse);

    setCurrentL10n(lookupAppL10n(const Locale('en')));
    final en = DnsLookupResult.fromMap({
      'domain': 'example.com',
      'source': 'error',
      'answers': const [],
      'elapsedMs': 12.0,
      'errorCode': 'noRecords',
      'errorArgs': {'server': '1.1.1.1', 'type': 'A'},
    });
    expect(en.error, '1.1.1.1 returned no A records');
  });

  test('DNS 查询回落数据面错误码', () {
    final lookup = DnsLookupResult.fromMap({
      'domain': 'example.com',
      'source': 'error',
      'answers': const [],
      'errorCode': 'dataPlaneTimeout',
    });
    expect(lookup.error, '数据面响应超时');
  });

  test('Ping 结果消息与逐包超时按语言映射', () {
    final summary = PingSummary.fromMap({
      'target': 'example.com',
      'transmitted': 4,
      'received': 0,
      'lossPercent': 100.0,
      'success': false,
      'messageCode': 'noReply',
      'replies': [
        {'sequence': 1, 'errorCode': 'timeout'},
      ],
    });
    expect(summary.message, '未收到任何回复');
    expect(summary.replies.single.error, '超时或无响应');

    setCurrentL10n(lookupAppL10n(const Locale('en')));
    final fallback = PingSummary.fromMap({
      'target': 'example.com',
      'transmitted': 4,
      'received': 4,
      'success': true,
      'messageCode': 'fallbackMeasured',
      'measuredWithFallback': true,
    });
    expect(fallback.message, contains('TCP/Reachable'));
  });

  test('路由追踪结果消息按语言映射', () {
    final trace = TraceResult.fromMap({
      'target': 'example.com',
      'hops': const [],
      'success': false,
      'messageCode': 'unreachableAtHop',
      'messageArgs': {'hop': 5},
    });
    expect(trace.message, '目标在第 5 跳不可达');

    setCurrentL10n(lookupAppL10n(const Locale('en')));
    final reached = TraceResult.fromMap({
      'target': 'example.com',
      'hops': const [],
      'success': true,
      'messageCode': 'reached',
      'messageArgs': {'hops': 8},
    });
    expect(reached.message, 'Reached the target in 8 hops');
  });

  test('DNS 延迟探测错误码按语言映射', () {
    final sample = DnsLatencySample.fromMap({
      'providerId': 'p',
      'providerName': 'P',
      'protocol': 'doh',
      'elapsedMs': 0,
      'success': false,
      'attempts': 1,
      'successCount': 0,
      'messageCode': 'httpError',
      'messageArgs': {'code': 403},
    });
    expect(sample.message, 'HTTP 403');

    setCurrentL10n(lookupAppL10n(const Locale('en')));
    final timeout = DnsLatencySample.fromMap({
      'providerId': 'p',
      'providerName': 'P',
      'protocol': 'dns',
      'elapsedMs': 0,
      'success': false,
      'attempts': 1,
      'successCount': 0,
      'messageCode': 'timeout',
    });
    expect(timeout.message, 'Request timed out');
  });

  test('主机范围下发错误码映射为本地化原因', () {
    final result = MitmHostListResult.fromJson(
      '{"accepted":0,"errors":[],"errorCode":"tunnelNotRunning"}',
    );
    expect(result.failed, isTrue);
    expect(result.error, '隧道未运行');

    setCurrentL10n(lookupAppL10n(const Locale('en')));
    final en = MitmHostListResult.fromJson(
      '{"accepted":0,"errors":[],"errorCode":"tunnelNotRunning"}',
    );
    expect(en.error, 'The tunnel is not running');
  });

  test('未知错误码回落为本地化通用文案', () {
    final lookup = DnsLookupResult.fromMap({
      'domain': 'example.com',
      'source': 'error',
      'answers': const [],
      'errorCode': 'futureCode',
    });
    expect(lookup.error, '解析失败');
  });
}
