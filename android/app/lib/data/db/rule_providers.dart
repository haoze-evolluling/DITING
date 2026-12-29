import 'dart:async';
import 'dart:collection';

import 'package:diting_android/data/db/datasets.dart';
import 'package:diting_android/data/db/rule_bootstrap.dart';
import 'package:diting_android/data/db/rule_list_cache.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/ui/scroll_activity.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

final startupRuleRepositoryProvider = Provider<RuleRepository?>((ref) => null);

class RuleRepositoriesNotifier extends Notifier<Map<String, RuleRepository>> {
  final _opening = <String>{};
  var _disposed = false;

  @override
  Map<String, RuleRepository> build() {
    ref.onDispose(() => _disposed = true);
    final startup = ref.read(startupRuleRepositoryProvider);
    final file = startup?.sourceFile;
    if (startup == null || file == null) return const {};
    return {file: startup};
  }

  Future<void> ensure(DataSet dataSet) async {
    final databaseFile = dataSet.ruleDatabase;
    if (state.containsKey(databaseFile) || !_opening.add(databaseFile)) {
      return;
    }
    try {
      final bootstrap = await bootstrapRules(
        dataSet,
        DatasetSettings(
          ref.read(legacyPrefsStoreProvider),
          dataSet.prefsContainer,
        ),
        versionCode: ref.read(appVersionProvider).code,
        store: ref.read(legacyPrefsStoreProvider),
      );
      final repository = bootstrap.repository;
      if (repository == null || _disposed) return;
      state = {...state, databaseFile: repository};
    } finally {
      _opening.remove(databaseFile);
    }
  }
}

final ruleRepositoriesProvider =
    NotifierProvider<RuleRepositoriesNotifier, Map<String, RuleRepository>>(
      RuleRepositoriesNotifier.new,
    );

final ruleRepositoryProvider = Provider<RuleRepository?>((ref) {
  final dataSet = ref.watch(activeDataSetProvider);
  final databaseFile = dataSet.ruleDatabase;
  final repositories = ref.watch(ruleRepositoriesProvider);
  final repository = repositories[databaseFile];
  if (repository == null) {
    unawaited(ref.read(ruleRepositoriesProvider.notifier).ensure(dataSet));
  }
  return repository;
});

const _ruleFlushInterval = Duration(milliseconds: 320);

class RuleListStats {
  const RuleListStats({this.total = 0, this.enabled = 0, this.custom = 0});

  final int total;
  final int enabled;
  final int custom;
}

class RuleListChunks extends ListBase<MockRule> {
  RuleListChunks._(
    this._chunks,
    this._offsets,
    this._length,
    this.stats,
    this.hasAppScope,
  );

  factory RuleListChunks.fromChunks(
    List<List<MockRule>> chunks,
    RuleListStats stats,
    bool hasAppScope,
  ) {
    final offsets = <int>[];
    var total = 0;
    for (final chunk in chunks) {
      offsets.add(total);
      total += chunk.length;
    }
    return RuleListChunks._(
      List.unmodifiable(chunks),
      List.unmodifiable(offsets),
      total,
      stats,
      hasAppScope,
    );
  }

  final List<List<MockRule>> _chunks;
  final List<int> _offsets;
  final int _length;
  final RuleListStats stats;
  final bool hasAppScope;

  @override
  int get length => _length;

  @override
  set length(int value) =>
      throw UnsupportedError('RuleListChunks is immutable');

  @override
  MockRule operator [](int index) {
    if (index < 0 || index >= _length) {
      throw RangeError.index(index, this);
    }
    var low = 0;
    var high = _offsets.length - 1;
    while (low < high) {
      final mid = (low + high + 1) >> 1;
      if (_offsets[mid] <= index) {
        low = mid;
      } else {
        high = mid - 1;
      }
    }
    return _chunks[low][index - _offsets[low]];
  }

  @override
  void operator []=(int index, MockRule value) =>
      throw UnsupportedError('RuleListChunks is immutable');

  @override
  Iterator<MockRule> get iterator => _RuleListChunksIterator(this);
}

class _RuleListChunksIterator implements Iterator<MockRule> {
  _RuleListChunksIterator(this._list);

  final RuleListChunks _list;
  int _chunk = 0;
  int _index = 0;
  MockRule? _current;

  @override
  MockRule get current => _current as MockRule;

  @override
  bool moveNext() {
    while (_chunk < _list._chunks.length) {
      final chunk = _list._chunks[_chunk];
      if (_index < chunk.length) {
        _current = chunk[_index++];
        return true;
      }
      _chunk++;
      _index = 0;
    }
    _current = null;
    return false;
  }
}

