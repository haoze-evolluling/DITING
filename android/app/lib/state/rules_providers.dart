library;

import 'dart:async';

import 'package:diting_android/data/db/preset_whitelist.dart';
import 'package:diting_android/data/db/rule_dataset_providers.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/native/rule_test_bridge.dart';
import 'package:diting_android/data/rules/rule_search_index.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

bool isRuleProtected(
  MockRule rule, {
  required RuleKind kind,
  required bool allowPresetEditable,
}) =>
    kind == RuleKind.allow &&
    rule.source == RuleSource.preset &&
    !allowPresetEditable;

class RulesNotifier extends Notifier<Map<RuleKind, List<MockRule>>> {
  var _sequence = 0;

  var _hadInitialData = false;

  final Map<String, MockRule> _edited = <String, MockRule>{};

  final Set<String> _removed = <String>{};

  final Set<RuleKind> _touched = <RuleKind>{};

  final Map<RuleKind, List<MockRule>> _added = <RuleKind, List<MockRule>>{};

  final Map<RuleKind, List<MockRule>> _replaced = <RuleKind, List<MockRule>>{};

  final Map<RuleKind, ({List<MockRule> source, List<MockRule> base})>
  _baseCache = {};

  RuleRepository? get _repo => ref.read(ruleRepositoryProvider);

  Future<void> _awaitKind(RuleKind kind) =>
      ref.read(initialRulesProvider.notifier).ensureKind(kind);

  Future<void> ensureLoaded() =>
      ref.read(initialRulesProvider.notifier).ensureLoaded();

  void requestKind(RuleKind kind) =>
      ref.read(initialRulesProvider.notifier).requestKind(kind);

  void requestKinds(Iterable<RuleKind> kinds) =>
      ref.read(initialRulesProvider.notifier).requestKinds(kinds);

  void _refreshIndexes() {
    refreshRuleIndexesForCurrentMode(ref);
  }

  static String _key(RuleKind kind, String id) => '${kind.name}:$id';

  @override
  Map<RuleKind, List<MockRule>> build() {
    final initial = ref.watch(initialRulesProvider);
    final empty = initial.values.every((rules) => rules.isEmpty);
    if (empty && _hadInitialData) {
      _edited.clear();
      _removed.clear();
      _touched.clear();
      _added.clear();
      _replaced.clear();
      _baseCache.clear();
    }
    _hadInitialData = !empty;
    return _compose(initial);
  }

  Map<RuleKind, List<MockRule>> _compose(
    Map<RuleKind, List<MockRule>> initial,
  ) {
    final result = <RuleKind, List<MockRule>>{};
    for (final kind in RuleKind.values) {
      final source = _replaced[kind] ?? initial[kind] ?? const <MockRule>[];
      final cached = _baseCache[kind];
      final List<MockRule> base;
      if (cached != null && identical(cached.source, source)) {
        base = cached.base;
      } else {
        final scoped = source is RuleListChunks
            ? source.hasAppScope
            : source.any((rule) => rule.appScope != null);
        base = scoped
            ? [
                for (final rule in source)
                  if (rule.appScope == null) rule,
              ]
            : source;
        _baseCache[kind] = (source: source, base: base);
      }
      final added = _added[kind] ?? const <MockRule>[];
      if (added.isEmpty && !_touched.contains(kind)) {
        result[kind] = base;
        continue;
      }
      final seen = <String>{};
      final rules = <MockRule>[];
      void include(MockRule rule) {
        if (!seen.add(rule.id)) return;
        final key = _key(kind, rule.id);
        if (_removed.contains(key)) return;
        rules.add(_edited[key] ?? rule);
      }

      for (final rule in added) {
        include(rule);
      }
      for (final rule in base) {
        include(rule);
      }
      result[kind] = rules;
    }
    return result;
  }

  void _rebuildState() {
    state = _compose(ref.read(initialRulesProvider));
  }

  List<MockRule> rulesOf(RuleKind kind) => state[kind] ?? const [];

  void toggle(RuleKind kind, String id, bool enabled) {
    final current = rulesOf(kind).where((rule) => rule.id == id).firstOrNull;
    if (current != null) {
      _edited[_key(kind, id)] = _copy(current, enabled: enabled);
      _touched.add(kind);
    }
    _rebuildState();
    final repo = _repo;
    final dbId = int.tryParse(id);
    if (repo != null && dbId != null) {
      unawaited(repo.setEnabled(kind, dbId, enabled));
      _refreshIndexes();
    }
  }

  Future<bool> add(RuleKind kind, String pattern, {String? target}) async {
    await _awaitKind(kind);
    final trimmed = pattern.trim();
    if (trimmed.isEmpty) {
      return false;
    }
    if (rulesOf(kind).any((rule) => rule.pattern == trimmed)) {
      return false;
    }
    final repo = _repo;
    final created = repo != null
        ? await repo.add(kind, trimmed, target: target)
        : MockRule(
            id: '${kind.name}-user-${_sequence++}',
            pattern: trimmed,
            kind: kind,
            source: RuleSource.user,
            target: target,
          );
    _added[kind] = [created, ...?_added[kind]];
    _rebuildState();
    if (repo != null) {
      _refreshIndexes();
    }
    return true;
  }

