library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/mirror_template_repository.dart';
import 'package:diting_android/data/db/rule_dataset_providers.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/db/rule_version_repository.dart';
import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/rule_test_bridge.dart';
import 'package:diting_android/data/native/rules_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/rules/rule_importer.dart';
import 'package:diting_android/data/rules/rule_parser.dart';
import 'package:diting_android/data/rules/rust_rule_version_core.dart';
import 'package:diting_android/data/subscriptions/subscription_url.dart';
import 'package:diting_android/data/vpn/block_response_settings.dart';
import 'package:diting_android/state/auto_update_providers.dart';
import 'package:diting_android/state/auto_update_runner.dart';
import 'package:diting_android/state/ca_inspection_providers.dart';
import 'package:diting_android/state/global_mirror_providers.dart';
import 'package:diting_android/state/rules_providers.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/qr_matrix.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

RuleKind _kindOf(Object? raw) => switch (raw) {
  'allow' => RuleKind.allow,
  'rewrite' => RuleKind.rewrite,
  _ => RuleKind.block,
};

int? _intOf(Object? raw) => (raw as num?)?.toInt();
String _stringOf(Object? raw) => raw is String ? raw : '';
bool _boolOf(Object? raw) => raw == true;

Map<String, Object?> _rulePayload(MockRule rule) => <String, Object?>{
  'id': rule.id,
  'pattern': rule.pattern,
  'target': rule.target,
  'source': rule.source.name,
  'enabled': rule.enabled,
  'important': rule.important,
  'group': rule.group,
  'subscriptionName': rule.subscriptionName,
};

Map<String, Object?> _entryPayload(SubscriptionEntry entry) {
  final record = entry.record;
  return <String, Object?>{
    'id': entry.id,
    'name': entry.name,
    'url': entry.url,
    'enabled': entry.enabled,
    'ruleCount': entry.ruleCount,
    'sourceType': record.sourceType.name,
    'importState': record.importState.name,
    'importError': entry.importError,
    'consecutiveFailureCount': entry.consecutiveFailureCount,
    'lastUpdated': entry.lastUpdated,
    'lastAttemptAt': entry.lastAttemptAt,
    'isRemote': entry.isRemote,
    'isFailed': entry.isFailed,
    'isImporting': entry.isImporting,
    'health': entry.health.name,
    'groupId': record.groupId,
    'groupName': entry.groupName,
    'groupKey': entry.groupKey,
    'mirrorTemplate': record.mirrorTemplate,
    'mirrorFallback': record.mirrorFallback,
  };
}

Map<String, Object?> _groupPayload(SubscriptionGroupRecord group) =>
    <String, Object?>{
      'id': group.id,
      'name': group.name,
      'autoUpdateEnabled': group.autoUpdateEnabled,
    };

Map<String, Object?> _updatePayload(SubscriptionUpdateState update) =>
    <String, Object?>{
      'updatingIds': update.updatingIds.toList(),
      'updatingAll': update.updatingAll,
      'progress': update.progress,
      'currentIndex': update.currentIndex,
      'totalCount': update.totalCount,
      'progressVisible': update.progressVisible,
      'cardProgressId': update.cardProgressId,
      'cardProgress': update.cardProgress,
      'cardProgressVisible': update.cardProgressVisible,
      'lastMessage': update.lastMessage,
    };

Map<String, Object?> _templatePayload(MirrorTemplateRecord row) =>
    <String, Object?>{
      'id': row.id,
      'name': row.name,
      'template': row.template,
    };

List<Map<String, Object?>> _rulesPayload(ProviderContainer container, RuleKind kind) => [
  for (final rule in container.read(rulesOfKindProvider(kind))) _rulePayload(rule),
];

Future<bool> _confirmLarge(ProviderContainer container, int byteLength) =>
    container.read(rulesPagesBridgeProvider).confirmLarge(byteLength);

Future<Map<String, Object?>> _rulesLoad(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final kind = _kindOf(args['kind']);
  await container.read(initialRulesProvider.notifier).ensureKind(kind);
  return <String, Object?>{
    'rules': _rulesPayload(container, kind),
    'allowPresetEditable': container.read(allowPresetEditableProvider),
  };
}

