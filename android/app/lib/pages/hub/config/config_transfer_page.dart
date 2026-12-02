// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart'
    show formatLogSize;
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/state/backup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/nav_entry_row.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class ConfigTransferPage extends ConsumerStatefulWidget {
  const ConfigTransferPage({super.key});

  @override
  ConsumerState<ConfigTransferPage> createState() => _ConfigTransferPageState();
}

class _ConfigTransferPageState extends ConsumerState<ConfigTransferPage> {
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
    final auto = ref.watch(autoBackupSettingsProvider);
    final autoInfo = ref.watch(autoBackupInfoProvider).value;
    final autoActions = ref.read(autoBackupActionsProvider);
    return CommonScaffold(
      title: context.l10n.transferTitle,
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
          generateSection(
            title: context.l10n.transferAutoBackupSection,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.cloud_upload),
                title: Text(context.l10n.transferAutoBackupSwitch),
                subtitle: Text(context.l10n.transferAutoBackupSwitchSubtitle),
                value: auto.enabled,
                onChanged: autoActions.setEnabled,
              ),
              ListItem.input(
                leading: const Icon(TablerIcons.clock),
                title: Text(context.l10n.transferAutoBackupInterval),
                subtitle: Text(
                  context.l10n.transferAutoBackupIntervalValue(
                    auto.intervalHours,
                  ),
                ),
                dialogTitle: context.l10n.transferAutoBackupIntervalDialogTitle,
                value: '${auto.intervalHours}',
                suffixText: context.l10n.transferAutoBackupHoursUnit,
                keyboardType: TextInputType.number,
                maxLength: 3,
                validator: (raw) => _validateRange(
                  raw,
                  LegacyBackupSettings.minAutoBackupIntervalHours,
                  LegacyBackupSettings.maxAutoBackupIntervalHours,
                  context.l10n.transferAutoBackupIntervalInvalid(
                    LegacyBackupSettings.minAutoBackupIntervalHours,
                    LegacyBackupSettings.maxAutoBackupIntervalHours,
                  ),
                ),
                onChanged: auto.enabled
                    ? (raw) {
                        final value = int.tryParse(raw ?? '');
                        if (value != null) autoActions.setIntervalHours(value);
                      }
                    : (_) {},
              ),
              ListItem.input(
                leading: const Icon(TablerIcons.calendar_stats),
                title: Text(context.l10n.transferAutoBackupRetention),
                subtitle: Text(
                  context.l10n.transferAutoBackupRetentionValue(
                    auto.retentionDays,
                  ),
                ),
                dialogTitle:
                    context.l10n.transferAutoBackupRetentionDialogTitle,
                value: '${auto.retentionDays}',
                suffixText: context.l10n.transferAutoBackupDaysUnit,
                keyboardType: TextInputType.number,
                maxLength: 3,
                validator: (raw) => _validateRange(
                  raw,
                  LegacyBackupSettings.minAutoBackupRetentionDays,
                  LegacyBackupSettings.maxAutoBackupRetentionDays,
                  context.l10n.transferAutoBackupRetentionInvalid(
                    LegacyBackupSettings.minAutoBackupRetentionDays,
                    LegacyBackupSettings.maxAutoBackupRetentionDays,
                  ),
                ),
                onChanged: auto.enabled
                    ? (raw) {
                        final value = int.tryParse(raw ?? '');
                        if (value != null) autoActions.setRetentionDays(value);
                      }
                    : (_) {},
              ),
              ListItem(
                leading: const Icon(TablerIcons.history),
                title: Text(context.l10n.transferAutoBackupStatus),
                subtitle: Text(_autoBackupStatus(context.l10n, autoInfo)),
              ),
              ListItem(
                leading: const Icon(TablerIcons.cloud_download),
                title: Text(context.l10n.transferAutoBackupNow),
                subtitle: Text(context.l10n.transferAutoBackupNowSubtitle),
                onTap: _busy != null ? null : _backupNow,
              ),
            ],
            footer: context.l10n.transferAutoBackupFooter,
          ),
          generateSection(
            title: context.l10n.transferCloudSection,
            items: [
              NavEntryRow(
                glyph: TablerIcons.cloud_network,
                title: context.l10n.transferWebdav,
                subtitle: context.l10n.transferWebdavSubtitle,
                onPressed: () => context.push(HubPaths.configTransferWebdav),
              ),
            ],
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

  String? _validateRange(String? raw, int min, int max, String message) {
    final value = int.tryParse(raw ?? '');
    if (value == null || value < min || value > max) return message;
    return null;
  }

  String _autoBackupStatus(AppL10n l10n, AutoBackupInfo? info) {
    final latest = info?.latestAt;
    if (latest == null) return l10n.transferAutoBackupNever;
    String two(int value) => value.toString().padLeft(2, '0');
    final time =
        '${latest.year}-${two(latest.month)}-${two(latest.day)} '
        '${two(latest.hour)}:${two(latest.minute)}';
    return l10n.transferAutoBackupLastAt(
      time,
      info!.count,
      formatLogSize(info.totalBytes),
    );
  }

  Future<void> _backupNow() async {
    setState(() => _busy = context.l10n.transferAutoBackupBusy);
    try {
      final run = await ref.read(autoBackupRunnerProvider).backupNow();
      if (!mounted) return;
      if (run.didRun) {
        showAppSnack(
          context,
          context.l10n.transferAutoBackupDone(run.itemCount),
        );
      } else if (run.error != null) {
        showAppSnack(context, run.error!);
      } else if (run.skip == AutoBackupSkip.empty) {
        showAppSnack(context, context.l10n.transferAutoBackupEmpty);
      }
    } finally {
      if (mounted) setState(() => _busy = null);
    }
  }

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
    final BackupImportResult result;
    try {
      result = await ref.read(backupActionsProvider).importFromDocument();
    } finally {
      if (mounted) setState(() => _busy = null);
    }
    if (!mounted) return;
    if (result.cancelled) {
      showAppSnack(context, context.l10n.transferImportCancelled);
      return;
    }
    await showFloatingDialog<void>(
      context: context,
      child: _ImportResultDialog(result: result),
    );
  }
}

