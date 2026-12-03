// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart'
    show formatLogSize;
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/config/backup_restore_dialog.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class AutoBackupPage extends ConsumerStatefulWidget {
  const AutoBackupPage({super.key});

  @override
  ConsumerState<AutoBackupPage> createState() => _AutoBackupPageState();
}

class _AutoBackupPageState extends ConsumerState<AutoBackupPage> {
  String? _busy;

  @override
  Widget build(BuildContext context) {
    final auto = ref.watch(autoBackupSettingsProvider);
    final autoInfo = ref.watch(autoBackupInfoProvider).value;
    final autoActions = ref.read(autoBackupActionsProvider);
    final latest = autoInfo?.latestAt;
    return CommonScaffold(
      title: context.l10n.transferAutoBackupSection,
      body: PageBody(
        children: [
          generateSection(
            title: context.l10n.transferAutoBackupSettingsSection,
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
              ListItem(
                leading: const Icon(TablerIcons.restore),
                title: Text(context.l10n.transferAutoBackupRestoreLast),
                subtitle: Text(
                  latest == null
                      ? context.l10n.transferAutoBackupRestoreNoBackup
                      : context.l10n.transferAutoBackupRestoreLastAt(
                          _timeText(latest),
                        ),
                ),
                onTap: _busy != null || latest == null ? null : _restoreLast,
              ),
            ],
            footer: context.l10n.transferAutoBackupFooter,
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

  String? _validateRange(String? raw, int min, int max, String message) {
    final value = int.tryParse(raw ?? '');
    if (value == null || value < min || value > max) return message;
    return null;
  }

  String _autoBackupStatus(AppL10n l10n, AutoBackupInfo? info) {
    final latest = info?.latestAt;
    if (latest == null) return l10n.transferAutoBackupNever;
    return l10n.transferAutoBackupLastAt(
      _timeText(latest),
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

  Future<void> _restoreLast() async {
    final latest = ref.read(autoBackupInfoProvider).value?.latestAt;
    if (latest == null) {
      showAppSnack(context, context.l10n.transferAutoBackupRestoreNoBackup);
      return;
    }
    final confirmed = await showBackupRestoreConfirm(
      context,
      title: context.l10n.transferAutoBackupRestoreConfirmTitle,
      body: context.l10n.transferAutoBackupRestoreConfirmBody(
        _timeText(latest),
      ),
      confirmLabel: context.l10n.transferRestore,
    );
    if (!confirmed || !mounted) return;

    setState(() => _busy = context.l10n.transferAutoBackupRestoreBusy);
    final result = await ref.read(autoBackupRunnerProvider).restoreLatest();
    if (mounted) setState(() => _busy = null);
    if (!mounted) return;
    await showBackupImportResultDialog(
      context,
      title: context.l10n.transferRestoreResultTitle,
      result: result,
      doneLabel: context.l10n.transferRestoreDoneChip,
      failedLabel: context.l10n.transferRestoreFailedChip,
      summaryLabel: context.l10n.transferRestoreSummary(
        result.added,
        result.updated,
        result.skipped,
      ),
    );
  }

  static String _timeText(DateTime time) {
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)} '
        '${two(time.hour)}:${two(time.minute)}';
  }
}
