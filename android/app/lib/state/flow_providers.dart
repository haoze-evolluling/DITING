library;

import 'package:diting_android/data/native/flow_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:diting_android/data/network/app_insights.dart';

final flowBridgeProvider = Provider<FlowBridge>((ref) => const FlowBridge());

class FlowViewState {
  FlowViewState({
    Map<String, FlowRow> rowsMap = const {},
    this.nextSeq = 0,
    this.truncated = false,
    this.error,
  }) : rowsMap = Map.unmodifiable(rowsMap),
       rows = _sortedRows(rowsMap);

  final Map<String, FlowRow> rowsMap;
  final List<FlowRow> rows;
  final int nextSeq;
  final bool truncated;
  final String? error;

  int get total => rowsMap.length;

  static List<FlowRow> _sortedRows(Map<String, FlowRow> map) {
    final list = map.values.toList()
      ..sort((a, b) => b.lastSeenMs.compareTo(a.lastSeenMs));
    return List.unmodifiable(list);
  }
}

class FlowViewNotifier extends Notifier<FlowViewState> {
  static const _maxRows = 1024;
  static const _staleAfter = Duration(minutes: 10);

  bool _inFlight = false;
  bool _pendingFull = false;
  bool _pendingIncremental = false;

  @override
  FlowViewState build() => FlowViewState();

  Future<void> refresh({bool full = false}) async {
    if (_inFlight) {
      if (full) {
        _pendingFull = true;
      } else {
        _pendingIncremental = true;
      }
      return;
    }
    _inFlight = true;
    try {
      var requestFull = full;
      while (true) {
        final since = requestFull ? 0 : state.nextSeq;
        final snapshot = await ref
            .read(flowBridgeProvider)
            .snapshot(sinceSeq: since, limit: 500);
        if (!ref.mounted) return;
        _apply(snapshot, full: requestFull);
        if (_pendingFull) {
          _pendingFull = false;
          _pendingIncremental = false;
          requestFull = true;
          continue;
        }
        if (_pendingIncremental) {
          _pendingIncremental = false;
          requestFull = false;
          continue;
        }
        break;
      }
    } finally {
      _inFlight = false;
    }
  }

  void _apply(FlowSnapshot snapshot, {required bool full}) {
    final map = full
        ? <String, FlowRow>{}
        : Map<String, FlowRow>.from(state.rowsMap);
    for (final row in snapshot.rows) {
      final existing = map[row.key];
      if (existing == null || row.seq >= existing.seq) {
        map[row.key] = row;
      }
    }
    _prune(map);
    state = FlowViewState(
      rowsMap: map,
      nextSeq: snapshot.nextSeq,
      truncated: snapshot.truncated,
    );
  }

  void _prune(Map<String, FlowRow> map) {
    if (map.isEmpty) return;
    var newest = 0;
    for (final row in map.values) {
      if (row.lastSeenMs > newest) newest = row.lastSeenMs;
    }
    final cutoff = newest - _staleAfter.inMilliseconds;
    map.removeWhere((_, row) => row.lastSeenMs < cutoff);
    if (map.length <= _maxRows) return;
    final ordered = map.values.toList()
      ..sort((a, b) => b.lastSeenMs.compareTo(a.lastSeenMs));
    for (final row in ordered.skip(_maxRows)) {
      map.remove(row.key);
    }
  }

  void clear() => state = FlowViewState();
}

final flowViewProvider = NotifierProvider<FlowViewNotifier, FlowViewState>(
  FlowViewNotifier.new,
);

final appReportsProvider = Provider<List<AppReport>>(
  (ref) => buildAppReports(ref.watch(flowViewProvider).rows),
);

final connectionMapProvider = Provider<List<AppConnectionGroup>>(
  (ref) => buildConnectionMap(ref.watch(flowViewProvider).rows),
);