Future<Map<String, Object?>> _rulesMutation(
  ProviderContainer container,
  RuleKind kind,
  Future<Object?> Function() mutate,
) async {
  final result = await mutate();
  return <String, Object?>{
    'result': result,
    'rules': _rulesPayload(container, kind),
  };
}

Future<Map<String, Object?>> _subscriptionsLoad(ProviderContainer container) async {
  final entries = await container.read(subscriptionEntriesProvider.future);
  final groups = await container.read(subscriptionGroupsProvider.future);
  final update = container.read(subscriptionUpdateProvider);
  return <String, Object?>{
    'entries': [for (final entry in entries) _entryPayload(entry)],
    'groups': [for (final group in groups) _groupPayload(group)],
    'groupFilter': container.read(subscriptionGroupFilterProvider),
    'update': _updatePayload(update),
  };
}

Future<Map<String, Object?>> _subscriptionEditLoad(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final id = _intOf(args['subscriptionId']);
  final entries = await container.read(subscriptionEntriesProvider.future);
  SubscriptionEntry? entry;
  for (final item in entries) {
    if (item.id == id) {
      entry = item;
      break;
    }
  }
  List<SubscriptionGroupRecord> groups = const [];
  List<MirrorTemplateRecord> templates = const [];
  try {
    groups = await container.read(subscriptionGroupsProvider.future);
  } catch (_) {}
  try {
    templates = await container.read(mirrorTemplatesProvider.future);
  } catch (_) {}
  return <String, Object?>{
    'entry': entry == null ? null : _entryPayload(entry),
    'groups': [for (final group in groups) _groupPayload(group)],
    'templates': [for (final row in templates) _templatePayload(row)],
  };
}

Future<Map<String, Object?>> _otherModeLoad(ProviderContainer container) async {
  final dataSet = container.read(otherModeDataSetProvider);
  try {
    final entries = await container.read(otherModeSubscriptionsProvider.future);
    final current = await container.read(subscriptionEntriesProvider.future);
    final currentKeys = {
      for (final entry in current) subscriptionEntryKey(entry.record),
    };
    return <String, Object?>{
      'mode': dataSet.name,
      'entries': [for (final entry in entries) _entryPayload(entry)],
      'currentKeys': currentKeys.toList(),
      'error': null,
    };
  } catch (error) {
    return <String, Object?>{
      'mode': dataSet.name,
      'entries': const <Object?>[],
      'currentKeys': const <Object?>[],
      'error': presentAppError(error, domain: 'DB', source: 'mode_subscriptions'),
    };
  }
}

Future<Map<String, Object?>> _importOtherMode(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final urls = {
    for (final raw in (args['urls'] as List? ?? const [])) '$raw',
  };
  final all = await container.read(otherModeSubscriptionsProvider.future);
  final current = await container.read(subscriptionEntriesProvider.future);
  final currentKeys = {
    for (final entry in current) subscriptionEntryKey(entry.record),
  };
  final chosen = [
    for (final entry in all)
      if (urls.contains(subscriptionEntryKey(entry.record)) &&
          !currentKeys.contains(subscriptionEntryKey(entry.record)))
        entry,
  ];
  if (chosen.isEmpty) {
    return <String, Object?>{
      'ok': false,
      'error': currentL10n.subsOtherModeNoneSelected,
    };
  }
  try {
    final result = await container
        .read(subscriptionModeImporterProvider)
        .importEntries(chosen);
    return <String, Object?>{
      'ok': true,
      'ids': result.ids,
      'skipped': result.skipped,
    };
  } catch (error) {
    return <String, Object?>{
      'ok': false,
      'error': presentAppError(error, domain: 'RU', source: 'mode_import'),
    };
  }
}

