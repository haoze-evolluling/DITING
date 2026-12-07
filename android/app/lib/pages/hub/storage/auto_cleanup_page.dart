// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/state/auto_cleanup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class AutoCleanupPage extends ConsumerWidget {
  const AutoCleanupPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final settings = ref.watch(autoCleanupSettingsProvider);
    final l10n = context.l10n;
    return CommonScaffold(
      title: l10n.autoCleanupTitle,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.autoCleanupScopeSection,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.layers_intersect, size: 20),
                title: Text(l10n.autoCleanupAllModesTitle),
                subtitle: Text(l10n.autoCleanupAllModesBody),
              ),
              ListItem(
                leading: const Icon(TablerIcons.battery_charging, size: 20),
                title: Text(l10n.autoCleanupBackgroundTitle),
                subtitle: Text(l10n.autoCleanupBackgroundBody),
              ),
            ],
          ),
          generateSection(
            title: l10n.autoCleanupCategoriesSection,
            items: [
              for (final category in AutoCleanupCategory.values)
                ListItem(
                  leading: Icon(_iconFor(category), size: 20),
                  title: Text(category.title(l10n)),
                  subtitle: Text(
                    _summary(l10n, category, settings.policy(category)),
                  ),
                  trailing: const Icon(TablerIcons.chevron_right, size: 18),
                  onTap: () => _edit(context, ref, category, settings),
                ),
            ],
            footer: l10n.autoCleanupFooter,
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: Text(
              l10n.autoCleanupFileNote,
              style: AppTextRole.supportingText.of(context),
            ),
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  Future<void> _edit(
    BuildContext context,
    WidgetRef ref,
    AutoCleanupCategory category,
    AutoCleanupSettings settings,
  ) async {
    final updated = await showFloatingDialog<AutoCleanupPolicy>(
      context: context,
      child: _CategoryDialog(
        category: category,
        initial: settings.policy(category),
      ),
    );
    if (updated == null) return;
    ref.read(autoCleanupSettingsProvider.notifier).update(category, updated);
  }

  static String _summary(
    AppL10n l10n,
    AutoCleanupCategory category,
    AutoCleanupPolicy policy,
  ) {
    if (!policy.enabled) return l10n.autoCleanupDisabled;
    final cycle = policy.intervalDays == 1
        ? l10n.autoCleanupEveryDay
        : l10n.autoCleanupCycleDays(policy.intervalDays);
    final schedule = '$cycle ${_clock(policy.timeMinutes)}';
    final parts = <String>[];
    if (policy.useDays) {
      parts.add(l10n.autoCleanupPolicyDays(policy.keepDays));
    }
    if (policy.useMaxRows) {
      parts.add(category.maxRowsPolicy(l10n, policy.maxRows));
    }
    if (parts.isEmpty) return l10n.autoCleanupPolicyRequired;
    return l10n.autoCleanupSummary(schedule, parts.join(' · '));
  }

  static IconData _iconFor(AutoCleanupCategory category) => switch (category) {
    AutoCleanupCategory.dnsLogs => TablerIcons.logs,
    AutoCleanupCategory.httpLogs => TablerIcons.link,
    AutoCleanupCategory.raceLogs => TablerIcons.bolt,
    AutoCleanupCategory.bootstrapLogs => TablerIcons.database,
    AutoCleanupCategory.trafficStats => TablerIcons.chart_bar,
    AutoCleanupCategory.runtimeLogs => TablerIcons.activity,
    AutoCleanupCategory.crashLogs => TablerIcons.bug,
    AutoCleanupCategory.dnsCache => TablerIcons.router,
  };
}

class _CategoryDialog extends StatefulWidget {
  const _CategoryDialog({required this.category, required this.initial});

  final AutoCleanupCategory category;
  final AutoCleanupPolicy initial;

  @override
  State<_CategoryDialog> createState() => _CategoryDialogState();
}

class _CategoryDialogState extends State<_CategoryDialog> {
  late bool _enabled = widget.initial.enabled;
  late bool _useDays = widget.initial.useDays;
  late bool _useMaxRows = widget.initial.useMaxRows;
  late int _timeMinutes = widget.initial.timeMinutes;
  late final _interval = TextEditingController(
    text: '${widget.initial.intervalDays}',
  );
  late final _keepDays = TextEditingController(
    text: '${widget.initial.keepDays}',
  );
  late final _maxRows = TextEditingController(
    text:
        '${widget.initial.maxRows > 0 ? widget.initial.maxRows : _defaultRows}',
  );
  String? _error;

  int get _defaultRows => widget.category.isFileBased ? 20 : 100000;

  @override
  void dispose() {
    _interval.dispose();
    _keepDays.dispose();
    _maxRows.dispose();
    super.dispose();
  }

