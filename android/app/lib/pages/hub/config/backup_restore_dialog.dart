// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// 恢复备份前的确认框。返回 `true` 表示用户确认恢复。
Future<bool> showBackupRestoreConfirm(
  BuildContext context, {
  required String title,
  required String body,
  String? confirmLabel,
}) async {
  final confirmed = await showFloatingDialog<bool>(
    context: context,
    child: CommonDialog(
      title: title,
      child: Text(body),
      actions: [
        TextButton(
          onPressed: () => popFloatingDialog(context, false),
          child: Text(context.l10n.commonCancel),
        ),
        TextButton(
          onPressed: () => popFloatingDialog(context, true),
          child: Text(confirmLabel ?? context.l10n.commonConfirm),
        ),
      ],
    ),
  );
  return confirmed ?? false;
}

/// 展示一次导入/恢复的结果明细。
Future<void> showBackupImportResultDialog(
  BuildContext context, {
  required String title,
  required BackupImportResult result,
  String? doneLabel,
  String? failedLabel,
  String? summaryLabel,
}) => showFloatingDialog<void>(
  context: context,
  child: BackupImportResultDialog(
    title: title,
    result: result,
    doneLabel: doneLabel,
    failedLabel: failedLabel,
    summaryLabel: summaryLabel,
  ),
);

class BackupImportResultDialog extends StatelessWidget {
  const BackupImportResultDialog({
    super.key,
    required this.title,
    required this.result,
    this.doneLabel,
    this.failedLabel,
    this.summaryLabel,
  });

  final String title;
  final BackupImportResult result;
  final String? doneLabel;
  final String? failedLabel;
  final String? summaryLabel;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return CommonDialog(
      title: title,
      trailing: MetaChip(
        label: result.failed
            ? (failedLabel ?? context.l10n.transferImportFailedChip)
            : (doneLabel ?? context.l10n.transferImportDoneChip),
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
              summaryLabel ??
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
