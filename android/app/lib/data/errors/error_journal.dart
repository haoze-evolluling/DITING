library;

import 'package:diting_android/data/errors/app_error.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/native/runtime_event.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:flutter/services.dart';

class AppErrorRecord {
  const AppErrorRecord({
    required this.code,
    required this.source,
    required this.occurredAt,
    this.technicalReason,
  });

  final String code;
  final String source;
  final DateTime occurredAt;

  final String? technicalReason;
}

class AppErrorJournal {
  AppErrorJournal({DateTime Function()? clock, this.capacity = 100})
    : _clock = clock ?? DateTime.now;

  static final instance = AppErrorJournal();

  final DateTime Function() _clock;
  final int capacity;
  final List<AppErrorRecord> _records = [];

  List<AppErrorRecord> get records => List.unmodifiable(_records.reversed);

  AppException capture(
    Object error, {
    String domain = 'UI',
    String source = 'app',
    String? technicalReason,
    StackTrace? stackTrace,
  }) {
    final actualReason = error is PlatformException
        ? (technicalReason ?? error.code)
        : technicalReason;
    final exception = error is AppException
        ? error
        : AppException(
            domain: domain,
            cause: error,
            stackTrace: stackTrace,
            technicalReason: actualReason,
          );
    _records.add(
      AppErrorRecord(
        code: exception.code,
        source: source,
        occurredAt: _clock(),
        technicalReason: actualReason,
      ),
    );
    if (_records.length > capacity) _records.removeAt(0);
    RuntimeEvents.report(
      'error_code',
      exception.code,
      level: 3,
      fields: {
        'errorCode': exception.code,
        'source': source,
        'reason': ?actualReason,
        'error': '$error',
      },
    );
    return exception;
  }

  void clear() => _records.clear();
}

final appErrorJournal = AppErrorJournal.instance;

final errorCodeInEvent = RegExp(r'(?:^|\s)errorCode=([A-Z]{2}\d{2})(?:\s|$)');

List<AppErrorRecord> errorRecordsFromEvents(Iterable<RuntimeEvent> events) {
  final records = <AppErrorRecord>[];
  for (final event in events) {
    final code = event.code == 'error' && event.module == 'error_code'
        ? errorCodeInEvent.firstMatch(event.detail)?.group(1)
        : event.code;
    if (code == null || AppErrorCatalog.find(code) == null) continue;
    records.add(
      AppErrorRecord(
        code: code,
        source: event.module,
        occurredAt:
            DateTime.tryParse(event.timeText.replaceFirst(' ', 'T')) ??
            DateTime.fromMillisecondsSinceEpoch(0),
      ),
    );
  }
  return records.reversed.toList(growable: false);
}
