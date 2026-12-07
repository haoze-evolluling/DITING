library;

import 'dart:async';

import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/data/native/auto_cleanup_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

final autoCleanupBridgeProvider = Provider<AutoCleanupBridge>(
  (ref) => AutoCleanupBridge(),
);

class AutoCleanupSettingsNotifier extends Notifier<AutoCleanupSettings> {
  @override
  AutoCleanupSettings build() {
    ref.watch(legacySettingsRevisionProvider);
    final store = ref.watch(legacyPrefsStoreProvider);
    final settings = LegacySettings(store);
    final decoded = AutoCleanupSettings.decode(settings.autoCleanupPoliciesRaw);
    if (decoded != null) return decoded;
    final trafficDays = settings.globalValue('traffic_stats_retention_days');
    return AutoCleanupSettings.defaults(
      logKeepDays: settings.dataset.logRetentionDays,
      trafficKeepDays: trafficDays is int ? trafficDays : 30,
    );
  }

  void update(AutoCleanupCategory category, AutoCleanupPolicy policy) {
    final next = state.withPolicy(category, policy);
    final raw = next.encode();
    final store = ref.read(legacyPrefsStoreProvider);
    LegacySettings(store).setAutoCleanupPoliciesRaw(raw);
    state = next;
    ref.read(legacySettingsRevisionProvider.notifier).bump();
    unawaited(ref.read(autoCleanupBridgeProvider).sync(raw));
  }
}

final autoCleanupSettingsProvider =
    NotifierProvider<AutoCleanupSettingsNotifier, AutoCleanupSettings>(
      AutoCleanupSettingsNotifier.new,
    );
