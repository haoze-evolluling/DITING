library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/native/db_health_bridge.dart';
import 'package:diting_android/data/native/runtime_event.dart';
import 'package:diting_android/data/native/runtime_log_bridge.dart';
import 'package:diting_android/state/db_health_providers.dart';
import 'package:diting_android/state/runtime_event_providers.dart';
import 'package:diting_android/state/runtime_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

enum IssueLevelFilter { all, warnPlus, errorOnly }

List<RuntimeEvent> filterIssueEvents(
  Iterable<RuntimeEvent> events, {
  required IssueLevelFilter level,
  String? module,
}) {
  return events
      .where((event) {
        if (level == IssueLevelFilter.warnPlus && !event.isWarnOrAbove) {
          return false;
        }
        if (level == IssueLevelFilter.errorOnly && !event.isError) return false;
        if (module != null && event.module != module) return false;
        return true;
      })
      .toList(growable: false);
}

AppErrorCode? issueErrorDefinition(RuntimeEvent event) {
  final direct = AppErrorCatalog.find(event.code);
  if (direct != null) return direct;
  final match = errorCodeInEvent.firstMatch(event.detail);
  return match == null ? null : AppErrorCatalog.find(match.group(1)!);
}

class TroubleshootingIssuesView extends ConsumerStatefulWidget {
  const TroubleshootingIssuesView({
    super.key,
    required this.level,
    required this.module,
    required this.onLevelChanged,
    required this.onModuleChanged,
  });

  final IssueLevelFilter level;
  final String? module;
  final ValueChanged<IssueLevelFilter> onLevelChanged;
  final ValueChanged<String?> onModuleChanged;

  @override
  ConsumerState<TroubleshootingIssuesView> createState() =>
      _TroubleshootingIssuesViewState();
}

