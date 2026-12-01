library;

import 'package:diting_android/data/errors/diagnostic_report.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/state/runtime_event_providers.dart';
import 'package:diting_android/state/runtime_log_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

final errorReportServiceProvider = Provider<DiagnosticReportService>(
  (ref) => DiagnosticReportService(bridge: ref.watch(runtimeLogBridgeProvider)),
);

final errorRecordsProvider = Provider<List<AppErrorRecord>>((ref) {
  final events = ref.watch(runtimeEventsProvider).value;
  if (events == null || events.isEmpty) return appErrorJournal.records;
  final persisted = errorRecordsFromEvents(events);
  return persisted.isEmpty ? appErrorJournal.records : persisted;
});

final errorRecordsCountProvider = Provider<int>(
  (ref) => ref.watch(errorRecordsProvider).length,
);
