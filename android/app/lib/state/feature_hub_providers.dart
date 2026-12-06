library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const hiddenFeaturesContainer = LegacySettings.uiContainer;

const hiddenFeaturesKey = 'hidden_features_set';

const simpleModeHiddenFeaturesKey = 'hidden_features_set_simple';

const simpleModeHiddenSeededKey = 'hidden_features_simple_defaults_seeded';

String hiddenFeaturesKeyFor(AppWorkMode mode) => mode == AppWorkMode.express
    ? simpleModeHiddenFeaturesKey
    : hiddenFeaturesKey;

Set<String> excludedFeatureKeysFor(AppWorkMode mode) => {
  if (!mode.hasTunnelFeatures) ...tunnelOnlyFeatureKeys,
  if (mode != AppWorkMode.server) ...serverOnlyFeatureKeys,
};

class HiddenFeatureKeysNotifier extends Notifier<Set<String>> {
  @override
  Set<String> build() {
    ref.watch(legacySettingsRevisionProvider);
    final mode = ref.watch(workModeProvider);
    final store = ref.watch(legacyPrefsStoreProvider);
    final stored = _read(store, hiddenFeaturesKeyFor(mode)) ?? const {};
    if (mode != AppWorkMode.express) return stored;
    return _seedSimpleModeDefaults(store, stored);
  }

  void setVisible(String key, bool visible) {
    final next = {...state};
    if (visible) {
      next.remove(key);
    } else {
      next.add(key);
    }
    _write(next);
  }

  void toggle(String key) => setVisible(key, !state.contains(key));

  void resetAll() => _write(const {});

  Set<String> _seedSimpleModeDefaults(
    LegacyPrefsStore store,
    Set<String> stored,
  ) {
    final seeded = store.read(
      hiddenFeaturesContainer,
      simpleModeHiddenSeededKey,
    );
    if (seeded == true) return stored;
    final next = {
      ...stored,
      ...hiddenKeysOfCategories(simpleModeHiddenCategoryIds, l10n: currentL10n),
    };
    store.putStringSet(
      hiddenFeaturesContainer,
      simpleModeHiddenFeaturesKey,
      next,
    );
    store.putBool(hiddenFeaturesContainer, simpleModeHiddenSeededKey, true);
    return next;
  }

  Set<String>? _read(LegacyPrefsStore store, String key) {
    final value = store.read(hiddenFeaturesContainer, key);
    if (value is! List) return null;
    return {
      for (final item in value)
        if (item is String && item.isNotEmpty) item,
    };
  }

  void _write(Set<String> next) {
    ref
        .read(legacyPrefsStoreProvider)
        .putStringSet(
          hiddenFeaturesContainer,
          hiddenFeaturesKeyFor(ref.read(workModeProvider)),
          next,
        );
    ref.read(legacySettingsRevisionProvider.notifier).bump();
  }
}

final hiddenFeatureKeysProvider =
    NotifierProvider<HiddenFeatureKeysNotifier, Set<String>>(
      HiddenFeatureKeysNotifier.new,
    );

final visibleFeatureCategoriesProvider =
    Provider.family<List<MockFeatureCategory>, AppL10n>((ref, l10n) {
      final hidden = ref.watch(hiddenFeatureKeysProvider);
      final mode = ref.watch(workModeProvider);
      return visibleFeatureCategories(
        hiddenKeys: hidden,
        l10n: l10n,
        excludedKeys: excludedFeatureKeysFor(mode),
      );
    });

class LogLongPressHintNotifier extends Notifier<bool> {
  @override
  bool build() => true;

  void acknowledge() => state = false;
}

final logLongPressHintProvider =
    NotifierProvider<LogLongPressHintNotifier, bool>(
      LogLongPressHintNotifier.new,
    );
