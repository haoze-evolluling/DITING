// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/pages/hub/storage/auto_cleanup_common.dart';
import 'package:diting_android/state/auto_cleanup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class AutoCleanupCategoryPage extends ConsumerWidget {
  const AutoCleanupCategoryPage({super.key, required this.categoryId});

  final String categoryId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final category =
        AutoCleanupCategory.fromId(categoryId) ?? AutoCleanupCategory.dnsLogs;
    final policy = ref.watch(autoCleanupSettingsProvider).policy(category);
    return CommonScaffold(
      title: category.title(l10n),
      body: PageBody(
        children: [
          if (policy.enabled && !policy.hasPolicy)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
              child: InlineNotice(message: l10n.autoCleanupPolicyRequired),
            ),
          generateSection(
            items: [
              ListItem.toggle(
                leading: Icon(autoCleanupIcon(category), size: 20),
                title: Text(l10n.autoCleanupEnabled),
                subtitle: Text(category.description(l10n)),
                value: policy.enabled,
                onChanged: (value) =>
                    _save(ref, category, policy.copyWith(enabled: value)),
              ),
            ],
          ),
          if (policy.enabled) ...[
            generateSection(
              title: l10n.autoCleanupCycle,
              items: [
                ListItem.input(
                  leading: const Icon(TablerIcons.calendar_repeat, size: 20),
                  title: Text(l10n.autoCleanupInterval),
                  subtitle: Text(
                    policy.intervalDays == 1
                        ? l10n.autoCleanupEveryDay
                        : l10n.autoCleanupCycleDays(policy.intervalDays),
                  ),
                  dialogTitle: l10n.autoCleanupInterval,
                  value: '${policy.intervalDays}',
                  suffixText: l10n.autoCleanupDaysUnit,
                  keyboardType: TextInputType.number,
                  maxLength: 2,
                  validator: (raw) => _validateRange(
                    l10n,
                    raw,
                    AutoCleanupPolicy.minIntervalDays,
                    AutoCleanupPolicy.maxIntervalDays,
                  ),
                  onChanged: (raw) {
                    final value = int.tryParse(raw ?? '');
                    if (value != null) {
                      _save(
                        ref,
                        category,
                        policy.copyWith(intervalDays: value),
                      );
                    }
                  },
                ),
                ListItem(
                  leading: const Icon(TablerIcons.clock, size: 20),
                  title: Text(l10n.autoCleanupTime),
                  subtitle: Text(autoCleanupClock(policy.timeMinutes)),
                  trailing: const Icon(TablerIcons.chevron_right, size: 18),
                  onTap: () => _pickTime(context, ref, category, policy),
                ),
              ],
              footer: l10n.autoCleanupCycleNote,
            ),
            generateSection(
              title: l10n.autoCleanupPolicy,
              items: [
                ListItem.toggle(
                  leading: const Icon(TablerIcons.calendar_stats, size: 20),
                  title: Text(l10n.autoCleanupUseDays),
                  value: policy.useDays,
                  onChanged: (value) =>
                      _save(ref, category, policy.copyWith(useDays: value)),
                ),
                if (policy.useDays)
                  ListItem.input(
                    leading: const Icon(TablerIcons.hourglass, size: 20),
                    title: Text(l10n.autoCleanupKeepDays),
                    subtitle: Text(
                      category.retentionPolicy(l10n, policy.keepDays),
                    ),
                    dialogTitle: l10n.autoCleanupKeepDays,
                    value: '${policy.keepDays}',
                    suffixText: l10n.autoCleanupDaysUnit,
                    keyboardType: TextInputType.number,
                    maxLength: 3,
                    validator: (raw) => _validateRange(
                      l10n,
                      raw,
                      1,
                      AutoCleanupPolicy.maxKeepDays,
                    ),
                    onChanged: (raw) {
                      final value = int.tryParse(raw ?? '');
                      if (value != null) {
                        _save(ref, category, policy.copyWith(keepDays: value));
                      }
                    },
                  ),
                ListItem.toggle(
                  leading: Icon(_limitIcon(category), size: 20),
                  title: Text(category.maxRowsToggleLabel(l10n)),
                  value: policy.useMaxRows,
                  onChanged: (value) => _save(
                    ref,
                    category,
                    policy.copyWith(
                      useMaxRows: value,
                      maxRows: value && policy.maxRows <= 0
                          ? _defaultMaxRows(category)
                          : policy.maxRows,
                    ),
                  ),
                ),
                if (policy.useMaxRows)
                  ListItem.input(
                    leading: Icon(_limitIcon(category), size: 20),
                    title: Text(category.maxRowsLabel(l10n)),
                    subtitle: Text(
                      category.maxRowsPolicy(l10n, policy.maxRows),
                    ),
                    dialogTitle: category.maxRowsLabel(l10n),
                    value: '${policy.maxRows}',
                    suffixText: category.unitLabel(l10n),
                    keyboardType: TextInputType.number,
                    maxLength: '${category.maxRowsLimit}'.length,
                    validator: (raw) =>
                        _validateRange(l10n, raw, 1, category.maxRowsLimit),
                    onChanged: (raw) {
                      final value = int.tryParse(raw ?? '');
                      if (value != null) {
                        _save(ref, category, policy.copyWith(maxRows: value));
                      }
                    },
                  ),
              ],
              footer: l10n.autoCleanupPolicyEitherNote,
            ),
          ],
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  static IconData _limitIcon(AutoCleanupCategory category) =>
      category.isFileBased ? TablerIcons.files : TablerIcons.database;

  static int _defaultMaxRows(AutoCleanupCategory category) =>
      category.isFileBased ? 20 : 100000;

  static String? _validateRange(AppL10n l10n, String? raw, int min, int max) {
    final value = int.tryParse(raw ?? '');
    if (value == null || value < min || value > max) {
      return l10n.autoCleanupRange(min, max);
    }
    return null;
  }

  static void _save(
    WidgetRef ref,
    AutoCleanupCategory category,
    AutoCleanupPolicy policy,
  ) {
    ref.read(autoCleanupSettingsProvider.notifier).update(category, policy);
  }

  static Future<void> _pickTime(
    BuildContext context,
    WidgetRef ref,
    AutoCleanupCategory category,
    AutoCleanupPolicy policy,
  ) async {
    final picked = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(
        hour: policy.timeMinutes ~/ 60,
        minute: policy.timeMinutes % 60,
      ),
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(alwaysUse24HourFormat: true),
        child: child!,
      ),
    );
    if (picked == null) return;
    _save(
      ref,
      category,
      policy.copyWith(timeMinutes: picked.hour * 60 + picked.minute),
    );
  }
}
