library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/db_health_bridge.dart';
import 'package:diting_android/data/native/runtime_log_bridge.dart';
import 'package:diting_android/state/db_health_providers.dart';
import 'package:diting_android/state/runtime_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class RecordingSettingsCard extends ConsumerStatefulWidget {
  const RecordingSettingsCard({super.key});

  @override
  ConsumerState<RecordingSettingsCard> createState() =>
      _RecordingSettingsCardState();
}

class _RecordingSettingsCardState extends ConsumerState<RecordingSettingsCard>
    with WidgetsBindingObserver, PageVisibilityMixin<RecordingSettingsCard> {
  bool _busy = false;
  bool _capturing = false;
  bool _visible = false;
  bool _foreground = true;
  bool _started = false;
  Timer? _poll;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final lifecycleState = WidgetsBinding.instance.lifecycleState;
    _foreground =
        lifecycleState == null || lifecycleState == AppLifecycleState.resumed;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _started = true;
      _refreshStatus();
    });
  }

  @override
  void dispose() {
    _poll?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void onPageVisibilityChanged(bool visible) {
    _visible = visible;
    _syncPolling();
    if (visible && _started) {
      _refreshStatus(force: true);
    }
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final foreground = state == AppLifecycleState.resumed;
    if (_foreground == foreground) return;
    _foreground = foreground;
    _syncPolling();
    if (foreground) {
      _refreshStatus(force: true);
    }
  }

  Future<void> _refreshStatus({bool force = false}) async {
    if (_busy && !force) return;
    final status = await ref.read(runtimeLogStatusProvider.notifier).refresh();
    if (!mounted) return;
    _capturing = status.capturing;
    _syncPolling();
  }

  void _syncPolling() {
    if (_capturing && _visible && _foreground) {
      _poll ??= Timer.periodic(const Duration(seconds: 2), (_) {
        if (_visible && _foreground) {
          _refreshStatus();
        }
      });
    } else {
      _poll?.cancel();
      _poll = null;
    }
  }

  Future<void> _onToggle(bool value) async {
    if (!value) {
      setState(() => _busy = true);
      await ref.read(runtimeLogStatusProvider.notifier).stop();
      if (!mounted) return;
      setState(() => _busy = false);
      _capturing = false;
      _syncPolling();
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
    _capturing = started;
    _syncPolling();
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

  String _switchSubtitle(AppL10n l10n, RuntimeLogStatus? status) {
    if (status == null) return l10n.troubleshootReadingStatus;
    if (status.capturing) {
      return l10n.troubleshootRecording(status.sizeLabel);
    }
    return status.hasLogs
        ? l10n.troubleshootStoppedWithLogs(status.sizeLabel)
        : l10n.troubleshootStoppedNoLogs;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    ref.listen<AsyncValue<RuntimeLogStatus>>(runtimeLogStatusProvider, (
      _,
      next,
    ) {
      final status = next.value;
      if (status != null) {
        _capturing = status.capturing;
        _syncPolling();
      }
    });
    final status = ref.watch(runtimeLogStatusProvider).value;
    final capturing = status?.capturing ?? false;
    final detailed = status?.detailed ?? false;
    return generateGroup([
      ListItem.toggle(
        leading: Icon(
          capturing ? TablerIcons.circle_check : TablerIcons.player_record,
          size: 20,
        ),
        title: Text(l10n.troubleshootRecordLogs),
        subtitle: Text(_switchSubtitle(l10n, status)),
        value: capturing,
        onChanged: _busy ? null : (value) => _onToggle(value),
      ),
      ListItem.toggle(
        leading: const Icon(TablerIcons.adjustments, size: 20),
        title: Text(l10n.troubleshootDetailMode),
        value: detailed,
        onChanged: _busy ? null : _onModeToggle,
      ),
    ]);
  }
}

class DbHealthStatusCard extends ConsumerStatefulWidget {
  const DbHealthStatusCard({super.key});

  @override
  ConsumerState<DbHealthStatusCard> createState() => _DbHealthStatusCardState();
}

class _DbHealthStatusCardState extends ConsumerState<DbHealthStatusCard> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _refresh();
    });
  }

  Future<void> _refresh() => ref.read(dbWriteHealthProvider.notifier).refresh();

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final health = ref.watch(dbWriteHealthProvider).value;
    final healthy = health?.healthy ?? true;
    return ListItem(
      leading: Icon(
        healthy ? TablerIcons.circle_check : TablerIcons.alert_triangle,
        color: healthy ? null : colorScheme.error,
        size: 20,
      ),
      title: Text(l10n.troubleshootWriteStatus),
      subtitle: Text(_subtitle(l10n, health)),
      onTap: _refresh,
    );
  }

  String _subtitle(AppL10n l10n, DbWriteHealthSnapshot? health) {
    if (health == null) return l10n.troubleshootReadingHealth;
    if (health.healthy) {
      if (!health.probeOk) return l10n.troubleshootHealthy;
      return l10n.troubleshootHealthyDetail(
        health.probeJournalMode,
        l10n.troubleshootBusyTimeout(health.probeBusyTimeoutMs),
      );
    }
    final cause = health.lastCause.isEmpty
        ? health.probeCause
        : health.lastCause;
    final reason = cause.isEmpty ? '' : l10n.commonParenthesized(cause);
    final split = _dropBreakdown(health.droppedByReason, l10n);
    return l10n.troubleshootDropped(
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
    return parts.isEmpty ? '' : l10n.commonParenthesized(parts.join(' · '));
  }
}