class InitialRulesNotifier extends Notifier<Map<RuleKind, List<MockRule>>> {
  static const _pageSize = RuleRepository.loadPageSize;

  RuleRepository? _repository;

  int _generation = 0;

  bool _paused = false;

  final List<Completer<void>> _resumeWaiters = [];

  final Set<RuleKind> _requested = <RuleKind>{};

  final Set<RuleKind> _completed = <RuleKind>{};

  RuleKind? _activeKind;

  final Map<RuleKind, Completer<void>> _kindWaiters = {};

  final Map<RuleKind, List<MockRule>> _pending = {};

  final Map<RuleKind, List<List<MockRule>>> _chunks = {};

  final Map<RuleKind, RuleListStats> _stats = {};

  final Map<RuleKind, bool> _hasAppScope = {};

  final Map<RuleKind, int> _loadedThrough = {};

  Timer? _flushTimer;

  Completer<void>? _allDone;

  Future<void>? _runner;

  @override
  Map<RuleKind, List<MockRule>> build() {
    _repository = ref.watch(ruleRepositoryProvider);
    _generation++;
    _cancelFlush();
    _pending.clear();
    _chunks.clear();
    _stats.clear();
    _hasAppScope.clear();
    _loadedThrough.clear();
    _completed.clear();
    if (_allDone?.isCompleted ?? false) {
      _allDone = null;
    }
    if (_repository != null) {
      _kick();
    } else {
      _completeWithoutRepository();
    }
    return _emptyRules();
  }

  void requestKind(RuleKind kind) {
    resume();
    _requested.add(kind);
    if (_completed.contains(kind)) return;
    _kick();
  }

  void setActiveKind(RuleKind? kind) {
    _activeKind = kind;
    if (kind != null) _requested.add(kind);
    _kick();
  }

  void requestKinds(Iterable<RuleKind> kinds) {
    resume();
    var pending = false;
    for (final kind in kinds) {
      _requested.add(kind);
      if (!_completed.contains(kind)) pending = true;
    }
    if (pending) _kick();
  }

  Future<void> ensureKind(RuleKind kind) {
    resume();
    _requested.add(kind);
    if (_completed.contains(kind)) return Future<void>.value();
    final waiter = _kindWaiters.putIfAbsent(kind, Completer<void>.new);
    _kick();
    return waiter.future;
  }

  Future<void> ensureLoaded() {
    resume();
    _requested.addAll(RuleKind.values);
    for (final kind in RuleKind.values) {
      if (!_completed.contains(kind)) {
        _kindWaiters.putIfAbsent(kind, Completer<void>.new);
      }
    }
    if (_allDone?.isCompleted ?? false) {
      _allDone = null;
    }
    final done = _allDone ??= Completer<void>();
    _kick();
    _completeIfDone();
    return done.future;
  }

  void pause() {
    _paused = true;
    _flushPending();
  }

  void resume() {
    if (!_paused) return;
    _paused = false;
    if (_resumeWaiters.isEmpty) return;
    final waiters = List<Completer<void>>.of(_resumeWaiters);
    _resumeWaiters.clear();
    for (final waiter in waiters) {
      if (!waiter.isCompleted) waiter.complete();
    }
  }

  Future<void> _whenResumed() {
    if (!_paused) return Future<void>.value();
    final waiter = Completer<void>();
    _resumeWaiters.add(waiter);
    return waiter.future;
  }

  void clear() {
    _cancelFlush();
    _pending.clear();
    _chunks.clear();
    _stats.clear();
    _hasAppScope.clear();
    _loadedThrough.clear();
    _completed.clear();
    state = _emptyRules();
  }

  void _kick() {
    if (_runner != null || !_hasPendingRequests()) return;
    final repository = _repository;
    if (repository == null) {
      _completeWithoutRepository();
      return;
    }
    final generation = _generation;
    _runner = _run(repository, generation).whenComplete(() {
      _runner = null;
      _completeIfDone();
      if (_hasPendingRequests()) _kick();
    });
  }

