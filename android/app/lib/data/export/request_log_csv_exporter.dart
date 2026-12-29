library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/dns_query_repository.dart';
import 'package:diting_android/data/db/http_request_repository.dart';
import 'package:diting_android/data/export/request_log_export_options.dart';
import 'package:diting_android/data/rust/rust_log_query_core.dart';
import 'package:diting_android/state/observability_providers.dart'
    show ObservedRequest;
import 'package:sqflite/sqflite.dart';

class RequestLogExportSource {
  const RequestLogExportSource({this.dnsDb, this.httpDb});

  final Database? dnsDb;
  final Database? httpDb;
}

class RequestLogExportResult {
  const RequestLogExportResult({required this.count, required this.truncated});

  final int count;

  final bool truncated;
}

typedef RequestLogCsvSink = Future<void> Function(String chunk);

typedef _LoadedRows = ({
  Iterable<ObservedRequest> rows,
  int count,
  bool truncated,
});

class RequestLogCsvExporter {
  const RequestLogCsvExporter();

  static const _flushChars = 64 * 1024;

  Future<RequestLogExportResult> exportTo(
    RequestLogCsvSink sink, {
    required RequestLogExportOptions options,
    required RequestLogExportSource source,
    required Map<String, String> appLabels,
    DateTime? now,
  }) async {
    final at = now ?? DateTime.now();
    final since = options.sinceMs(at);
    final until = options.untilMs(at);
    final limit = options.maxRows.clamp(1, requestLogExportMaxRows);
    final status = options.status;
    final includeDns =
        options.source != RequestSource.https && source.dnsDb != null;
    final includeHttps =
        options.source != RequestSource.dns && source.httpDb != null;

    final _LoadedRows loaded;
    if (!includeDns && !includeHttps) {
      loaded = (rows: const <ObservedRequest>[], count: 0, truncated: false);
    } else if (_sharesDatabase(source, includeDns, includeHttps)) {
      loaded = await _combinedRows(
        includeDns ? source.dnsDb! : source.httpDb!,
        options: options,
        status: status,
        since: since,
        until: until,
        limit: limit,
        includeDns: includeDns,
        includeHttps: includeHttps,
      );
    } else {
      loaded = await _legacyRows(
        source,
        options: options,
        status: status,
        since: since,
        until: until,
        limit: limit,
      );
    }

    final columns = [
      for (final column in RequestLogColumn.values)
        if (options.columns.contains(column)) column,
    ];

    final buffer = StringBuffer();
    var pending = 0;

    Future<void> emit(String text) async {
      buffer.write(text);
      pending += text.length;
      if (pending >= _flushChars) {
        await sink(buffer.toString());
        buffer.clear();
        pending = 0;
      }
    }

    buffer.write('\uFEFF');
    pending = 3;
    await emit(
      _line([for (final column in columns) column.header(currentL10n)]),
    );
    var count = 0;
    for (final request in loaded.rows) {
      await emit(
        _line([
          for (final column in columns) _valueOf(column, request, appLabels),
        ]),
      );
      count++;
    }
    if (buffer.isNotEmpty) await sink(buffer.toString());

    return RequestLogExportResult(count: count, truncated: loaded.truncated);
  }

  static bool _sharesDatabase(
    RequestLogExportSource source,
    bool includeDns,
    bool includeHttps,
  ) {
    if (includeDns && includeHttps) {
      return identical(source.dnsDb, source.httpDb);
    }
    return true;
  }

  Future<_LoadedRows> _combinedRows(
    Database db, {
    required RequestLogExportOptions options,
    required RequestStatus status,
    required int? since,
    required int? until,
    required int limit,
    required bool includeDns,
    required bool includeHttps,
  }) async {
    final plan = RustLogQueryCore.instance.plan('requests.export', {
      'limit': limit + 1,
      'status': status.token,
      'since': ?since,
      'until': ?until,
      if (options.packages.isNotEmpty) 'packages': options.packages.toList(),
      'includeDns': includeDns,
      'includeHttps': includeHttps,
    });
    var raw = await db.rawQuery(plan.sql, plan.args);
    final parsed = RustLogQueryCore.instance.rows('export.row', raw);
    raw = const [];
    final truncated = parsed.length > limit;
    final items = truncated ? parsed.sublist(0, limit) : parsed;
    return (
      rows: items.map(ObservedRequest.fromParsed),
      count: items.length,
      truncated: truncated,
    );
  }

  Future<_LoadedRows> _legacyRows(
    RequestLogExportSource source, {
    required RequestLogExportOptions options,
    required RequestStatus status,
    required int? since,
    required int? until,
    required int limit,
  }) async {
    final dnsFuture =
        options.source == RequestSource.https || source.dnsDb == null
        ? Future.value(const <DnsLogRow>[])
        : DnsQueryRepository(source.dnsDb!).export(
            limit: limit,
            status: status,
            since: since,
            until: until,
            packages: options.packages,
          );
    final httpFuture =
        options.source == RequestSource.dns || source.httpDb == null
        ? Future.value(const <HttpRequestRecord>[])
        : HttpRequestRepository(source.httpDb!).export(
            limit: limit,
            status: status,
            since: since,
            until: until,
            packages: options.packages,
          );

    final (dnsRows, httpRows) = await (dnsFuture, httpFuture).wait;

    final merged =
        <ObservedRequest>[
          for (final row in dnsRows) ObservedRequest.fromDns(row),
          for (final row in httpRows) ObservedRequest.fromHttp(row),
        ]..sort((a, b) {
          final byTime = b.timestamp.compareTo(a.timestamp);
          return byTime != 0 ? byTime : b.key.compareTo(a.key);
        });
    final truncated = merged.length > limit;
    final rows = truncated ? merged.sublist(0, limit) : merged;
    return (rows: rows, count: rows.length, truncated: truncated);
  }

  static String _line(List<String> fields) =>
      '${fields.map(_escapeField).join(',')}\r\n';

  static String _escapeField(String value) =>
      '"${value.replaceAll('"', '""')}"';

  static String _valueOf(
    RequestLogColumn column,
    ObservedRequest request,
    Map<String, String> appLabels,
  ) {
    final packageName = request.packageName ?? '';
    return switch (column) {
      RequestLogColumn.time => _stampOf(request.timestamp),
      RequestLogColumn.source => request.source.label(currentL10n),
      RequestLogColumn.status => request.status.label(currentL10n),
      RequestLogColumn.appName =>
        packageName.isEmpty ? '' : (appLabels[packageName] ?? packageName),
      RequestLogColumn.packageName => packageName,
      RequestLogColumn.host => request.title,
      RequestLogColumn.protocol => request.protocol ?? '',
      RequestLogColumn.rule => request.matchedRule ?? '',
      RequestLogColumn.elapsed => request.elapsedMs?.toString() ?? '',
      RequestLogColumn.cached =>
        request.source == RequestSource.dns
            ? (request.cached
                  ? currentL10n.obsExportCachedYes
                  : currentL10n.obsExportCachedNo)
            : '',
      RequestLogColumn.subscription =>
        request.blockSubscriptionId == null
            ? ''
            : 'sub_${request.blockSubscriptionId}',
      RequestLogColumn.message => request.message ?? '',
    };
  }

  static String _stampOf(int timestamp) {
    final time = DateTime.fromMillisecondsSinceEpoch(timestamp);
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)} '
        '${two(time.hour)}:${two(time.minute)}:${two(time.second)}';
  }
}