  Future<void> edit(
    RuleKind kind,
    String id,
    String pattern, {
    String? target,
  }) async {
    final trimmed = pattern.trim();
    if (trimmed.isEmpty) {
      return;
    }
    final current = rulesOf(kind).where((rule) => rule.id == id).firstOrNull;
    final repo = _repo;
    final dbId = int.tryParse(id);
    if (repo != null && dbId != null) {
      await repo.update(
        kind,
        dbId,
        trimmed,
        target: target,
        promotePreset: current?.source == RuleSource.preset,
      );
      _refreshIndexes();
    }
    if (current != null) {
      _edited[_key(kind, id)] = MockRule(
        id: current.id,
        pattern: trimmed,
        kind: current.kind,
        source: current.source == RuleSource.preset
            ? RuleSource.user
            : current.source,
        enabled: current.enabled,
        important: current.important,
        group: current.group,
        subscriptionName: current.subscriptionName,
        target: target ?? current.target,
      );
      _touched.add(kind);
      _rebuildState();
    }
  }

  Future<void> remove(RuleKind kind, String id) async {
    await _awaitKind(kind);
    final repo = _repo;
    final dbId = int.tryParse(id);
    if (repo != null && dbId != null) {
      await repo.delete(kind, dbId);
      _refreshIndexes();
    }
    final key = _key(kind, id);
    _removed.add(key);
    _edited.remove(key);
    _touched.add(kind);
    _added[kind]?.removeWhere((rule) => rule.id == id);
    _rebuildState();
  }

  Future<int> clearCustom(RuleKind kind) async {
    await _awaitKind(kind);
    final repo = _repo;
    final removed = repo == null
        ? rulesOf(kind).where((rule) => rule.source == RuleSource.user).length
        : await repo.clearUser(kind);
    if (repo != null && removed > 0) {
      _refreshIndexes();
    }
    for (final rule in rulesOf(kind)) {
      if (rule.source == RuleSource.user) {
        final key = _key(kind, rule.id);
        _removed.add(key);
        _edited.remove(key);
        _touched.add(kind);
      }
    }
    _added[kind]?.removeWhere((rule) => rule.source == RuleSource.user);
    _rebuildState();
    return removed;
  }

  Future<int> resetPreset(RuleKind kind) async {
    await _awaitKind(kind);
    final repo = _repo;
    if (repo != null && kind == RuleKind.allow) {
      final content = await rootBundle.loadString(
        'assets/https_passthrough.txt',
      );
      final entries = parsePresetWhitelist(content);
      if (entries.isEmpty) {
        return 0;
      }
      final count = await repo.resetPresetWhitelist(entries);
      _refreshIndexes();
      _replaceKind(kind, await repo.loadKind(kind));
      return count;
    }
    final initial = {
      for (final rule in mockRulesOf(kind))
        if (rule.source == RuleSource.preset) rule.id: rule,
    };
    final kept = [
      for (final rule in rulesOf(kind))
        if (rule.source != RuleSource.preset) rule,
    ];
    _replaceKind(kind, [...kept, ...initial.values]);
    return initial.length;
  }

  Future<int> importRules(
    RuleKind kind,
    List<String> patterns, {
    String? target,
  }) async {
    await _awaitKind(kind);
    final existing = {for (final rule in rulesOf(kind)) rule.pattern};
    final repo = _repo;
    final added = <MockRule>[];
    for (final pattern in patterns) {
      final trimmed = pattern.trim();
      if (trimmed.isEmpty || !existing.add(trimmed)) {
        continue;
      }
      if (repo != null) {
        added.add(await repo.add(kind, trimmed, target: target));
      } else {
        added.add(
          MockRule(
            id: '${kind.name}-user-${_sequence++}',
            pattern: trimmed,
            kind: kind,
            source: RuleSource.user,
            target: target,
          ),
        );
      }
    }
    if (added.isEmpty) {
      return 0;
    }
    if (repo != null) {
      _refreshIndexes();
    }
    _added[kind] = [...added.reversed, ...?_added[kind]];
    _rebuildState();
    return added.length;
  }

  void _replaceKind(RuleKind kind, List<MockRule> rules) {
    final prefix = '${kind.name}:';
    _replaced[kind] = rules;
    _added[kind] = const <MockRule>[];
    _edited.removeWhere((key, _) => key.startsWith(prefix));
    _removed.removeWhere((key) => key.startsWith(prefix));
    _touched.remove(kind);
    _rebuildState();
  }
}

MockRule _copy(MockRule rule, {bool? enabled}) => MockRule(
  id: rule.id,
  pattern: rule.pattern,
  kind: rule.kind,
  source: rule.source,
  enabled: enabled ?? rule.enabled,
  important: rule.important,
  group: rule.group,
  subscriptionName: rule.subscriptionName,
  target: rule.target,
);

