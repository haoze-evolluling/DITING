part of 'outbound_proxy_pages.dart';

class OutboundProxyAppsPage extends ConsumerStatefulWidget {
  const OutboundProxyAppsPage({super.key});

  @override
  ConsumerState<OutboundProxyAppsPage> createState() =>
      _OutboundProxyAppsPageState();
}

class _OutboundProxyAppsPageState extends ConsumerState<OutboundProxyAppsPage> {
  String _query = '';

  AppListFilter _filter = AppListFilter.user;
  AppListSort _sort = AppListSort.labelAsc;

  Future<void> _pick(OutboundProxyConfig config, String packageName) async {
    await ref
        .read(outboundProxyStoreProvider)
        .write(config.copyWith(proxyAppPackage: packageName));
    ref.read(outboundProxyRevisionProvider.notifier).bump();
    if (mounted) {
      context.pop();
    }
  }

  @override
  Widget build(BuildContext context) {
    final config = ref.watch(outboundProxyConfigProvider).value;
    final selected = config?.proxyAppPackage ?? '';
    final snapshot = ref.watch(installedAppsProvider);
    final apps = snapshot.value?.apps ?? const <InstalledApp>[];
    final visible = visibleInstalledApps(
      apps: apps,
      query: _query,
      filter: _filter,
      sort: _sort,
      selected: {selected},
    );
    return CommonScaffold(
      title: context.l10n.outboundAppsTitle,
      menuItems: appListMenuItems(
        l10n: context.l10n,
        filter: _filter,
        sort: _sort,
        onFilterChanged: (value) => setState(() => _filter = value),
        onSortChanged: (value) => setState(() => _sort = value),
      ),
      body: AppListScrollView(
        slivers: installedAppsSlivers(
          snapshot: snapshot,
          apps: apps,
          visible: visible,
          title: context.l10n.outboundAppsCount(visible.length),
          emptyLabel: context.l10n.outboundAppsEmpty,
          noMatchLabel: context.l10n.appSelectionNoMatch,
          search: DebouncedSearchField(
            onChanged: (value) => setState(() => _query = value),
          ),
          itemBuilder: (context, index) {
            final app = visible[index];
            return InstalledAppRow(
              app: app,
              trailing: selected == app.packageName
                  ? const SelectionCheck()
                  : null,
              onTap: config == null
                  ? null
                  : () => _pick(config, app.packageName),
            );
          },
        ),
      ),
    );
  }
}