  Future<void> _pickTime() async {
    final picked = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(
        hour: _timeMinutes ~/ 60,
        minute: _timeMinutes % 60,
      ),
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(alwaysUse24HourFormat: true),
        child: child!,
      ),
    );
    if (picked == null) return;
    setState(() => _timeMinutes = picked.hour * 60 + picked.minute);
  }

  void _toggleMaxRows(bool value) {
    setState(() {
      _useMaxRows = value;
      if (value && (int.tryParse(_maxRows.text) ?? 0) <= 0) {
        _maxRows.text = '$_defaultRows';
      }
    });
  }

  void _submit() {
    if (!_enabled) {
      Navigator.of(context).pop(
        AutoCleanupPolicy(
          enabled: false,
          intervalDays: _intervalValue,
          timeMinutes: _timeMinutes,
          useDays: _useDays,
          keepDays: _keepDaysValue,
          useMaxRows: _useMaxRows,
          maxRows: _useMaxRows ? _maxRowsValue : 0,
        ),
      );
      return;
    }

    if (!_useDays && !_useMaxRows) {
      setState(() => _error = context.l10n.autoCleanupPolicyRequired);
      return;
    }
    final interval = int.tryParse(_interval.text);
    if (interval == null ||
        interval < AutoCleanupPolicy.minIntervalDays ||
        interval > AutoCleanupPolicy.maxIntervalDays) {
      setState(
        () => _error = context.l10n.autoCleanupRange(
          AutoCleanupPolicy.minIntervalDays,
          AutoCleanupPolicy.maxIntervalDays,
        ),
      );
      return;
    }
    final keepDays = int.tryParse(_keepDays.text);
    if (_useDays &&
        (keepDays == null ||
            keepDays < 1 ||
            keepDays > AutoCleanupPolicy.maxKeepDays)) {
      setState(
        () => _error = context.l10n.autoCleanupRange(
          1,
          AutoCleanupPolicy.maxKeepDays,
        ),
      );
      return;
    }
    final maxRows = int.tryParse(_maxRows.text);
    if (_useMaxRows &&
        (maxRows == null ||
            maxRows < 1 ||
            maxRows > widget.category.maxRowsLimit)) {
      setState(
        () => _error = context.l10n.autoCleanupRange(
          1,
          widget.category.maxRowsLimit,
        ),
      );
      return;
    }

    Navigator.of(context).pop(
      AutoCleanupPolicy(
        enabled: true,
        intervalDays: interval,
        timeMinutes: _timeMinutes,
        useDays: _useDays,
        keepDays: keepDays ?? 7,
        useMaxRows: _useMaxRows,
        maxRows: _useMaxRows ? maxRows! : 0,
      ),
    );
  }

  int get _intervalValue => int.tryParse(_interval.text) ?? 1;

  int get _keepDaysValue => int.tryParse(_keepDays.text) ?? 7;

  int get _maxRowsValue => int.tryParse(_maxRows.text) ?? _defaultRows;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final category = widget.category;
    return CommonDialog(
      title: category.title(l10n),
      hasFields: true,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 8,
        children: [
          Text(
            category.description(l10n),
            style: AppTextRole.supportingText.of(context),
          ),
          ListItem.toggle(
            padding: EdgeInsets.zero,
            title: Text(l10n.autoCleanupEnabled),
            value: _enabled,
            onChanged: (value) => setState(() => _enabled = value),
          ),
          if (_enabled) ...[
            const Divider(height: 1),
            _NumberRow(
              label: l10n.autoCleanupCycle,
              controller: _interval,
              suffix: l10n.autoCleanupDaysUnit,
              maxLength: 2,
            ),
            ListItem(
              padding: EdgeInsets.zero,
              leading: const Icon(TablerIcons.clock, size: 20),
              title: Text(l10n.autoCleanupTime),
              subtitle: Text(_clock(_timeMinutes)),
              trailing: const Icon(TablerIcons.chevron_right, size: 18),
              onTap: _pickTime,
            ),
            const Divider(height: 1),
            Text(
              l10n.autoCleanupPolicy,
              style: AppTextRole.sectionLabel.of(context),
            ),
            ListItem.toggle(
              padding: EdgeInsets.zero,
              title: Text(l10n.autoCleanupUseDays),
              value: _useDays,
              onChanged: (value) => setState(() => _useDays = value),
            ),
            if (_useDays)
              _NumberRow(
                label: l10n.autoCleanupKeepDays,
                controller: _keepDays,
                suffix: l10n.autoCleanupDaysUnit,
                maxLength: 3,
              ),
            ListItem.toggle(
              padding: EdgeInsets.zero,
              title: Text(category.maxRowsToggleLabel(l10n)),
              value: _useMaxRows,
              onChanged: _toggleMaxRows,
            ),
            if (_useMaxRows)
              _NumberRow(
                label: category.maxRowsLabel(l10n),
                controller: _maxRows,
                suffix: category.unitLabel(l10n),
                maxLength: 8,
              ),
            Text(
              l10n.autoCleanupPolicyEitherNote,
              style: AppTextRole.supportingText.of(context),
            ),
          ],
          if (_error != null)
            Text(
              _error!,
              style: AppTextRole.supportingText
                  .of(context)
                  .copyWith(color: context.colorScheme.error),
            ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(l10n.uiCancel),
        ),
        TextButton(onPressed: _submit, child: Text(l10n.commonSave)),
      ],
    );
  }
}

class _NumberRow extends StatelessWidget {
  const _NumberRow({
    required this.label,
    required this.controller,
    required this.suffix,
    required this.maxLength,
  });

  final String label;
  final TextEditingController controller;
  final String suffix;
  final int maxLength;

  @override
  Widget build(BuildContext context) {
    return Row(
      spacing: 12,
      children: [
        Expanded(child: Text(label, style: AppTextRole.rowTitle.of(context))),
        SizedBox(
          width: 128,
          child: TextField(
            controller: controller,
            textAlign: TextAlign.end,
            keyboardType: TextInputType.number,
            inputFormatters: [
              FilteringTextInputFormatter.digitsOnly,
              LengthLimitingTextInputFormatter(maxLength),
            ],
            decoration: InputDecoration(isDense: true, suffixText: suffix),
          ),
        ),
      ],
    );
  }
}

String _clock(int minutes) {
  String two(int value) => value.toString().padLeft(2, '0');
  return '${two(minutes ~/ 60)}:${two(minutes % 60)}';
}