final rulesProvider =
    NotifierProvider<RulesNotifier, Map<RuleKind, List<MockRule>>>(
      RulesNotifier.new,
    );

final rulesOfKindProvider = Provider.family<List<MockRule>, RuleKind>(
  (ref, kind) => ref.watch(rulesProvider)[kind] ?? const [],
);

@immutable
class RuleListFilter {
  const RuleListFilter({required this.kind, this.source, this.query = ''});

  final RuleKind kind;

  final RuleSourceFilter source;

  final String query;

  @override
  bool operator ==(Object other) =>
      other is RuleListFilter &&
      other.kind == kind &&
      other.source == source &&
      other.query == query;

  @override
  int get hashCode => Object.hash(kind, source, query);
}

final ruleSearchIndexProvider = Provider.family<RuleSearchIndex, RuleKind>((
  ref,
  kind,
) {
  final rules = ref.watch(rulesOfKindProvider(kind));
  final index = RuleSearchIndex(
    () => [
      for (final rule in rules) (pattern: rule.pattern, target: rule.target),
    ],
  );
  ref.onDispose(index.dispose);
  return index;
});

final ruleKindSummaryProvider = Provider.family<RuleListStats, RuleKind>((
  ref,
  kind,
) {
  final rules = ref.watch(rulesOfKindProvider(kind));
  if (rules is RuleListChunks) return rules.stats;
  var total = 0;
  var enabled = 0;
  var custom = 0;
  for (final rule in rules) {
    total++;
    if (rule.enabled) enabled++;
    if (rule.source == RuleSource.user) custom++;
  }
  return RuleListStats(total: total, enabled: enabled, custom: custom);
});

final filteredRulesProvider = Provider.family<List<MockRule>, RuleListFilter>((
  ref,
  filter,
) {
  final rules = ref.watch(rulesOfKindProvider(filter.kind));
  final source = filter.source;
  final query = filter.query;
  if (query.isEmpty) {
    if (source == null) return rules;
    return [
      for (final rule in rules)
        if (rule.source == source) rule,
    ];
  }
  final hits = ref.watch(ruleSearchIndexProvider(filter.kind)).match(query);
  return [
    for (final index in hits)
      if (source == null || rules[index].source == source) rules[index],
  ];
}, isAutoDispose: true);

@immutable
class RuleListTally {
  const RuleListTally({
    required this.total,
    required this.enabled,
    required this.custom,
    required this.matched,
    required this.matchedEnabled,
  });

  final int total;
  final int enabled;
  final int custom;

  final int matched;
  final int matchedEnabled;

  @override
  bool operator ==(Object other) =>
      other is RuleListTally &&
      other.total == total &&
      other.enabled == enabled &&
      other.custom == custom &&
      other.matched == matched &&
      other.matchedEnabled == matchedEnabled;

  @override
  int get hashCode =>
      Object.hash(total, enabled, custom, matched, matchedEnabled);
}

final ruleListTallyProvider = Provider.family<RuleListTally, RuleListFilter>((
  ref,
  filter,
) {
  final summary = ref.watch(ruleKindSummaryProvider(filter.kind));
  var matchedEnabled = 0;
  final matched = ref.watch(filteredRulesProvider(filter));
  for (final rule in matched) {
    if (rule.enabled) {
      matchedEnabled++;
    }
  }
  return RuleListTally(
    total: summary.total,
    enabled: summary.enabled,
    custom: summary.custom,
    matched: matched.length,
    matchedEnabled: matchedEnabled,
  );
}, isAutoDispose: true);

class AllowPresetEditableNotifier extends Notifier<bool> {
  @override
  bool build() => false;

  void set(bool value) => state = value;
}

final allowPresetEditableProvider =
    NotifierProvider<AllowPresetEditableNotifier, bool>(
      AllowPresetEditableNotifier.new,
    );

typedef RuleSourceFilter = RuleSource?;

class RuleLineParseResult {
  const RuleLineParseResult({
    required this.accepted,
    required this.duplicated,
    required this.rejected,
  });

  final List<String> accepted;
  final List<String> duplicated;
  final List<String> rejected;
}

RuleLineParseResult parseRuleLines(
  String text, {
  Set<String> existing = const {},
}) {
  final accepted = <String>[];
  final duplicated = <String>[];
  final rejected = <String>[];
  final seen = <String>{};
  for (final raw in text.split('\n')) {
    final line = raw.trim();
    if (line.isEmpty) {
      continue;
    }
    if (line.contains('#@#')) {
      rejected.add(line);
      continue;
    }
    if (existing.contains(line) || !seen.add(line)) {
      duplicated.add(line);
      continue;
    }
    accepted.add(line);
  }
  return RuleLineParseResult(
    accepted: accepted,
    duplicated: duplicated,
    rejected: rejected,
  );
}

final ruleTestBridgeProvider = Provider<RuleTestBridge>(
  (ref) => RuleTestBridge(),
);
