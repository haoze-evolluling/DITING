library;

import 'package:diting_android/data/search/global_search_index.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/state/feature_hub_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

class GlobalSearchQueryNotifier extends Notifier<String> {
  @override
  String build() => '';

  void set(String value) {
    if (state == value) return;
    state = value;
  }

  void clear() => set('');
}

final globalSearchQueryProvider =
    NotifierProvider<GlobalSearchQueryNotifier, String>(
      GlobalSearchQueryNotifier.new,
    );

final globalSearchIndexProvider = Provider<List<GlobalSearchEntry>>((ref) {
  ref.watch(appLocaleProvider);
  final mode = ref.watch(workModeProvider);
  return buildGlobalSearchIndex(
    currentL10n,
    excludedKeys: excludedFeatureKeysFor(mode),
    hasTunnelFeatures: mode.hasTunnelFeatures,
    serverMode: mode == AppWorkMode.server,
  );
});

final globalSearchResultsProvider = Provider<List<GlobalSearchEntry>>((ref) {
  final query = ref.watch(globalSearchQueryProvider);
  if (query.trim().isEmpty) return const [];
  return filterGlobalSearch(ref.watch(globalSearchIndexProvider), query);
});
