import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/data/native/outbound_proxy_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/network/outbound_proxy_pages.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/state/outbound_proxy_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_list_view.dart';
import 'package:diting_android/widgets/installed_apps_list.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class OutboundProxyTargetsPage extends ConsumerStatefulWidget {
  const OutboundProxyTargetsPage({super.key});

  @override
  ConsumerState<OutboundProxyTargetsPage> createState() =>
      _OutboundProxyTargetsPageState();
}

class _OutboundProxyTargetsPageState
    extends ConsumerState<OutboundProxyTargetsPage> {
  String _query = '';
  AppListFilter _filter = AppListFilter.user;
  AppListSort _sort = AppListSort.labelAsc;

  Set<String>? _selected;

  Future<void> _write(OutboundProxyConfig config, Set<String> next) async {
    setState(() => _selected = next);
    await ref
        .read(outboundProxyStoreProvider)
        .write(config.copyWith(targetPackages: {...next}));
    ref.read(outboundProxyRevisionProvider.notifier).bump();
  }

  @override
  Widget build(BuildContext context) {
    final config = ref.watch(outboundProxyConfigProvider).value;
    final excluded = ref.watch(legacySettingsProvider).excludedPackages;
    final selected = _selected ??= config == null
        ? null
        : {...config.targetPackages};
    final snapshot = ref.watch(installedAppsProvider);
    final apps = [
      for (final app in snapshot.value?.apps ?? const <InstalledApp>[])
        if (app.packageName != ditingSelfPackage &&
            app.packageName != config?.proxyAppPackage &&
            !excluded.contains(app.packageName))
          app,
    ];
    final current = selected ?? const <String>{};
    final visible = visibleInstalledApps(
      apps: apps,
      query: _query,
      filter: _filter,
      sort: _sort,
      selected: current,
    );
    void update(Set<String> Function(Set<String>) change) {
      if (config != null) _write(config, change({...current}));
    }

    return CommonScaffold(
      title: context.l10n.outboundTargetsTitle,
      menuItems: appListMenuItems(
        l10n: context.l10n,
        filter: _filter,
        sort: _sort,
        onFilterChanged: (value) => setState(() => _filter = value),
        onSortChanged: (value) => setState(() => _sort = value),
        onSelectAll: () =>
            update((s) => s..addAll(visible.map((a) => a.packageName))),
        onClear: () => update((s) => s..clear()),
        onInvert: () => update((s) {
          for (final app in visible) {
            if (!s.remove(app.packageName)) s.add(app.packageName);
          }
          return s;
        }),
      ),
      body: AppListScrollView(
        slivers: installedAppsSlivers(
          snapshot: snapshot,
          apps: apps,
          visible: visible,
          title: context.l10n.appSelectionCount('${current.length}'),
          emptyLabel: context.l10n.appSelectionNoAppsAvailable,
          noMatchLabel: context.l10n.appSelectionNoMatch,
          search: DebouncedSearchField(
            onChanged: (value) => setState(() => _query = value),
          ),
          itemBuilder: (context, index) {
            final app = visible[index];
            void toggle() {
              update((selected) {
                if (!selected.remove(app.packageName)) {
                  selected.add(app.packageName);
                }
                return selected;
              });
            }

            return InstalledAppRow(
              app: app,
              trailing: CommonCheckBox(
                value: current.contains(app.packageName),
                isCircle: true,
                onChanged: (_) => toggle(),
              ),
              onTap: config == null ? null : toggle,
            );
          },
        ),
      ),
    );
  }
}