class _ImportResultDialog extends StatelessWidget {
  const _ImportResultDialog({required this.result});

  final BackupImportResult result;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return CommonDialog(
      title: context.l10n.transferImportTitle,
      trailing: MetaChip(
        label: result.failed
            ? context.l10n.transferImportFailedChip
            : context.l10n.transferImportDoneChip,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 8,
        children: [
          if (result.failed) ...[
            Text(
              result.fatalError!,
              style: AppTextRole.supportingText
                  .of(context)
                  .copyWith(color: colorScheme.error),
            ),
          ] else ...[
            Text(
              context.l10n.transferImportSummary(
                result.added,
                result.updated,
                result.skipped,
              ),
              style: AppTextRole.rowTitle.of(context),
            ),
            if (result.sourceName != null)
              Text(
                context.l10n.transferSourceFile(result.sourceName!),
                style: AppTextRole.supportingText.of(context),
              ),
            if (result.occurredAt != null)
              Text(
                context.l10n.transferExportedAt(_dateText(result.occurredAt!)),
                style: AppTextRole.supportingText.of(context),
              ),
            for (final outcome in result.changed)
              Text(
                context.l10n.transferOutcomeRow(
                  outcome.group.title(context.l10n),
                  _outcomeText(context.l10n, outcome),
                ),
              ),
            for (final outcome in result.failedGroups)
              Text(
                context.l10n.transferFailedGroupRow(
                  outcome.group.title(context.l10n),
                  outcome.error ?? '',
                ),
                style: AppTextRole.supportingText
                    .of(context)
                    .copyWith(color: colorScheme.error),
              ),
            if (result.changed.isEmpty && result.failedGroups.isEmpty)
              Text(context.l10n.transferNothingChanged),
            if (result.subscriptionCount > 0)
              Text(
                context.l10n.transferSubscriptionsNote(
                  result.subscriptionCount,
                ),
              ),
          ],
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(context.l10n.transferDone),
        ),
      ],
    );
  }

  String _outcomeText(AppL10n l10n, BackupGroupOutcome outcome) {
    final parts = <String>[];
    if (outcome.added > 0) parts.add(l10n.transferOutcomeAdded(outcome.added));
    if (outcome.updated > 0) {
      parts.add(l10n.transferOutcomeUpdated(outcome.updated));
    }
    if (outcome.skipped > 0) {
      parts.add(l10n.transferOutcomeSkipped(outcome.skipped));
    }
    return parts.isEmpty
        ? l10n.transferNoChange
        : parts.join(l10n.transferOutcomeSeparator);
  }

  static String _dateText(DateTime time) {
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)} '
        '${two(time.hour)}:${two(time.minute)}';
  }
}