Future<Map<String, Object?>> _versionsLoad(ProviderContainer container) async {
  try {
    final entries = await container.read(subscriptionEntriesProvider.future);
    bool available;
    try {
      available = await container.read(ruleVersionRepositoryProvider.future) != null;
    } catch (_) {
      available = false;
    }
    return <String, Object?>{
      'entries': [for (final entry in entries) _entryPayload(entry)],
      'available': available,
      'error': null,
    };
  } catch (_) {
    return <String, Object?>{
      'entries': const <Object?>[],
      'available': false,
      'error': currentL10n.ruleVersionsUnavailable,
    };
  }
}

Future<Map<String, Object?>> _versionsHistory(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final id = _intOf(args['subscriptionId']) ?? 0;
  try {
    final repository = await container.read(ruleVersionRepositoryProvider.future);
    if (repository == null) {
      return <String, Object?>{'available': false, 'versions': const <Object?>[]};
    }
    final history = await repository.history('sub_$id', limit: 10);
    return <String, Object?>{
      'available': true,
      'versions': [
        for (final version in history)
          <String, Object?>{
            'id': version.id,
            'hash': version.hash,
            'ruleCount': version.ruleCount,
            'createdAt': version.createdAt,
          },
      ],
    };
  } catch (_) {
    return <String, Object?>{'available': false, 'versions': const <Object?>[]};
  }
}

Future<Map<String, Object?>> _versionsCompare(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final subscriptionId = _intOf(args['subscriptionId']) ?? 0;
  final currentId = _intOf(args['currentId']);
  final otherId = _intOf(args['otherId']);
  try {
    final repository = await container.read(ruleVersionRepositoryProvider.future);
    if (repository == null) {
      return <String, Object?>{'error': currentL10n.ruleVersionsUnavailable};
    }
    final history = await repository.history('sub_$subscriptionId', limit: 10);
    StoredRuleVersion? current;
    StoredRuleVersion? other;
    for (final version in history) {
      if (version.id == currentId) current = version;
      if (version.id == otherId) other = version;
    }
    if (current == null || other == null) {
      return <String, Object?>{'error': currentL10n.ruleVersionsUnavailable};
    }
    final diff = RustRuleVersionCore.instance.diff(other.rules, current.rules);
    return <String, Object?>{
      'addedCount': diff.addedCount,
      'removedCount': diff.removedCount,
      'added': diff.added.take(50).toList(),
      'removed': diff.removed.take(50).toList(),
    };
  } catch (error) {
    return <String, Object?>{
      'error': presentAppError(error, domain: 'RU', source: 'rule_versions'),
    };
  }
}

Future<Map<String, Object?>> _versionsRollback(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final subscriptionId = _intOf(args['subscriptionId']) ?? 0;
  final versionId = _intOf(args['versionId']);
  try {
    final entries = await container.read(subscriptionEntriesProvider.future);
    SubscriptionEntry? entry;
    for (final item in entries) {
      if (item.id == subscriptionId) {
        entry = item;
        break;
      }
    }
    final repository = await container.read(ruleVersionRepositoryProvider.future);
    if (entry == null || repository == null) {
      return <String, Object?>{'ok': false, 'error': currentL10n.ruleVersionsUnavailable};
    }
    final history = await repository.history('sub_$subscriptionId', limit: 10);
    StoredRuleVersion? version;
    for (final item in history) {
      if (item.id == versionId) {
        version = item;
        break;
      }
    }
    if (version == null) {
      return <String, Object?>{'ok': false, 'error': currentL10n.ruleVersionsUnavailable};
    }
    final importer = await container.read(ruleImporterProvider.future);
    if (importer == null) {
      throw StateError(currentL10n.ruleVersionsUnavailable);
    }
    final source = subscriptionSourceTag(entry.id);
    final staging = subscriptionStagingTag(entry.id);
    final stream = streamParseCategorized(version.rules.join('\n'));
    await importer.removeRulesBySource(staging);
    try {
      for (var chunk = stream.next(); chunk != null; chunk = stream.next()) {
        if (chunk.isEmpty) continue;
        await importer.import(chunk, source: staging, enabled: entry.enabled);
      }
      await importer.commitStaging(staging, source, enabled: entry.enabled);
    } catch (_) {
      try {
        await importer.removeRulesBySource(staging);
      } catch (_) {}
      rethrow;
    } finally {
      stream.dispose();
    }
    await repository.recordVersion(
      groupId: source,
      hash: version.hash,
      ruleCount: version.ruleCount,
      rules: version.rules,
    );
    final subscriptions = await container.read(subscriptionRepositoryProvider.future);
    await subscriptions?.markImported(
      entry.id,
      ruleCount: version.ruleCount,
      lastUpdated: DateTime.now().millisecondsSinceEpoch,
      etag: null,
      lastModified: null,
      ruleSetHash: version.hash,
    );
    scheduleRuleIndexRefresh(container.read(activeDataSetProvider).ruleIndex);
    container.read(subscriptionRevisionProvider.notifier).bump();
    return <String, Object?>{'ok': true};
  } catch (error) {
    return <String, Object?>{
      'ok': false,
      'error': presentAppError(error, domain: 'RU', source: 'rule_rollback'),
    };
  }
}

