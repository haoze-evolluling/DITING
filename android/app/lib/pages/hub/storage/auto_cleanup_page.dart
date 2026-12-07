// ignore_for_file: sort_child_properties_last
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/pages/hub/storage/auto_cleanup_common.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/auto_cleanup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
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
            title: l10n.autoCleanupCategoriesSection,
            items: [
              for (final category in AutoCleanupCategory.values)
                ListItem(
                  leading: Icon(autoCleanupIcon(category), size: 20),
                  title: Text(category.title(l10n)),
                  subtitle: Text(
                    _summary(l10n, category, settings.policy(category)),
                  ),
                  trailing: const Icon(TablerIcons.chevron_right, size: 18),
                  onTap: () =>
                      context.push(HubPaths.autoCleanupCategoryOf(category.id)),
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

  static String _summary(
    AppL10n l10n,
    AutoCleanupCategory category,
    AutoCleanupPolicy policy,
  ) {
    if (!policy.enabled) return l10n.autoCleanupDisabled;
    final cycle = policy.intervalDays == 1
        ? l10n.autoCleanupEveryDay
        : l10n.autoCleanupCycleDays(policy.intervalDays);
    final schedule = '$cycle ${autoCleanupClock(policy.timeMinutes)}';
    final parts = <String>[];
    if (policy.useDays) {
      parts.add(category.retentionPolicy(l10n, policy.keepDays));
    }
    if (policy.useMaxRows) {
      parts.add(category.maxRowsPolicy(l10n, policy.maxRows));
    }
    if (parts.isEmpty) return l10n.autoCleanupPolicyRequired;
    return l10n.autoCleanupSummary(schedule, parts.join(' · '));
  }
}
