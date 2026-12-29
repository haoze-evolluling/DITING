part of 'request_export_page.dart';

Future<Set<String>?> showRequestLogExportAppPicker(
  BuildContext context, {
  required Set<String> initial,
}) {
  return showSheet<Set<String>>(
    context: context,
    builder: (_) => _RequestLogExportAppPicker(initial: initial),
  );
}

class _RequestLogExportAppPicker extends ConsumerStatefulWidget {
  const _RequestLogExportAppPicker({required this.initial});

  final Set<String> initial;

  @override
  ConsumerState<_RequestLogExportAppPicker> createState() =>
      _RequestLogExportAppPickerState();
}

class _RequestLogExportAppPickerState
    extends ConsumerState<_RequestLogExportAppPicker> {
  late final Set<String> _selected = {...widget.initial};
  String _query = '';

  void _toggle(String packageName) {
    setState(() {
      if (!_selected.remove(packageName)) _selected.add(packageName);
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final asyncApps = ref.watch(requestAppCountsProvider);
    final installed = ref.watch(installedAppListProvider);
    final labels = <String, String>{
      for (final app in installed ?? const []) app.packageName: app.label,
    };
    final apps = asyncApps.value ?? const <AppRequestCount>[];
    final needle = _query.trim().toLowerCase();
    final visible = needle.isEmpty
        ? apps
        : [
            for (final app in apps)
              if (app.packageName.toLowerCase().contains(needle) ||
                  (labels[app.packageName] ?? app.packageName)
                      .toLowerCase()
                      .contains(needle))
                app,
          ];

    final slivers = <Widget>[];
    if (asyncApps.isLoading && !asyncApps.hasValue) {
      slivers.add(
        const SliverToBoxAdapter(
          child: Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CommonCircleLoading()),
          ),
        ),
      );
    } else if (asyncApps.hasError) {
      slivers.add(
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(
              presentAppError(
                asyncApps.error!,
                domain: 'SY',
                source: 'request_export_apps',
              ),
            ),
          ),
        ),
      );
    } else {
      slivers.add(
        SliverToBoxAdapter(
          child: DebouncedSearchField(
            duration: const Duration(milliseconds: 180),
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
            onChanged: (value) => setState(() => _query = value),
          ),
        ),
      );
      if (_selected.isNotEmpty) {
        slivers.add(
          SliverToBoxAdapter(
            child: ListHeader(
              title: l10n.obsExportSelectedApps(_selected.length),
            ),
          ),
        );
      }
      slivers.addAll(
        lazySectionSlivers(
          title: _selected.isEmpty ? l10n.obsExportApps : null,
          itemCount: visible.length + 1,
          estimatedItemExtent: 64,
          itemBuilder: (context, index) {
            if (index == 0) {
              return ListItem(
                leading: const LeadingSlot(
                  child: Icon(TablerIcons.trash, size: 20),
                ),
                title: Text(l10n.obsExportAllApps),
                trailing: _selected.isEmpty ? const SelectionCheck() : null,
                onTap: () => setState(_selected.clear),
              );
            }
            final app = visible[index - 1];
            return ListItem(
              leading: AppIconAvatar(packageName: app.packageName),
              title: Text(
                labels[app.packageName] ?? app.packageName,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              subtitle: Text(
                '${app.packageName} · ${l10n.obsAppRequestCount(app.count)}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              trailing: CommonCheckBox(
                value: _selected.contains(app.packageName),
                isCircle: true,
                onChanged: (_) => _toggle(app.packageName),
              ),
              onTap: () => _toggle(app.packageName),
            );
          },
          footer: visible.isEmpty
              ? SectionNote(
                  text: l10n.obsAppsEmpty,
                  tone: SectionNoteTone.info,
                  glyph: TablerIcons.info_circle,
                )
              : null,
        ),
      );
      slivers.add(
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
            child: TonalButton(
              label: l10n.obsExportAppPickerDone,
              glyph: TablerIcons.check,
              onPressed: () => Navigator.of(context).pop(_selected),
            ),
          ),
        ),
      );
    }

    return CommonScaffold(
      title: l10n.obsExportAppPickerTitle,
      body: CustomScrollView(
        slivers: [
          SliverPadding(
            padding: EdgeInsets.only(
              top: context.contentTopPadding,
              bottom: 24,
            ),
            sliver: SliverMainAxisGroup(slivers: slivers),
          ),
        ],
      ),
    );
  }
}
