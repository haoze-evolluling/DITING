library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/dns_cache_repository.dart';
import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:sqflite/sqflite.dart';

final activeLogDatabaseFileProvider = Provider<String>((ref) {
  return ref.watch(activeDataSetProvider).logsDatabase;
});

final activeLogDatabaseProvider = FutureProvider<Database?>(
  (ref) => AppDatabase.open(ref.watch(activeLogDatabaseFileProvider)),
);

class DnsLogRevisionNotifier extends Notifier<int> {
  @override
  int build() => 0;

  void bump() => state++;
}

final dnsLogRevisionProvider = NotifierProvider<DnsLogRevisionNotifier, int>(
  DnsLogRevisionNotifier.new,
);

enum LogDataScope {
  dashboard,
  trafficView,
  trafficSnapshot,
  logStats,
  hitRanking,
  raceStats,
  bootstrapStats,
  subscriptionStats,
  cacheStats,
  observability,
}

class LogDataVisibilityNotifier extends Notifier<int> {
  LogDataVisibilityNotifier(this.scope);

  final LogDataScope scope;

  @override
  int build() => 0;

  void attach() => state = state + 1;

  void detach() {
    if (state > 0) state = state - 1;
  }
}

final logDataVisibilityProvider =
    NotifierProvider.family<LogDataVisibilityNotifier, int, LogDataScope>(
      LogDataVisibilityNotifier.new,
    );

class LogDataRevisionNotifier extends Notifier<int> {
  LogDataRevisionNotifier(this.scope);

  final LogDataScope scope;

  int _last = 0;

  @override
  int build() {
    final visible = ref.watch(logDataVisibilityProvider(scope)) > 0;
    if (visible) {
      ref.listen(dnsLogRevisionProvider, (_, next) {
        _last = next;
        state = next;
      });
      _last = ref.read(dnsLogRevisionProvider);
    }
    return _last;
  }
}

final logDataRevisionProvider =
    NotifierProvider.family<LogDataRevisionNotifier, int, LogDataScope>(
      LogDataRevisionNotifier.new,
    );

mixin LogScopeVisibilityMixin<T extends ConsumerStatefulWidget>
    on ConsumerState<T> {
  List<LogDataScope> get logScopes;

  bool _logScopesAttached = false;

  ProviderContainer? _logScopeContainer;

  void syncLogScopes(bool visible) {
    if (visible == _logScopesAttached) return;
    _logScopesAttached = visible;
    final container = _logScopeContainer ??= ProviderScope.containerOf(
      context,
      listen: false,
    );
    final providers = [
      for (final scope in logScopes) logDataVisibilityProvider(scope),
    ];
    Future.microtask(() {
      for (final provider in providers) {
        final LogDataVisibilityNotifier notifier;
        try {
          notifier = container.read(provider.notifier);
        } on StateError {
          return;
        }
        if (visible) {
          notifier.attach();
        } else {
          notifier.detach();
        }
      }
    });
  }

  void detachLogScopes() => syncLogScopes(false);
}

Future<T> _viaDatabase<T>(
  Ref ref,
  Future<T> Function(Database db) build,
  T empty,
) async {
  final db = await ref.watch(activeLogDatabaseProvider.future);
  return db == null ? empty : build(db);
}

Map<String, String> providerDisplayNames(DatasetSettings settings) => {
  for (final provider in [
    ...defaultDnsProviders(currentL10n),
    ...parseUserProviders(settings.userProvidersJson),
  ])
    provider.id: provider.name,
};

final dnsCacheProvider = FutureProvider<List<DnsCacheRecord>>((ref) async {
  ref.watch(logDataRevisionProvider(LogDataScope.cacheStats));
  return _viaDatabase(
    ref,
    (db) => DnsCacheRepository(db).entries(),
    const <DnsCacheRecord>[],
  );
}, isAutoDispose: true);

class RaceRankingBoard {
  const RaceRankingBoard({required this.summary, required this.entries});

  const RaceRankingBoard.empty()
    : summary = const RaceSummary(
        requests: 0,
        failures: 0,
        averageLatencyMs: 0,
      ),
      entries = const [];

  final RaceSummary summary;
  final List<RaceRanking> entries;
}

class RaceSummary {
  const RaceSummary({
    required this.requests,
    required this.failures,
    required this.averageLatencyMs,
  });

  final int requests;
  final int failures;
  final int averageLatencyMs;
}

class RaceRanking {
  const RaceRanking({
    required this.provider,
    required this.wins,
    required this.averageLatencyMs,
  });

  final String provider;
  final int wins;
  final int averageLatencyMs;
}