class _TroubleshootingIssuesViewState
    extends ConsumerState<TroubleshootingIssuesView>
    with WidgetsBindingObserver {
  bool _busy = false;
  Timer? _poll;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _refreshRuntimeStatus();
      _refreshDbHealth();
    });
  }

  @override
  void dispose() {
    _poll?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refreshRuntimeStatus(force: true);
      _refreshDbHealth();
    }
  }

  Future<void> _refreshDbHealth() async {
    await ref.read(dbWriteHealthProvider.notifier).refresh();
  }

  Future<void> _refreshRuntimeStatus({bool force = false}) async {
    if (_busy && !force) return;
    final status = await ref.read(runtimeLogStatusProvider.notifier).refresh();
    if (!mounted) return;
    _syncPolling(status.capturing);
  }

  void _syncPolling(bool capturing) {
    if (!capturing) {
      _poll?.cancel();
      _poll = null;
      return;
    }
    _poll ??= Timer.periodic(
      const Duration(seconds: 2),
      (_) => _refreshRuntimeStatus(),
    );
  }

  Future<void> _onToggle(bool value) async {
    if (!value) {
      setState(() => _busy = true);
      await ref.read(runtimeLogStatusProvider.notifier).stop();
      if (!mounted) return;
      setState(() => _busy = false);
      _syncPolling(false);
      showAppSnack(context, context.l10n.troubleshootStoppedToast);
      return;
    }
    final confirmed = await showFloatingDialog<bool>(
      context: context,
      child: CommonDialog(
        title: context.l10n.troubleshootStartTitle,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(context.l10n.troubleshootCancel),
          ),
          TextButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(context.l10n.troubleshootConfirmStart),
          ),
        ],
        child: Text(context.l10n.troubleshootStartBody),
      ),
    );
    if (confirmed != true || !mounted) return;
    setState(() => _busy = true);
    final started = await ref.read(runtimeLogStatusProvider.notifier).start();
    if (!mounted) return;
    setState(() => _busy = false);
    _syncPolling(started);
    showAppSnack(
      context,
      started
          ? context.l10n.troubleshootStartedToast
          : context.l10n.troubleshootStartFailedToast,
    );
  }

  Future<void> _onModeToggle(bool detailed) async {
    setState(() => _busy = true);
    await ref.read(runtimeLogStatusProvider.notifier).setMode(detailed);
    if (!mounted) return;
    setState(() => _busy = false);
  }

  String _switchSubtitle(RuntimeLogStatus? status) {
    if (status == null) return context.l10n.troubleshootReadingStatus;
    if (status.capturing) {
      return context.l10n.troubleshootRecording(status.sizeLabel);
    }
    return status.hasLogs
        ? context.l10n.troubleshootStoppedWithLogs(status.sizeLabel)
        : context.l10n.troubleshootStoppedNoLogs;
  }

  String _dbHealthSubtitle(DbWriteHealthSnapshot? health) {
    if (health == null) return context.l10n.troubleshootReadingHealth;
    if (health.healthy) {
      if (!health.probeOk) return context.l10n.troubleshootHealthy;
      return context.l10n.troubleshootHealthyDetail(
        health.probeJournalMode,
        'busy ${health.probeBusyTimeoutMs}ms',
      );
    }
    final cause = health.lastCause.isEmpty
        ? health.probeCause
        : health.lastCause;
    final reason = cause.isEmpty ? '' : '（$cause）';
    final split = _dropBreakdown(health.droppedByReason, context.l10n);
    return context.l10n.troubleshootDropped(
      health.droppedRows,
      split,
      health.openFailures,
      reason,
    );
  }

  static String _dropBreakdown(Map<String, int> byReason, AppL10n l10n) {
    final labels = {
      'overflow': l10n.troubleshootOverflow,
      'tableMissing': l10n.troubleshootTableMissing,
      'noDatabase': l10n.troubleshootNoDatabase,
      'closed': l10n.troubleshootClosed,
    };
    final parts = [
      for (final entry in labels.entries)
        if ((byReason[entry.key] ?? 0) > 0)
          '${entry.value} ${byReason[entry.key]}',
    ];
    return parts.isEmpty ? '' : '（${parts.join(' · ')}）';
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final status = ref.watch(runtimeLogStatusProvider).value;
    final capturing = status?.capturing ?? false;
    final detailed = status?.detailed ?? false;
    final dbHealth = ref.watch(dbWriteHealthProvider).value;
    final asyncEvents = ref.watch(runtimeEventsProvider);
    final events = asyncEvents.value ?? const <RuntimeEvent>[];
    final summary = RuntimeEventSummary(events);
    final modules = (<String>{for (final event in events) event.module}.toList()
      ..sort());
    final filtered = filterIssueEvents(
      events,
      level: widget.level,
      module: widget.module,
    );

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
          child: CommonCard(
            padding: EdgeInsets.zero,
            child: Column(
              children: [
                ListItem.toggle(
                  leading: Icon(
                    capturing
                        ? TablerIcons.circle_check
                        : TablerIcons.player_record,
                    size: 20,
                  ),
                  title: Text(l10n.troubleshootRecordLogs),
                  subtitle: Text(_switchSubtitle(status)),
                  value: capturing,
                  onChanged: _busy ? null : (value) => _onToggle(value),
                ),
                ListItem.toggle(
                  leading: const Icon(TablerIcons.adjustments, size: 20),
                  title: Text(l10n.troubleshootDetailMode),
                  subtitle: Text(l10n.troubleshootDetailModeNote),
                  value: detailed,
                  onChanged: _busy ? null : _onModeToggle,
                ),
              ],
            ),
          ),
        ),
        ListFooter(text: l10n.troubleshootRecordNote),
        if (asyncEvents.isLoading && !asyncEvents.hasValue)
          _statusBlock(label: l10n.troubleshootLogsReading)
        else if (events.isEmpty)
          _statusBlock(
            label: l10n.troubleshootEventsEmpty,
            description: l10n.troubleshootEventsEmptyBody,
          )
        else ...[
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: CommonCard(
              child: StatStrip(
                stats: [
                  StatItem(
                    label: l10n.troubleshootEventsStatTotal,
                    value: '${summary.count}',
                  ),
                  StatItem(
                    label: l10n.troubleshootEventsWarnPlus,
                    value: '${summary.warnOrAbove}',
                    color: colorScheme.warning,
                  ),
                  StatItem(
                    label: l10n.troubleshootEventsStatError,
                    value: '${summary.errors}',
                    color: colorScheme.error,
                  ),
                ],
              ),
            ),
          ),
          if (summary.hasAnomaly)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
              child: InlineNotice(
                message: l10n.troubleshootEventsAnomaly(summary.anomalyCount),
                glyph: TablerIcons.alert_triangle,
                color: colorScheme.errorContainer,
                foregroundColor: colorScheme.onErrorContainer,
              ),
            ),
          _FilterPanel(
            levelLabel: l10n.troubleshootEventsLevel,
            levelChoices: [
              MapEntry(l10n.troubleshootEventsAll, IssueLevelFilter.all),
              MapEntry(
                l10n.troubleshootEventsWarnPlus,
                IssueLevelFilter.warnPlus,
              ),
              MapEntry(
                l10n.troubleshootEventsErrorOnly,
                IssueLevelFilter.errorOnly,
              ),
            ],
            level: widget.level,
            onLevel: widget.onLevelChanged,
            moduleLabel: l10n.troubleshootEventsModule,
            moduleChoices: modules.length > 1
                ? [
                    MapEntry<String, String?>(
                      l10n.troubleshootEventsModuleAll,
                      null,
                    ),
                    for (final module in modules)
                      MapEntry<String, String?>(module, module),
                  ]
                : null,
            module: widget.module,
            onModule: widget.onModuleChanged,
          ),
          if (filtered.isEmpty) ...[
            ListHeader(title: l10n.troubleshootEventsRecentTitle),
            _NoMatch(message: l10n.troubleshootEventsNoMatch),
            ListFooter(text: l10n.troubleshootEventsCount(0)),
          ] else
            generateSection(
              title: l10n.troubleshootEventsRecentTitle,
              items: [
                for (final event in filtered.reversed) _EventRow(event: event),
              ],
              footer: l10n.troubleshootEventsCount(filtered.length),
            ),
        ],
        generateSection(
          title: l10n.troubleshootLocalDb,
          items: [
            ListItem(
              leading: Icon(
                (dbHealth?.healthy ?? true)
                    ? TablerIcons.circle_check
                    : TablerIcons.alert_triangle,
                color: (dbHealth?.healthy ?? true) ? null : colorScheme.error,
                size: 20,
              ),
              title: Text(l10n.troubleshootWriteStatus),
              subtitle: Text(_dbHealthSubtitle(dbHealth)),
              onTap: _refreshDbHealth,
            ),
          ],
          footer: l10n.troubleshootWriteStatusNote,
        ),
        ListFooter(text: l10n.troubleshootCaptureWarning),
        const SizedBox(height: 24),
      ],
    );
  }

  Widget _statusBlock({required String label, String? description}) {
    return Padding(
      padding: const EdgeInsets.only(top: 48),
      child: NullStatus(
        label: label,
        description: description,
        illustration: NullStatusIllustration.logs,
      ),
    );
  }
}

