part of 'http_inspection_page.dart';

class HttpInspectionAppsPage extends ConsumerStatefulWidget {
  const HttpInspectionAppsPage({super.key});

  @override
  ConsumerState<HttpInspectionAppsPage> createState() =>
      _HttpInspectionAppsPageState();
}

class _HttpInspectionAppsPageState
    extends ConsumerState<HttpInspectionAppsPage> {
  String _query = '';

  void _bump() => ref.read(legacySettingsRevisionProvider.notifier).bump();

  void _write(Set<String> packages) {
    final settings = ref.read(legacySettingsProvider);
    settings.setHttpInspectionApps(
      packages: packages,
      enabled: settings.httpInspectionEnabled,
    );
    if (packages.isNotEmpty) {
      settings.setExcludedPackages(
        settings.excludedPackages.difference(packages),
      );
      settings.setBlockedApps(
        packages: settings.blockedAppPackages.difference(packages),
        enabled: settings.blockedAppsEnabled,
      );
      final allowlist = settings.appAllowlistRules;
      if (allowlist.keys.any(packages.contains)) {
        settings.setAppAllowlistRules({
          for (final entry in allowlist.entries)
            if (!packages.contains(entry.key)) entry.key: entry.value,
        });
      }
    }
    _bump();
  }

  @override
  Widget build(BuildContext context) {
    final settings = ref.watch(legacySettingsProvider);
    final selected = settings.httpInspectionPackages;
    final filter = AppListFilter.fromStorageValue(
      settings.httpInspectionAppsFilterRaw,
    );
    final sort = AppListSort.fromStorageValue(
      settings.httpInspectionAppsSortRaw,
    );
    final snapshot = ref.watch(installedAppsProvider);
    final apps = snapshot.value?.apps ?? const <InstalledApp>[];
    final visible = visibleInstalledApps(
      apps: apps,
      query: _query,
      filter: filter,
      sort: sort,
      selected: selected,
    );
    final visiblePackages = {for (final app in visible) app.packageName};
    return CommonScaffold(
      title: context.l10n.httpInspAppsTitle,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.select_all,
          tooltip: context.l10n.httpInspSelectVisible,
          onPressed: visible.isEmpty
              ? null
              : () => _write({...selected, ...visiblePackages}),
        ),
        IconButtonData(
          glyph: TablerIcons.deselect,
          tooltip: context.l10n.httpInspDeselectVisible,
          onPressed: visible.isEmpty
              ? null
              : () => _write(selected.difference(visiblePackages)),
        ),
      ],
      menuItems: appListMenuItems(
        l10n: context.l10n,
        filter: filter,
        sort: sort,
        onFilterChanged: (value) {
          settings.setHttpInspectionAppsFilterRaw(value.storageValue);
          _bump();
        },
        onSortChanged: (value) {
          settings.setHttpInspectionAppsSortRaw(value.storageValue);
          _bump();
        },
        onSelectAll: () => _write({...selected, ...visiblePackages}),
        onClear: () => _write(const {}),
        onInvert: () => _write(
          selected
              .difference(visiblePackages)
              .union(visiblePackages.difference(selected)),
        ),
      ),
      body: AppListScrollView(
        slivers: installedAppsSlivers(
          snapshot: snapshot,
          apps: apps,
          visible: visible,
          title: context.l10n.httpInspAppsCount(
            selected.length,
            visible.length,
          ),
          emptyLabel: context.l10n.appSelectionNoAppsAvailable,
          noMatchLabel: context.l10n.appSelectionNoMatch,
          search: DebouncedSearchField(
            onChanged: (value) => setState(() => _query = value),
          ),
          itemBuilder: (context, index) {
            final app = visible[index];
            return InstalledAppRow(
              app: app,
              trailing: CommonCheckBox(
                value: selected.contains(app.packageName),
                isCircle: true,
                onChanged: (_) => _toggle(selected, app.packageName),
              ),
              onTap: () => _toggle(selected, app.packageName),
            );
          },
        ),
      ),
    );
  }

  void _toggle(Set<String> selected, String packageName) {
    final next = {...selected};
    if (!next.remove(packageName)) {
      next.add(packageName);
    }
    _write(next);
  }
}
