library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/rule_dataset_providers.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/app_rules_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

Future<RuleRepository?> _ensureRepository(ProviderContainer container) async {
  final dataSet = container.read(activeDataSetProvider);
  var repository = container.read(ruleRepositoryProvider);
  if (repository == null) {
    await container.read(ruleRepositoriesProvider.notifier).ensure(dataSet);
    repository = container.read(ruleRepositoryProvider);
  }
  return repository;
}

void _afterWrite(ProviderContainer container, String packageName) {
  scheduleRuleIndexRefresh(container.read(activeDataSetProvider).ruleIndex);
  container.invalidate(appScopedRulesProvider(packageName));
}

Map<String, Object?> _rulePayload(MockRule rule) => <String, Object?>{
  'id': int.tryParse(rule.id) ?? 0,
  'pattern': rule.pattern,
  'kind': rule.kind == RuleKind.allow ? 'allow' : 'block',
  'important': rule.important,
  'enabled': rule.enabled,
};

RuleKind? _kindOf(Object? raw) => switch (raw) {
  'block' => RuleKind.block,
  'allow' => RuleKind.allow,
  _ => null,
};

Future<Map<String, Object?>> _unavailable() async => <String, Object?>{
  'available': false,
  'error': currentL10n.rulesDbUnavailable,
  'block': const <Object?>[],
  'allow': const <Object?>[],
  'fullBlock': false,
};

/// 处理原生「应用规则」Activity 发起的规则库请求。
Future<Map<String, Object?>> handleAppRulesRequest(
  ProviderContainer container,
  String method,
  Map<String, Object?> args,
) async {
  final packageName = '${args['packageName'] ?? ''}';
  switch (method) {
    case 'loadScoped':
      final repository = await _ensureRepository(container);
      if (repository == null) return _unavailable();
      try {
        final rules = await repository.loadForApp(packageName);
        final fullBlock = await repository.hasFullBlock(packageName);
        return <String, Object?>{
          'available': true,
          'error': '',
          'fullBlock': fullBlock,
          'block': [
            for (final rule in rules)
              if (rule.kind == RuleKind.block) _rulePayload(rule),
          ],
          'allow': [
            for (final rule in rules)
              if (rule.kind == RuleKind.allow) _rulePayload(rule),
          ],
        };
      } catch (error) {
        return <String, Object?>{
          'available': false,
          'error': presentAppError(error, domain: 'DB', source: 'app_rules'),
          'block': const <Object?>[],
          'allow': const <Object?>[],
          'fullBlock': false,
        };
      }
    case 'addRule':
      final kind = _kindOf(args['kind']);
      final pattern = '${args['pattern'] ?? ''}';
      final repository = await _ensureRepository(container);
      if (repository == null || kind == null) return {'ok': false};
      try {
        final created = await repository.addForApp(
          kind,
          pattern,
          packageName,
          important: args['important'] == true,
        );
        if (created != null) _afterWrite(container, packageName);
        return {'ok': created != null};
      } catch (error) {
        return {'ok': false, 'error': presentAppError(error, domain: 'DB', source: 'app_rules')};
      }
    case 'toggleRule':
      final kind = _kindOf(args['kind']);
      final id = (args['id'] as num?)?.toInt();
      final enabled = args['enabled'] == true;
      final repository = await _ensureRepository(container);
      if (repository == null || kind == null || id == null) return {};
      await repository.setEnabled(kind, id, enabled);
      _afterWrite(container, packageName);
      return {};
    case 'deleteRule':
      final kind = _kindOf(args['kind']);
      final id = (args['id'] as num?)?.toInt();
      final repository = await _ensureRepository(container);
      if (repository == null || kind == null || id == null) return {};
      await repository.delete(kind, id);
      _afterWrite(container, packageName);
      return {};
    case 'setFullBlock':
      final enabled = args['enabled'] == true;
      final repository = await _ensureRepository(container);
      if (repository == null) return {'fullBlock': false};
      final next = await repository.setFullBlock(packageName, enabled);
      _afterWrite(container, packageName);
      return {'fullBlock': next};
    default:
      return {};
  }
}