  Future<void> _run(RuleRepository repository, int generation) async {
    final cache = RuleListCache(repository);
    Map<int, String>? subscriptions;
    try {
      subscriptions = await repository.subscriptionNames();
    } catch (error) {
      debugPrint('rule subscription names failed: $error');
    }
    if (generation != _generation) return;
    RuleListCache? activeCache;
    int? instance;
    if (cache.enabled) {
      final state = await repository.readRuleListState();
      if (generation != _generation) return;
      if (state != null) {
        instance = state.instance;
        if (!state.dirty) {
          activeCache = cache;
        } else {
          final deleted = await cache.deleteAll();
          if (deleted) {
            await repository.clearRuleListDirty();
            if (!await repository.readRuleListDirty()) {
              activeCache = cache;
            }
          }
          if (generation != _generation) return;
        }
      }
    }
    while (generation == _generation) {
      final kind = _pickKind();
      if (kind == null) break;
      var completed = true;
      try {
        completed = await _loadKind(
          repository,
          kind,
          generation,
          activeCache,
          instance,
          subscriptions,
        );
      } catch (error) {
        debugPrint('rule list load failed for $kind: $error');
      }
      if (generation != _generation) return;
      if (!completed) continue;
      _flushPending();
      _completed.add(kind);
      _completeKindWaiter(kind);
    }
    if (activeCache != null && generation == _generation) {
      try {
        if (await repository.readRuleListDirty()) {
          await activeCache.deleteAll();
        }
      } catch (error) {
        debugPrint('rule cache dirty check failed: $error');
      }
    }
  }

  Future<bool> _loadKind(
    RuleRepository repository,
    RuleKind kind,
    int generation,
    RuleListCache? cache,
    int? instance,
    Map<int, String>? subscriptions,
  ) async {
    if (_shouldYield(kind)) return false;
    final watch = Stopwatch()..start();
    RuleListCacheReader? reader;
    var beforeId = _loadedThrough[kind];
    var validEnd = 0;
    int? cacheTail;
    var cacheHeaderValid = false;
    var cacheComplete = false;
    var aborted = false;
    if (cache != null && instance != null && subscriptions != null) {
      try {
        reader = await cache.openReader(
          kind,
          instance: instance,
          pageSize: _pageSize,
          subscriptions: subscriptions,
        );
      } catch (error) {
        debugPrint('rule cache open failed for $kind: $error');
      }
    }
    if (reader != null) {
      cacheHeaderValid = true;
      final cacheWatch = Stopwatch()..start();
      try {
        while (generation == _generation) {
          await _whenResumed();
          if (generation != _generation) break;
          if (_shouldYield(kind)) {
            aborted = true;
            break;
          }
          final page = await reader.nextPage();
          if (page == null) break;
          if (beforeId == null || page.lastId < beforeId) {
            _append(kind, page.rules);
            beforeId = page.lastId;
            _loadedThrough[kind] = page.lastId;
          }
          if (!page.more) cacheComplete = true;
          final elapsed = cacheWatch.elapsedMilliseconds;
          cacheWatch.reset();
          await Future<void>.delayed(
            Duration(milliseconds: (elapsed ~/ 2).clamp(1, 24)),
          );
        }
        if (reader.complete) cacheComplete = true;
      } catch (error) {
        debugPrint('rule cache replay failed for $kind: $error');
      } finally {
        validEnd = reader.validEnd;
        cacheTail = reader.lastId;
        await reader.close();
        reader = null;
      }
    }
    if (aborted) return false;
    if (cacheComplete || generation != _generation) return true;

    final canAppend = beforeId == null || cacheTail == beforeId;
    var writerCache = cache;
    if (!canAppend) {
      await cache?.deleteKind(kind);
      writerCache = null;
    }

    RuleListCacheWriter? writer;
    if (writerCache != null && instance != null && subscriptions != null) {
      try {
        writer = await writerCache.openWriter(
          kind,
          instance: instance,
          pageSize: _pageSize,
          truncateAt: cacheHeaderValid ? validEnd : 0,
          subscriptionIds: {
            for (final entry in subscriptions.entries) entry.value: entry.key,
          },
        );
      } catch (error) {
        debugPrint('rule cache writer open failed for $kind: $error');
      }
    }

    var complete = false;
    try {
      while (generation == _generation) {
        await ScrollActivityGate.whenIdleAsync();
        await _whenResumed();
        if (generation != _generation) return true;
        if (_shouldYield(kind)) {
          aborted = true;
          break;
        }
        watch
          ..reset()
          ..start();
        final page = await repository.loadKindPage(
          kind,
          beforeId: beforeId,
          limit: _pageSize,
          subscriptionNames: subscriptions,
        );
        if (page.isEmpty) {
          complete = true;
          break;
        }
        final global = <MockRule>[
          for (final rule in page)
            if (rule.appScope == null) rule,
        ];
        _append(kind, global);
        final pageLastId = int.tryParse(page.last.id);
        if (pageLastId != null) {
          _loadedThrough[kind] = pageLastId;
        }
        final more = page.length >= _pageSize;
        if (pageLastId != null && writer != null) {
          try {
            await writer.addPage(rules: global, lastId: pageLastId, more: more);
          } catch (error) {
            debugPrint('rule cache write failed for $kind: $error');
            await writer.close();
            writer = null;
          }
        }
        beforeId = pageLastId ?? beforeId;
        if (!more) {
          complete = true;
          break;
        }
        await _gentleDelay(watch);
      }
    } catch (error) {
      debugPrint('rule pages failed for $kind: $error');
    } finally {
      if (writer != null) {
        try {
          if (complete) await writer.finish();
        } catch (error) {
          debugPrint('rule cache finish failed for $kind: $error');
        }
        await writer.close();
      }
    }
    return !aborted;
  }