class _FilterPanel extends StatelessWidget {
  const _FilterPanel({
    required this.levelLabel,
    required this.levelChoices,
    required this.level,
    required this.onLevel,
    required this.moduleLabel,
    required this.moduleChoices,
    required this.module,
    required this.onModule,
  });

  final String levelLabel;
  final List<MapEntry<String, IssueLevelFilter>> levelChoices;
  final IssueLevelFilter level;
  final ValueChanged<IssueLevelFilter> onLevel;

  final String moduleLabel;
  final List<MapEntry<String, String?>>? moduleChoices;
  final String? module;
  final ValueChanged<String?> onModule;

  @override
  Widget build(BuildContext context) {
    final moduleChoices = this.moduleChoices;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 18, 16, 0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _FilterCaption(levelLabel),
          const SizedBox(height: 8),
          ChipRow(
            children: [
              for (final choice in levelChoices)
                FilterPill(
                  label: choice.key,
                  selected: choice.value == level,
                  onPressed: choice.value == level
                      ? null
                      : () => onLevel(choice.value),
                ),
            ],
          ),
          if (moduleChoices != null) ...[
            const SizedBox(height: 16),
            _FilterCaption(moduleLabel),
            const SizedBox(height: 8),
            ChipRow(
              children: [
                for (final choice in moduleChoices)
                  FilterPill(
                    label: choice.key,
                    selected: choice.value == module,
                    onPressed: choice.value == module
                        ? null
                        : () => onModule(choice.value),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

class _FilterCaption extends StatelessWidget {
  const _FilterCaption(this.label);

  final String label;

  @override
  Widget build(BuildContext context) {
    return Text(
      label,
      style: AppTextRole.supportingText
          .of(context)
          .copyWith(fontWeight: FontWeight.w600),
    );
  }
}

class _NoMatch extends StatelessWidget {
  const _NoMatch({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
      child: CommonCard(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 22),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.center,
          spacing: 8,
          children: [
            Icon(
              TablerIcons.filter,
              size: 18,
              color: context.colorScheme.onSurfaceVariant,
            ),
            Flexible(
              child: Text(
                message,
                style: AppTextRole.supportingText.of(context),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _EventRow extends StatelessWidget {
  const _EventRow({required this.event});

  final RuntimeEvent event;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final definition = issueErrorDefinition(event);
    final (glyph, color) = event.isError
        ? (TablerIcons.alert_circle, colorScheme.error)
        : event.isWarnOrAbove
        ? (TablerIcons.alert_triangle, colorScheme.warning)
        : (TablerIcons.info_circle, colorScheme.onSurfaceVariant);
    final timeText = event.timeText.length >= 19
        ? event.timeText.substring(11, 19)
        : event.timeText;
    final subtitle = definition == null
        ? (event.detail.isEmpty ? event.code : '${event.code}  ${event.detail}')
        : '${definition.code} · ${definition.title(l10n)}';
    return ListItem(
      leading: Icon(glyph, size: 18, color: color),
      title: Text(
        '${event.levelName} · ${event.module}',
        style: AppTextRole.supportingText
            .of(context)
            .copyWith(
              color: event.isWarnOrAbove ? color : colorScheme.onSurfaceVariant,
              fontWeight: event.isWarnOrAbove ? FontWeight.w600 : null,
            ),
      ),
      subtitle: Text(subtitle, maxLines: 3, overflow: TextOverflow.ellipsis),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          Text(
            timeText,
            style: AppTextRole.micro
                .of(context)
                .copyWith(
                  color: colorScheme.onSurfaceVariant,
                  fontFeatures: appTabularFigures,
                ),
          ),
          if (definition != null)
            Icon(
              TablerIcons.chevron_right,
              size: 16,
              color: colorScheme.onSurfaceVariant,
            ),
        ],
      ),
      onTap: definition == null
          ? null
          : () => context.push(errorCodeDetailsPath(definition.code)),
    );
  }
}