String _nextUpdateText(
  AppL10n l10n,
  bool enabled,
  AutoUpdateSettings settings,
  List<SubscriptionRecord>? candidates,
) {
  if (!enabled) return l10n.autoUpdateDisabled;
  if (candidates == null) return l10n.autoUpdateReadingSubs;
  if (candidates.isEmpty) return l10n.autoUpdateNoCandidates;
  final now = DateTime.now().millisecondsSinceEpoch;
  final due = settings.plan.nextDueAt(candidates, now);
  if (due == null) return l10n.autoUpdateNoSubscriptions;
  if (due <= now) return l10n.autoUpdateDueNow;
  final when = DateTime.fromMillisecondsSinceEpoch(due);
  final remaining = due - now;
  final hours = remaining ~/ 3600000;
  final minutes = (remaining % 3600000) ~/ 60000;
  final left = hours > 0
      ? l10n.autoUpdateRemainingHours(hours, minutes)
      : l10n.autoUpdateRemainingMinutes(minutes);
  String two(int value) => value.toString().padLeft(2, '0');
  final moment = l10n.autoUpdateMoment(
    when.month,
    when.day,
    '${two(when.hour)}:${two(when.minute)}',
  );
  return l10n.autoUpdateNextAt(moment, left);
}

Future<Map<String, Object?>> _autoUpdateLoad(ProviderContainer container) async {
  final settings = container.read(autoUpdateSettingsProvider);
  final groups = await container.read(autoUpdateGroupsProvider.future);
  final candidates = await container.read(autoUpdatableSubscriptionsProvider.future);
  final lastRun = container.read(autoUpdateLastRunProvider);
  final l10n = currentL10n;
  final lastText = lastRun == null
      ? l10n.autoUpdateNoRunYet
      : '${lastRun.summary ?? ''}${l10n.autoUpdateRunCount(lastRun.ranCount)}';
  return <String, Object?>{
    'enabled': settings.enabled,
    'intervalHours': settings.intervalHours,
    'schedule': settings.schedule.storageValue,
    'timeMinutes': settings.timeMinutes,
    'isCustom': settings.isCustom,
    'groups': [for (final group in groups) _groupPayload(group)],
    'nextText': _nextUpdateText(l10n, settings.enabled, settings, candidates),
    'lastText': lastText,
    'presetHours': LegacySettings.subscriptionAutoUpdatePresetHours,
    'minInterval': LegacySettings.minSubscriptionAutoUpdateIntervalHours,
    'maxInterval': LegacySettings.maxSubscriptionAutoUpdateIntervalHours,
  };
}

Future<Map<String, Object?>> _mirrorTemplatesLoad(ProviderContainer container) async {
  final mirror = container.read(globalMirrorProvider);
  try {
    final templates = await container.read(mirrorTemplatesProvider.future);
    return <String, Object?>{
      'hasError': false,
      'templates': [for (final row in templates) _templatePayload(row)],
      'globalEnabled': mirror.enabled,
      'globalTemplate': mirror.template,
    };
  } catch (_) {
    return <String, Object?>{
      'hasError': true,
      'templates': const <Object?>[],
      'globalEnabled': mirror.enabled,
      'globalTemplate': mirror.template,
    };
  }
}

