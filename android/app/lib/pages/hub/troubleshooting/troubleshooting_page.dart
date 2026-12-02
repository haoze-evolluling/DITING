library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/runtime_event.dart';
import 'package:diting_android/pages/hub/troubleshooting/error_report_sheet.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_codes_view.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_issues_view.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_logs_view.dart';
import 'package:diting_android/state/db_health_providers.dart';
import 'package:diting_android/state/runtime_event_providers.dart';
import 'package:diting_android/state/runtime_log_providers.dart';
import 'package:diting_android/state/troubleshooting_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/confirm_dialog.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

enum TroubleshootingTab { issues, codes, logs }

class TroubleshootingPage extends ConsumerStatefulWidget {
  const TroubleshootingPage({
    super.key,
    this.initialTab = TroubleshootingTab.issues,
  });

  final TroubleshootingTab initialTab;

  @override
  ConsumerState<TroubleshootingPage> createState() =>
      _TroubleshootingPageState();
}

class _TroubleshootingPageState extends ConsumerState<TroubleshootingPage> {
  late TroubleshootingTab _tab;
  IssueLevelFilter _level = IssueLevelFilter.all;
  String? _module;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _tab = widget.initialTab;
  }

  List<CommonPopupMenuItem> _menuItems(
    AppL10n l10n,
    bool hasEvents,
    bool hasLogs,
  ) {
    switch (_tab) {
      case TroubleshootingTab.issues:
        return [
          CommonPopupMenuItem(
            label: l10n.troubleshootLogsRefresh,
            glyph: TablerIcons.refresh,
            onPressed: _refreshIssues,
          ),
          CommonPopupMenuItem(
            label: l10n.troubleshootEventsExport,
            glyph: TablerIcons.send,
            onPressed: hasEvents && !_busy ? _exportEvents : null,
          ),
          CommonPopupMenuItem(
            label: l10n.errorReportExport,
            glyph: TablerIcons.file_export,
            onPressed: () => showErrorReportSheet(context),
          ),
        ];
      case TroubleshootingTab.codes:
        return [
          CommonPopupMenuItem(
            label: l10n.errorReportExport,
            glyph: TablerIcons.file_export,
            onPressed: () => showErrorReportSheet(context),
          ),
        ];
      case TroubleshootingTab.logs:
        final canAct = hasLogs && !_busy;
        return [
          CommonPopupMenuItem(
            label: l10n.troubleshootLogsRefresh,
            glyph: TablerIcons.refresh,
            onPressed: _refreshLogs,
          ),
          CommonPopupMenuItem(
            label: l10n.troubleshootLogsShareAll,
            glyph: TablerIcons.send,
            onPressed: canAct ? _shareAll : null,
          ),
          CommonPopupMenuItem(
            label: l10n.troubleshootLogsDownloadAll,
            glyph: TablerIcons.cloud_download,
            onPressed: canAct ? _downloadAll : null,
          ),
          CommonPopupMenuItem(
            label: l10n.troubleshootLogsClearAll,
            glyph: TablerIcons.trash,
            danger: true,
            onPressed: canAct ? _clearAll : null,
          ),
        ];
    }
  }

  Future<void> _refreshIssues() async {
    ref.invalidate(runtimeEventsProvider);
    await ref.read(runtimeEventsProvider.future);
    await ref.read(runtimeLogStatusProvider.notifier).refresh();
    await ref.read(dbWriteHealthProvider.notifier).refresh();
  }

  Future<void> _refreshLogs() =>
      ref.read(troubleshootingLogsProvider.notifier).refresh();

  Future<void> _exportEvents() async {
    if (_busy) return;
    final events =
        ref.read(runtimeEventsProvider).value ?? const <RuntimeEvent>[];
    final filtered = filterIssueEvents(events, level: _level, module: _module);
    if (filtered.isEmpty) return;
    setState(() => _busy = true);
    final shared = await ref
        .read(runtimeLogBridgeProvider)
        .shareText(
          text: filtered.map((event) => event.raw).join('\n'),
          name: 'runtime-events.txt',
        );
    if (!mounted) return;
    setState(() => _busy = false);
    showAppSnack(
      context,
      shared
          ? context.l10n.troubleshootLogsShared
          : context.l10n.troubleshootLogsShareFailed,
    );
  }

  Future<void> _shareAll() async {
    if (_busy) return;
    setState(() => _busy = true);
    final shared = await ref.read(troubleshootingLogBridgeProvider).shareAll();
    if (!mounted) return;
    setState(() => _busy = false);
    showAppSnack(
      context,
      shared
          ? context.l10n.troubleshootLogsShared
          : context.l10n.troubleshootLogsShareFailed,
    );
  }

  Future<void> _downloadAll() async {
    if (_busy) return;
    setState(() => _busy = true);
    final result = await ref
        .read(troubleshootingLogBridgeProvider)
        .downloadAll();
    if (!mounted) return;
    setState(() => _busy = false);
    showAppSnack(
      context,
      result.ok
          ? context.l10n.troubleshootLogsDownloadedCount(result.saved)
          : context.l10n.troubleshootLogsDownloadFailed,
    );
  }

  Future<void> _clearAll() async {
    if (_busy) return;
    final confirmed = await showDestructiveConfirm(
      context,
      title: context.l10n.troubleshootLogsClearAllTitle,
      message: Text(context.l10n.troubleshootLogsClearAllBody),
    );
    if (!confirmed || !mounted) return;
    setState(() => _busy = true);
    final result = await ref.read(troubleshootingLogBridgeProvider).clearAll();
    await _refreshLogs();
    if (!mounted) return;
    setState(() => _busy = false);
    showAppSnack(
      context,
      result.total > 0
          ? context.l10n.troubleshootLogsClearedAll(
              result.runtime,
              result.crash,
            )
          : context.l10n.troubleshootLogsEmpty,
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final hasEvents = ref.watch(
      runtimeEventsProvider.select(
        (events) => events.value?.isNotEmpty ?? false,
      ),
    );
    final hasLogs = ref.watch(
      troubleshootingLogsProvider.select(
        (logs) => logs.value?.isNotEmpty ?? false,
      ),
    );
    return CommonScaffold(
      title: l10n.troubleshootTitle,
      menuItems: _menuItems(l10n, hasEvents, hasLogs),
      body: SliverPageBody(
        slivers: [
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 4),
              child: SegmentedControl<TroubleshootingTab>(
                segments: [
                  (TroubleshootingTab.issues, l10n.troubleshootEventsTitle),
                  (TroubleshootingTab.codes, l10n.errorCodesTitle),
                  (TroubleshootingTab.logs, l10n.troubleshootLogsTitle),
                ],
                value: _tab,
                onChanged: (value) => setState(() => _tab = value),
              ),
            ),
          ),
          switch (_tab) {
            TroubleshootingTab.issues => TroubleshootingIssuesView(
              level: _level,
              module: _module,
              onLevelChanged: (value) => setState(() => _level = value),
              onModuleChanged: (value) => setState(() => _module = value),
            ),
            TroubleshootingTab.codes => const SliverToBoxAdapter(
              child: TroubleshootingCodesView(),
            ),
            TroubleshootingTab.logs => const SliverToBoxAdapter(
              child: TroubleshootingLogsView(),
            ),
          },
        ],
      ),
    );
  }
}