  Future<void> _gentleDelay(Stopwatch watch) async {
    final elapsed = watch.elapsedMilliseconds;
    watch.reset();
    final delay = (elapsed * 2).clamp(24, 220);
    await Future<void>.delayed(Duration(milliseconds: delay));
  }

  void _append(RuleKind kind, List<MockRule> page) {
    if (page.isEmpty) return;
    (_pending[kind] ??= <MockRule>[]).addAll(page);
    _flushTimer ??= Timer(_ruleFlushInterval, () {
      _flushTimer = null;
      _flushPending();
    });
  }

  void _flushPending() {
    if (_pending.isEmpty) return;
    final next = <RuleKind, List<MockRule>>{...state};
    for (final entry in _pending.entries) {
      final page = entry.value;
      if (page.isEmpty) continue;
      final kind = entry.key;
      var stats = _stats[kind] ?? const RuleListStats();
      var hasScoped = _hasAppScope[kind] ?? false;
      var total = stats.total;
      var enabled = stats.enabled;
      var custom = stats.custom;
      for (final rule in page) {
        total++;
        if (rule.enabled) enabled++;
        if (rule.source == RuleSource.user) custom++;
        if (rule.appScope != null) hasScoped = true;
      }
      stats = RuleListStats(total: total, enabled: enabled, custom: custom);
      _stats[kind] = stats;
      _hasAppScope[kind] = hasScoped;
      final chunks = [...?_chunks[kind], page];
      _chunks[kind] = chunks;
      next[kind] = RuleListChunks.fromChunks(chunks, stats, hasScoped);
    }
    _pending.clear();
    _cancelFlush();
    state = next;
  }

  void _cancelFlush() {
    _flushTimer?.cancel();
    _flushTimer = null;
  }

  RuleKind? _pickKind() {
    final active = _activeKind;
    final activePending =
        active != null &&
        _requested.contains(active) &&
        !_completed.contains(active);
    if (activePending) return active;
    for (final kind in _kindWaiters.keys) {
      if (_requested.contains(kind) && !_completed.contains(kind)) {
        return kind;
      }
    }
    if (active != null) return null;
    return _nextRequestedKind();
  }

  RuleKind? _nextRequestedKind() {
    for (final kind in RuleKind.values) {
      if (_requested.contains(kind) && !_completed.contains(kind)) {
        return kind;
      }
    }
    return null;
  }

  bool _shouldYield(RuleKind kind) {
    final active = _activeKind;
    if (active == null || active == kind) return false;
    return _requested.contains(active) && !_completed.contains(active);
  }

  bool _hasPendingRequests() =>
      _requested.any((kind) => !_completed.contains(kind));

  void _completeWithoutRepository() {
    _completed.addAll(_requested);
    for (final kind in List<RuleKind>.of(_kindWaiters.keys)) {
      _completeKindWaiter(kind);
    }
    _completeIfDone();
  }

  void _completeKindWaiter(RuleKind kind) {
    final waiter = _kindWaiters.remove(kind);
    if (waiter != null && !waiter.isCompleted) waiter.complete();
  }

  void _completeIfDone() {
    if (_runner != null) return;
    if (_requested.isEmpty) return;
    if (_hasPendingRequests()) return;
    final done = _allDone;
    if (done != null && !done.isCompleted) done.complete();
  }
}

final initialRulesProvider =
    NotifierProvider<InitialRulesNotifier, Map<RuleKind, List<MockRule>>>(
      InitialRulesNotifier.new,
    );

Map<RuleKind, List<MockRule>> _emptyRules() => {
  for (final kind in RuleKind.values) kind: const [],
};