Future<Map<String, Object?>> _ruleControlLoad(ProviderContainer container) async {
  try {
    await container.read(caCertificateStateProvider.future);
  } catch (_) {}
  final settings = container.read(legacySettingsProvider);
  final withTunnel = container.read(workModeProvider).hasTunnelFeatures;
  final domainRules = settings.dataset.domainRulesEnabled;
  final blockMode = BlockResponseMode.fromStorage(
    settings.dataset.blockResponseModeRaw,
  );
  final caReady = container.read(caReadyProvider);
  final inspectionApps = settings.httpInspectionPackages;
  return <String, Object?>{
    'domainRules': domainRules,
    'withTunnel': withTunnel,
    'caReady': caReady,
    'httpInspectionEnabled': settings.httpInspectionEnabled,
    'addressRulesEnabled': settings.addressRulesEnabled,
    'inspectionAppsCount': inspectionApps.length,
    'dynamicBlockEnabled': settings.dataset.dynamicBlockEnabled,
    'blockMode': blockMode.storageValue,
  };
}

Future<Map<String, Object?>> _blockResponseLoad(ProviderContainer container) async {
  final settings = container.read(legacySettingsProvider);
  final mode = BlockResponseMode.fromStorage(settings.dataset.blockResponseModeRaw);
  final policy = DynamicBlockPolicy.read(settings.dataset);
  return <String, Object?>{
    'mode': mode.storageValue,
    'enabled': policy.enabled,
    'threshold': policy.requestThreshold,
    'window': policy.windowSeconds,
    'duration': policy.nxDomainDurationSeconds,
  };
}

Future<Map<String, Object?>> _ruleTestCheck(
  ProviderContainer container,
  Map<String, Object?> args,
) async {
  final domain = _stringOf(args['domain']).trim();
  final qtype = _intOf(args['qtype']) ?? 1;
  try {
    final result = await container
        .read(ruleTestBridgeProvider)
        .check(
          domain: domain,
          qtype: qtype,
          dataset: container.read(workModeProvider).ruleDataset,
        );
    final rewrite = result.rewrite;
    return <String, Object?>{
      'action': result.action.name,
      'blocked': result.blocked,
      'reason': result.reason,
      'rewrite': rewrite == null
          ? null
          : <String, Object?>{
              'cname': rewrite.cname,
              'ip4': rewrite.ip4,
              'ip6': rewrite.ip6,
            },
    };
  } on RuleTestException {
    return <String, Object?>{'error': currentL10n.ruleTestFailed};
  } catch (_) {
    return <String, Object?>{'error': currentL10n.ruleTestFailed};
  }
}

Future<Map<String, Object?>> _qrMatrix(Map<String, Object?> args) async {
  final data = _stringOf(args['data']);
  final matrix = QrMatrix.encode(data);
  if (matrix == null) {
    return <String, Object?>{'size': 0, 'rows': const <String>[]};
  }
  final rows = <String>[];
  for (var y = 0; y < matrix.size; y++) {
    final buffer = StringBuffer();
    for (var x = 0; x < matrix.size; x++) {
      buffer.write(matrix.isDark(y, x) ? '1' : '0');
    }
    rows.add(buffer.toString());
  }
  return <String, Object?>{'size': matrix.size, 'rows': rows};
}

