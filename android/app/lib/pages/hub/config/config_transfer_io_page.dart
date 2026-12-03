// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/pages/hub/config/backup_restore_dialog.dart';
import 'package:diting_android/state/backup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ConfigTransferIoPage extends ConsumerStatefulWidget {
  const ConfigTransferIoPage({super.key});

  @override
  ConsumerState<ConfigTransferIoPage> createState() =>
      _ConfigTransferIoPageState();
}

class _ConfigTransferIoPageState extends ConsumerState<ConfigTransferIoPage> {
  final Set<BackupGroup> _selected = {...BackupGroup.values};

  String? _busy;

  bool get _allSelected => _selected.length == BackupGroup.values.length;
  bool get _noneSelected => _selected.isEmpty;

  void _toggleAll() {
    final selectAll = !_allSelected;
    setState(() {
      _selected.clear();
      if (selectAll) _selected.addAll(BackupGroup.values);
    });
  }

  @override
  Widget build(BuildContext context) {
    return CommonScaffold(
      title: context.l10n.transferIoTitle,
      body: PageBody(
        children: [
          for (final group in _sections(context.l10n))
            generateSection(
              title: group.title,
              actions: group.selectable
                  ? [
                      IconButtonData(
                        glyph: _allSelected
                            ? TablerIcons.deselect
                            : TablerIcons.select_all,
                        tooltip: _allSelected
                            ? context.l10n.transferDeselectAll
                            : context.l10n.commonSelectAll,
                        onPressed: _toggleAll,
                      ),
                    ]
                  : const [],
              items: [
                for (final item in group.groups)
                  ListItem(
                    leading: Icon(
                      _selected.contains(item)
                          ? TablerIcons.circle_check
                          : TablerIcons.list_details,
                      size: 20,
                    ),
                    title: Text(item.title(context.l10n)),
                    subtitle: Text(item.description(context.l10n)),
                    trailing: _selected.contains(item)
                        ? const SelectionCheck()
                        : null,
                    onTap: () => setState(() {
                      if (!_selected.remove(item)) _selected.add(item);
                    }),
                  ),
              ],
            ),
          generateSection(
            title: context.l10n.transferImportExportSection,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.file_export),
                title: Text(context.l10n.transferExportJson),
                subtitle: Text(
                  _noneSelected
                      ? context.l10n.transferExportHintNone
                      : context.l10n.transferExportHintCount(_selected.length),
                ),
                onTap: _noneSelected || _busy != null ? null : _export,
              ),
              ListItem(
                leading: const Icon(TablerIcons.file_import),
                title: Text(context.l10n.transferImportJson),
                subtitle: Text(context.l10n.transferImportSubtitle),
                onTap: _busy != null ? null : _import,
              ),
            ],
            footer: context.l10n.transferImportExportFooter,
          ),
          if (_busy != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
              child: Row(
                spacing: 8,
                children: [
                  const CommonCircleLoading(size: 16),
                  Expanded(
                    child: Text(
                      _busy!,
                      style: AppTextRole.supportingText.of(context),
                    ),
                  ),
                ],
              ),
            ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  List<({String title, List<BackupGroup> groups, bool selectable})> _sections(
    AppL10n l10n,
  ) => [
    (
      title: l10n.transferSectionAppConfig,
      selectable: true,
      groups: const [
        BackupGroup.providers,
        BackupGroup.bootstrap,
        BackupGroup.cache,
        BackupGroup.outbound,
      ],
    ),
    (
      title: l10n.transferSectionRules,
      selectable: false,
      groups: const [
        BackupGroup.subscriptions,
        BackupGroup.domainRules,
        BackupGroup.rewriteDomain,
        BackupGroup.rewriteCname,
        BackupGroup.addressRules,
      ],
    ),
    (
      title: l10n.transferSectionAppControl,
      selectable: false,
      groups: const [
        BackupGroup.excluded,
        BackupGroup.blocked,
        BackupGroup.allowlist,
        BackupGroup.httpInspection,
      ],
    ),
    (
      title: l10n.transferSectionPersonal,
      selectable: false,
      groups: const [BackupGroup.appearance, BackupGroup.system],
    ),
  ];

  Future<void> _export() async {
    setState(() => _busy = context.l10n.transferBusyExporting);
    try {
      final outcome = await ref
          .read(backupActionsProvider)
          .exportToDocument(_selected);
      if (!mounted) return;
      if (outcome.cancelled) {
        showAppSnack(context, context.l10n.transferExportCancelled);
        return;
      }
      if (outcome.error != null) {
        showAppSnack(context, outcome.error!);
        return;
      }
      final export = outcome.result;
      if (export == null) {
        showAppSnack(context, context.l10n.transferExportEmpty);
        return;
      }
      showAppSnack(
        context,
        '${context.l10n.transferExportDone(export.included.length, export.totalItems)}'
        '${export.skipped.isEmpty ? '' : context.l10n.transferExportSkipped(export.skipped.length)}',
      );
    } finally {
      if (mounted) setState(() => _busy = null);
    }
  }

  Future<void> _import() async {
    setState(() => _busy = context.l10n.transferBusyPickingImport);
    final result = await ref.read(backupActionsProvider).importFromDocument();
    if (mounted) setState(() => _busy = null);
    if (!mounted) return;
    if (result.cancelled) {
      showAppSnack(context, context.l10n.transferImportCancelled);
      return;
    }
    await showBackupImportResultDialog(
      context,
      title: context.l10n.transferImportTitle,
      result: result,
    );
  }
}
