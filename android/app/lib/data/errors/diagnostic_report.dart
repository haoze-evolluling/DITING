library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/native/app_version.dart';
import 'package:diting_android/data/native/runtime_log_bridge.dart';

class DiagnosticReportBuilder {
  const DiagnosticReportBuilder({this.appVersion = AppVersion.unknown});

  final AppVersion appVersion;

  String build({
    required AppL10n l10n,
    required Iterable<AppErrorRecord> records,
    String? selectedCode,
    String description = '',
    String recentEvents = '',
    bool includeEvents = false,
    DateTime? now,
  }) {
    final selected = selectedCode == null
        ? null
        : AppErrorCatalog.find(selectedCode);
    final lines = <String>[
      l10n.errorReportTitle,
      'DITING Android ${appVersion.name} (${appVersion.code})',
      '${l10n.errorReportGeneratedAt}: ${_format(now ?? DateTime.now())}',
      if (selected != null) ...[
        '',
        '## ${l10n.errorDetailsTitle}',
        '${selected.code} · ${selected.title(l10n)}',
        '${l10n.errorMeaning}: ${selected.description(l10n)}',
        '${l10n.errorAction}: ${selected.action(l10n)}',
      ],
      '',
      '## ${l10n.errorRecentTitle}',
      if (records.isEmpty)
        l10n.errorReportNoRecords
      else
        ...records
            .take(30)
            .map(
              (record) =>
                  '${_format(record.occurredAt)} | ${record.code} | ${record.source}',
            ),
      '',
      '## ${l10n.errorReportDescription}',
      description.trim().isEmpty
          ? l10n.errorReportNotProvided
          : description.trim(),
    ];
    if (includeEvents) {
      lines.addAll([
        '',
        '## ${l10n.errorReportEvents}',
        recentEvents.trim().isEmpty
            ? l10n.errorReportNotProvided
            : recentEvents.trim(),
      ]);
    }
    lines.addAll(['', l10n.errorReportPrivacy]);
    return '${lines.join('\n')}\n';
  }

  static String _format(DateTime time) {
    final local = time.toLocal();
    String two(int value) => value.toString().padLeft(2, '0');
    return '${local.year}-${two(local.month)}-${two(local.day)} '
        '${two(local.hour)}:${two(local.minute)}:${two(local.second)}';
  }
}

class DiagnosticReportService {
  DiagnosticReportService({required RuntimeLogBridge bridge}) : this._(bridge);

  DiagnosticReportService._(this._bridge);

  final RuntimeLogBridge _bridge;

  Future<bool> export({
    required AppL10n l10n,
    required AppVersion version,
    String? selectedCode,
    String description = '',
    bool includeEvents = false,
    Iterable<AppErrorRecord>? records,
  }) async {
    try {
      final events = includeEvents ? await _bridge.readEvents(limit: 200) : '';
      final report = DiagnosticReportBuilder(appVersion: version).build(
        l10n: l10n,
        records: records ?? appErrorJournal.records,
        selectedCode: selectedCode,
        description: description,
        recentEvents: events,
        includeEvents: includeEvents,
      );
      return await _bridge.shareText(
        text: report,
        name: 'diting-diagnostic-${selectedCode ?? 'general'}.txt',
      );
    } on Object catch (error, stackTrace) {
      appErrorJournal.capture(
        error,
        domain: 'SY',
        source: 'diagnostic_report',
        technicalReason: 'report_export',
        stackTrace: stackTrace,
      );
      return false;
    }
  }
}
