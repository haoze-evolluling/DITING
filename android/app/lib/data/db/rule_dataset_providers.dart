library;

import 'dart:async';

import 'package:diting_android/data/db/rule_index_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/server/server_reload.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../vpn/vpn_bridge.dart';

final activeRuleDatabaseProvider = Provider<String>((ref) {
  return ref.watch(activeDataSetProvider).ruleDatabase;
});

Timer? _refreshTimer;
RuleIndexDataset? _pendingDataset;

void refreshRuleIndexesForCurrentMode(Ref ref) =>
    scheduleRuleIndexRefresh(ref.read(activeDataSetProvider).ruleIndex);

void scheduleRuleIndexRefresh(RuleIndexDataset dataset) {
  _pendingDataset = dataset;
  _refreshTimer?.cancel();
  _refreshTimer = Timer(const Duration(milliseconds: 300), () async {
    _refreshTimer = null;
    final dataset = _pendingDataset;
    _pendingDataset = null;
    if (dataset != null) {
      await refreshRuleIndexes(dataset);
    }
    if (dataset == RuleIndexDataset.server) {
      await requestServerRuleReload();
    } else {
      await requestVpnRuleReload();
    }
  });
}
