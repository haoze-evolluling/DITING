library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_log_detail_sheet.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/troubleshooting_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class TroubleshootingLogsView extends ConsumerStatefulWidget {
  const TroubleshootingLogsView({super.key});

  @override
  ConsumerState<TroubleshootingLogsView> createState() =>
      _TroubleshootingLogsViewState();
}

class _TroubleshootingLogsViewState
    extends ConsumerState<TroubleshootingLogsView>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _refresh();
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _refresh();
  }

  Future<void> _refresh() =>
      ref.read(troubleshootingLogsProvider.notifier).refresh();

  Future<void> _open(TroubleshootLogEntry entry) async {
    final result = await showSheet<TroubleshootLogSheetResult>(
      context: context,
      builder: (_) => TroubleshootingLogDetailSheet(entry: entry),
    );
    if (!mounted) return;
    await _refresh();
    if (!mounted || result == null) return;
    switch (result.action) {
      case TroubleshootLogSheetAction.content:
        await context.push(
          HubPaths.troubleshootingLogContent(entry.kind.tag, entry.name),
        );
      case TroubleshootLogSheetAction.deleted:
        showAppSnack(context, context.l10n.troubleshootLogsDeleted);
      case TroubleshootLogSheetAction.shared:
        showAppSnack(context, context.l10n.troubleshootLogsShared);
      case TroubleshootLogSheetAction.downloaded:
        showAppSnack(
          context,
          context.l10n.troubleshootLogsDownloaded(
            result.path ?? context.l10n.troubleshootLogsDownloadsDir,
          ),
        );
    }
  }

  String _kindLabel(TroubleshootLogKind kind) =>
      kind == TroubleshootLogKind.runtime
      ? context.l10n.troubleshootLogKindRuntime
      : context.l10n.troubleshootLogKindCrash;

  Widget _row(TroubleshootLogEntry entry) {
    final colorScheme = context.colorScheme;
    return ListItem(
      leading: Icon(
        entry.isRuntime ? TablerIcons.logs : TablerIcons.bug,
        size: 20,
        color: entry.isRuntime ? null : colorScheme.warning,
      ),
      title: Text(entry.timeLabel),
      subtitle: Text('${_kindLabel(entry.kind)} · ${entry.sizeLabel}'),
      trailing: const Icon(TablerIcons.chevron_right, size: 18),
      onTap: () => _open(entry),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final asyncLogs = ref.watch(troubleshootingLogsProvider);
    final entries = asyncLogs.value ?? const <TroubleshootLogEntry>[];
    if (asyncLogs.isLoading && !asyncLogs.hasValue) {
      return Padding(
        padding: const EdgeInsets.only(top: 48),
        child: NullStatus(
          label: l10n.troubleshootLogsReading,
          illustration: NullStatusIllustration.logs,
        ),
      );
    }
    if (entries.isEmpty) {
      return Padding(
        padding: const EdgeInsets.only(top: 48),
        child: NullStatus(
          label: l10n.troubleshootLogsEmpty,
          description: l10n.troubleshootLogsEmptyBody,
          illustration: NullStatusIllustration.logs,
        ),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        generateSection(
          title: l10n.troubleshootLogsAll,
          items: [for (final entry in entries) _row(entry)],
          footer: SectionNoteCard(
            text: l10n.troubleshootLogsCount(entries.length),
            compact: true,
          ),
        ),
        const SizedBox(height: 24),
      ],
    );
  }
}
