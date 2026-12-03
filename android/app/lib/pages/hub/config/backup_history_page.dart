import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart'
    show formatLogSize, formatLogTimestamp;
import 'package:diting_android/pages/hub/config/backup_restore_dialog.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/empty_state.dart';
import 'package:diting_android/widgets/page_loading.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class BackupHistoryPage extends ConsumerStatefulWidget {
  const BackupHistoryPage({super.key});

  @override
  ConsumerState<BackupHistoryPage> createState() => _BackupHistoryPageState();
}

class _BackupHistoryPageState extends ConsumerState<BackupHistoryPage> {
  String? _restoringName;

  @override
  Widget build(BuildContext context) {
    final history = ref.watch(autoBackupHistoryProvider);
    final entries = history.value ?? const <AutoBackupEntry>[];
    return CommonScaffold(
      title: context.l10n.transferHistoryTitle,
      body: PageBody(
        children: [
          if (history.isLoading && !history.hasValue)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 48),
              child: PageLoading(label: context.l10n.transferHistoryLoading),
            )
          else if (history.hasError)
            EmptyStateBox(
              child: NullStatus(
                label: context.l10n.transferHistoryLoadFailed,
                description: '${history.error}',
                illustration: NullStatusIllustration.error,
              ),
            )
          else if (entries.isEmpty)
            EmptyStateBox(
              child: NullStatus(
                label: context.l10n.transferHistoryEmpty,
                description: context.l10n.transferHistoryEmptyHint,
                illustration: NullStatusIllustration.data,
              ),
            )
          else
            generateSection(
              title: context.l10n.transferHistorySection,
              items: [for (final entry in entries) _entryItem(entry)],
              footer: context.l10n.transferHistoryFooter,
            ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  Widget _entryItem(AutoBackupEntry entry) {
    final restoring = _restoringName == entry.name;
    return ListItem(
      leading: const Icon(TablerIcons.archive),
      title: Text(formatLogTimestamp(entry.modifiedAt)),
      subtitle: Text(
        context.l10n.transferHistoryItemSubtitle(
          formatLogSize(entry.sizeBytes),
        ),
      ),
      trailing: restoring
          ? const CommonCircleLoading(size: 18)
          : const Icon(TablerIcons.chevron_right, size: 18),
      onTap: _restoringName != null ? null : () => _restore(entry),
    );
  }

  Future<void> _restore(AutoBackupEntry entry) async {
    final time = formatLogTimestamp(entry.modifiedAt);
    final confirmed = await showBackupRestoreConfirm(
      context,
      title: context.l10n.transferHistoryRestoreTitle,
      body: context.l10n.transferHistoryRestoreBody(time),
      confirmLabel: context.l10n.transferRestore,
    );
    if (!confirmed || !mounted) return;

    setState(() => _restoringName = entry.name);
    final result = await ref.read(autoBackupRunnerProvider).restore(entry);
    if (mounted) setState(() => _restoringName = null);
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
}
