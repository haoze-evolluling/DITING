import 'dart:async';
import 'dart:io';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/app_error.dart';
import 'package:diting_android/data/errors/diagnostic_report.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/native/app_version.dart';
import 'package:diting_android/data/native/runtime_event.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('错误码注册表', () {
    test('编码、原因、严重级别与双语文案完整且唯一', () {
      final codes = <String>{};
      final reasons = <String>{};
      for (final entry in AppErrorCatalog.values) {
        expect(entry.code, matches(errorCodePattern));
        expect(codes.add(entry.code), isTrue, reason: entry.code);
        expect(reasons.add('${entry.domain}/${entry.reason}'), isTrue);
        expect(entry.code, startsWith(entry.domain));
        expect(AppErrorSeverity.values, contains(entry.severity));
        for (final text in [
          entry.titleZh,
          entry.titleEn,
          entry.descriptionZh,
          entry.descriptionEn,
          entry.actionZh,
          entry.actionEn,
        ]) {
          expect(text.trim(), isNotEmpty, reason: entry.code);
        }
      }
      for (final domain in [
        'DN',
        'NW',
        'RU',
        'DB',
        'SY',
        'CF',
        'AI',
        'UP',
        'UI',
      ]) {
        expect(AppErrorCatalog.unknown(domain).code, '${domain}99');
      }
    });

    test('查询支持不区分大小写编码、关键词与模块过滤', () {
      expect(AppErrorCatalog.find('dn01')?.titleEn, 'DNS upstream timed out');
      expect(AppErrorCatalog.search('dns', domain: 'DN'), isNotEmpty);
      expect(AppErrorCatalog.search('DN01', domain: 'DB'), isEmpty);
      expect(AppErrorCatalog.search('not-present'), isEmpty);
    });
  });

  group('异常映射', () {
    test('跨层技术原因优先映射到已注册错误码', () {
      final error = AppException(
        domain: 'RU',
        cause: PlatformException(code: 'internal'),
        technicalReason: 'RU02',
      );
      expect(error.code, 'RU02');
      expect(error.toString(), 'AppException(RU02)');
    });

    test('常见系统与网络异常映射到稳定编码', () {
      expect(
        AppErrorMapper.map(PlatformException(code: 'request_busy')).code,
        'SY03',
      );
      expect(AppErrorMapper.map(const SocketException('offline')).code, 'NW02');
      expect(AppErrorMapper.map(TimeoutException('slow')).code, 'NW01');
      expect(
        AppErrorMapper.map(TimeoutException('slow'), domain: 'DN').code,
        'DN01',
      );
      expect(AppErrorMapper.map(const FormatException()).code, 'CF01');
      expect(
        AppErrorMapper.map(StateError('private token'), domain: 'DB').code,
        'DB99',
      );
    });

    test('原生异常不向用户文案泄漏 message，仅保留技术码映射', () {
      final message = presentNativeError(
        PlatformException(
          code: 'export_failed',
          message: '/private/path?token=secret',
        ),
        domain: 'CF',
      );
      expect(message, contains('CF02'));
      expect(message, isNot(contains('/private/path')));
      expect(message, isNot(contains('secret')));
    });

    test('错误码注册表的别名不指向其他模块兜底码', () {
      for (final entry in AppErrorCatalog.values) {
        for (final alias in entry.aliases) {
          final mapped = AppErrorMapper.map(
            PlatformException(code: alias),
            domain: entry.domain,
          );
          expect(mapped.domain, entry.domain, reason: '${entry.code}: $alias');
        }
      }
    });
  });

  group('诊断记录与报告', () {
    test('有界记录与持久化事件解析只保留注册码', () {
      final journal = AppErrorJournal(
        capacity: 2,
        clock: () => DateTime.utc(2026, 1, 2, 3, 4, 5),
      );
      for (var i = 0; i < 3; i++) {
        journal.capture(StateError('internal'), source: 'test');
      }
      expect(journal.records, hasLength(2));
      expect(journal.records.first.code, 'UI99');
      expect(journal.records.first.technicalReason, isNull);

      final events = [
        RuntimeEvent.parse(
          '2026-01-02 03:04:05 ERROR error_code DN01 errorCode=DN01 source=dns',
        )!,
        RuntimeEvent.parse('2026-01-02 03:04:06 ERROR unknown anything')!,
      ];
      expect(errorRecordsFromEvents(events).single.code, 'DN01');
    });

    test('默认报告不包含原始异常或运行日志', () {
      final zh = lookupAppL10n(const Locale('zh'));
      final report =
          const DiagnosticReportBuilder(
            appVersion: AppVersion(name: '2.7.8', code: 20708),
          ).build(
            l10n: zh,
            records: [
              AppErrorRecord(
                code: 'DN01',
                source: 'dns',
                occurredAt: DateTime.utc(2026),
                technicalReason: 'secret token',
              ),
            ],
            selectedCode: 'DN01',
            recentEvents: 'secret token in logs',
            now: DateTime.utc(2026),
          );
      expect(report, contains('DN01'));
      expect(report, contains('2.7.8 (20708)'));
      expect(report, isNot(contains('secret token')));
      expect(report, isNot(contains('近期运行事件（用户选择附加）')));
    });

    test('用户明确选择后才附加日志，并保留问题描述', () {
      final en = lookupAppL10n(const Locale('en'));
      final report = const DiagnosticReportBuilder().build(
        l10n: en,
        records: const [],
        description: 'Occurs when saving',
        recentEvents: 'raw internal event',
        includeEvents: true,
      );
      expect(report, contains('Occurs when saving'));
      expect(report, contains('raw internal event'));
    });
  });
}