/// 处理原生「规则与订阅」Activity 发起的请求。
Future<Map<String, Object?>> handleRulesPagesRequest(
  ProviderContainer container,
  String method,
  Map<String, Object?> args,
) async {
  switch (method) {
    case 'rules.load':
      return _rulesLoad(container, args);
    case 'rules.setAllowPresetEditable':
      container
          .read(allowPresetEditableProvider.notifier)
          .set(_boolOf(args['value']));
      return <String, Object?>{'ok': true};
    case 'rules.toggle':
      final kind = _kindOf(args['kind']);
      container
          .read(rulesProvider.notifier)
          .toggle(kind, _stringOf(args['id']), _boolOf(args['enabled']));
      return <String, Object?>{
        'ok': true,
        'rules': _rulesPayload(container, kind),
      };
    case 'rules.add':
      final kind = _kindOf(args['kind']);
      return _rulesMutation(container, kind, () async {
        return container
            .read(rulesProvider.notifier)
            .add(
              kind,
              _stringOf(args['pattern']),
              target: args['target'] as String?,
            );
      });
    case 'rules.edit':
      final kind = _kindOf(args['kind']);
      return _rulesMutation(container, kind, () async {
        await container
            .read(rulesProvider.notifier)
            .edit(
              kind,
              _stringOf(args['id']),
              _stringOf(args['pattern']),
              target: args['target'] as String?,
            );
        return true;
      });
    case 'rules.remove':
      final kind = _kindOf(args['kind']);
      return _rulesMutation(container, kind, () async {
        await container
            .read(rulesProvider.notifier)
            .remove(kind, _stringOf(args['id']));
        return true;
      });
    case 'rules.clearCustom':
      final kind = _kindOf(args['kind']);
      return _rulesMutation(container, kind, () async {
        return container.read(rulesProvider.notifier).clearCustom(kind);
      });
    case 'rules.resetPreset':
      final kind = _kindOf(args['kind']);
      return _rulesMutation(container, kind, () async {
        return container.read(rulesProvider.notifier).resetPreset(kind);
      });
    case 'rules.import':
      final kind = _kindOf(args['kind']);
      final patterns = [
        for (final raw in (args['patterns'] as List? ?? const [])) '$raw',
      ];
      return _rulesMutation(container, kind, () async {
        return container
            .read(rulesProvider.notifier)
            .importRules(kind, patterns);
      });
    case 'ruleControl.load':
      return _ruleControlLoad(container);
    case 'ruleControl.setDomainRulesEnabled':
      container
          .read(legacySettingsProvider)
          .dataset
          .setDomainRulesEnabled(_boolOf(args['value']));
      container.read(legacySettingsRevisionProvider.notifier).bump();
      return <String, Object?>{'ok': true};
    case 'blockResponse.load':
      return _blockResponseLoad(container);
    case 'blockResponse.setMode':
      container
          .read(legacySettingsProvider)
          .dataset
          .setBlockResponseModeRaw(_stringOf(args['mode']));
      container.read(legacySettingsRevisionProvider.notifier).bump();
      return <String, Object?>{'ok': true};
    case 'blockResponse.setEnabled':
      final settings = container.read(legacySettingsProvider);
      final policy = DynamicBlockPolicy.read(settings.dataset);
      policy.copyWith(enabled: _boolOf(args['enabled'])).write(settings.dataset);
      container.read(legacySettingsRevisionProvider.notifier).bump();
      return <String, Object?>{'ok': true};
    case 'blockResponse.setPolicy':
      final settings = container.read(legacySettingsProvider);
      DynamicBlockPolicy(
        enabled: _boolOf(args['enabled']),
        requestThreshold: _intOf(args['threshold']) ?? 3,
        windowSeconds: _intOf(args['window']) ?? 60,
        nxDomainDurationSeconds: _intOf(args['duration']) ?? 600,
      ).write(settings.dataset);
      container.read(legacySettingsRevisionProvider.notifier).bump();
      return <String, Object?>{'ok': true};
    case 'ruleTest.check':
      return _ruleTestCheck(container, args);
    case 'subs.load':
      return _subscriptionsLoad(container);
    case 'subs.updateState':
      return _updatePayload(container.read(subscriptionUpdateProvider));
    case 'subs.updateOne':
      final id = _intOf(args['id']) ?? 0;
      final updater = container.read(subscriptionUpdateProvider.notifier);
      await updater.updateOne(
        id,
        confirmLarge: (_, byteLength) => _confirmLarge(container, byteLength),
      );
      final update = container.read(subscriptionUpdateProvider);
      return <String, Object?>{
        'update': _updatePayload(update),
        'lastMessage': update.lastMessage,
      };
    case 'subs.updateAll':
      final entries = await container.read(subscriptionEntriesProvider.future);
      final targets = [
        for (final entry in entries)
          if (entry.enabled && entry.isRemote) entry,
      ];
      if (targets.isEmpty) {
        return <String, Object?>{
          'empty': true,
          'lastMessage': currentL10n.subsNothingToUpdate,
        };
      }
      final updater = container.read(subscriptionUpdateProvider.notifier);
      await updater.updateAll(
        targets,
        confirmLarge: (_, byteLength) => _confirmLarge(container, byteLength),
      );
      final update = container.read(subscriptionUpdateProvider);
      return <String, Object?>{
        'empty': false,
        'update': _updatePayload(update),
        'lastMessage': update.lastMessage,
      };
    case 'subs.updateIds':
      final ids = [
        for (final raw in (args['ids'] as List? ?? const []))
          if (raw is num) raw.toInt(),
      ];
      final updater = container.read(subscriptionUpdateProvider.notifier);
      await updater.updateIds(
        ids,
        confirmLarge: (_, byteLength) => _confirmLarge(container, byteLength),
      );
      final update = container.read(subscriptionUpdateProvider);
      return <String, Object?>{
        'update': _updatePayload(update),
        'lastMessage': update.lastMessage,
      };
    case 'subs.setEnabled':
      await container
          .read(subscriptionActionsProvider)
          .setEnabled(_intOf(args['id']) ?? 0, _boolOf(args['enabled']));
      return <String, Object?>{'ok': true};
    case 'subs.rename':
      await container
          .read(subscriptionActionsProvider)
          .rename(_intOf(args['id']) ?? 0, _stringOf(args['name']));
      return <String, Object?>{'ok': true};
    case 'subs.remove':
      await container
          .read(subscriptionActionsProvider)
          .remove(_intOf(args['id']) ?? 0);
      return <String, Object?>{'ok': true};
    case 'subs.createGroup':
      final id = await container
          .read(subscriptionActionsProvider)
          .createGroup(_stringOf(args['name']));
      return <String, Object?>{'id': id};
    case 'subs.renameGroup':
      final ok = await container
          .read(subscriptionActionsProvider)
          .renameGroup(_intOf(args['id']) ?? 0, _stringOf(args['name']));
      return <String, Object?>{'ok': ok};
    case 'subs.deleteGroup':
      await container
          .read(subscriptionActionsProvider)
          .deleteGroup(_intOf(args['id']) ?? 0);
      return <String, Object?>{'ok': true};
    case 'subs.add':
      final sourceType = _stringOf(args['sourceType']) == 'local'
          ? SubscriptionSourceType.local
          : SubscriptionSourceType.remote;
      final result = await container
          .read(subscriptionActionsProvider)
          .add(
            name: _stringOf(args['name']),
            url: _stringOf(args['url']),
            groupId: _intOf(args['groupId']),
            mirrorTemplate: args['mirrorTemplate'] as String?,
            mirrorFallback: args['mirrorFallback'] != false,
            sourceType: sourceType,
          );
      return switch (result) {
        AddSubscriptionOk(:final id) => <String, Object?>{'ok': true, 'id': id},
        AddSubscriptionFailure(:final message) => <String, Object?>{
          'ok': false,
          'error': message,
        },
      };
    case 'subs.edit':
      final result = await container
          .read(subscriptionActionsProvider)
          .edit(
            _intOf(args['id']) ?? 0,
            name: _stringOf(args['name']),
            url: _stringOf(args['url']),
            groupId: _intOf(args['groupId']),
            mirrorTemplate: args['mirrorTemplate'] as String?,
            mirrorFallback: args['mirrorFallback'] != false,
          );
      return switch (result) {
        EditSubscriptionOk(:final needsReimport) => <String, Object?>{
          'ok': true,
          'needsReimport': needsReimport,
        },
        EditSubscriptionFailure(:final message) => <String, Object?>{
          'ok': false,
          'error': message,
        },
      };
    case 'subs.edit.load':
      return _subscriptionEditLoad(container, args);
    case 'subs.otherMode.load':
      return _otherModeLoad(container);
    case 'subs.importOtherMode':
      return _importOtherMode(container, args);
    case 'subs.validateUrl':
      return <String, Object?>{'error': validateSubscriptionUrl(_stringOf(args['url']))};
    case 'subs.extractName':
      return <String, Object?>{'name': extractNameFromUrl(_stringOf(args['url']))};
    case 'subs.mirrorPreview':
      try {
        final preview = buildMirrorUrl(
          _stringOf(args['template']),
          _stringOf(args['url']),
        );
        return <String, Object?>{'url': preview};
      } on FormatException {
        return <String, Object?>{'url': null};
      }
    case 'subs.qrMatrix':
      return _qrMatrix(args);
    case 'subs.fileError':
      return <String, Object?>{
        'error': presentNativeError(
          PlatformException(code: _stringOf(args['code'])),
          domain: 'CF',
          source: 'document_picker',
        ),
      };
    case 'subs.versions.load':
      return _versionsLoad(container);
    case 'subs.versions.history':
      return _versionsHistory(container, args);
    case 'subs.versions.compare':
      return _versionsCompare(container, args);
    case 'subs.versions.rollback':
      return _versionsRollback(container, args);
    case 'subs.autoUpdate.load':
      return _autoUpdateLoad(container);
    case 'subs.autoUpdate.setEnabled':
      container
          .read(autoUpdateActionsProvider)
          .setEnabled(_boolOf(args['enabled']));
      return <String, Object?>{'ok': true};
    case 'subs.autoUpdate.setIntervalHours':
      final ok = container
          .read(autoUpdateActionsProvider)
          .setIntervalHours(_intOf(args['hours']) ?? 0);
      return <String, Object?>{'ok': ok};
    case 'subs.autoUpdate.setTimedSchedule':
      final schedule = AutoUpdateSchedule.fromStorage(_stringOf(args['schedule']));
      container
          .read(autoUpdateActionsProvider)
          .setTimedSchedule(schedule, _intOf(args['timeMinutes']) ?? 0);
      return <String, Object?>{'ok': true};
    case 'subs.autoUpdate.setGroupEnabled':
      await container
          .read(autoUpdateActionsProvider)
          .setGroupEnabled(
            _intOf(args['groupId']) ?? 0,
            _boolOf(args['enabled']),
          );
      return <String, Object?>{'ok': true};
    case 'subs.mirrorTemplates.load':
      return _mirrorTemplatesLoad(container);
    case 'subs.mirrorTemplates.create':
      final id = await container
          .read(mirrorTemplateActionsProvider)
          .create(
            name: _stringOf(args['name']),
            template: _stringOf(args['template']),
          );
      return <String, Object?>{'id': id};
    case 'subs.mirrorTemplates.update':
      final ok = await container
          .read(mirrorTemplateActionsProvider)
          .update(
            id: _intOf(args['id']) ?? 0,
            name: _stringOf(args['name']),
            template: _stringOf(args['template']),
          );
      return <String, Object?>{'ok': ok};
    case 'subs.mirrorTemplates.remove':
      await container
          .read(mirrorTemplateActionsProvider)
          .remove(_intOf(args['id']) ?? 0);
      container
          .read(globalMirrorProvider.notifier)
          .templateRemoved(_stringOf(args['template']));
      return <String, Object?>{'ok': true};
    case 'subs.mirrorTemplates.setGlobalEnabled':
      container
          .read(globalMirrorProvider.notifier)
          .setEnabled(
            _boolOf(args['enabled']),
            fallbackTemplate: args['fallbackTemplate'] as String?,
          );
      return <String, Object?>{'ok': true};
    case 'subs.mirrorTemplates.selectGlobal':
      container
          .read(globalMirrorProvider.notifier)
          .select(_stringOf(args['template']));
      return <String, Object?>{'ok': true};
    case 'subs.mirrorTemplates.templateChanged':
      container
          .read(globalMirrorProvider.notifier)
          .templateChanged(
            _stringOf(args['from']),
            _stringOf(args['to']),
          );
      return <String, Object?>{'ok': true};
    default:
      return <String, Object?>{};
  }
}
