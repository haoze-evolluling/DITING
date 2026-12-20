import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/network/http_inspection_bypass_dialog.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// Hosts listed here are never decrypted. The rules are a set keyed by suffix,
/// so the list is sorted for display and deletions write the set back.
class HttpInspectionBypassPage extends ConsumerWidget {
  const HttpInspectionBypassPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final settings = ref.watch(legacySettingsProvider);
    final bypass = settings.httpsBypassRules;
    final actions = [
      IconButtonData(
        glyph: TablerIcons.plus,
        tooltip: l10n.bypassAddTitle,
        onPressed: () => _add(context, ref, settings, bypass),
      ),
    ];
    if (bypass.isEmpty) {
      return CommonScaffold(
        title: l10n.httpInspBypassPageTitle,
        body: PageBody(
          children: [
            generateSection(
              title: l10n.httpInspBypassTitle(0),
              actions: actions,
              items: [
                ListItem(
                  leading: const Icon(TablerIcons.info_circle),
                  title: Text(l10n.httpInspBypassEmpty),
                ),
              ],
            ),
            const SizedBox(height: 24),
          ],
        ),
      );
    }
    final sorted = bypass.toList()..sort();
    return CommonScaffold(
      title: l10n.httpInspBypassPageTitle,
      body: SliverPageBody(
        slivers: [
          const SliverToBoxAdapter(child: SizedBox(height: 8)),
          ...lazySectionSlivers(
            title: l10n.httpInspBypassTitle(sorted.length),
            actions: actions,
            itemCount: sorted.length,
            itemBuilder: (context, index) {
              final rule = sorted[index];
              return ListItem(
                leading: const Icon(TablerIcons.arrows_split, size: 20),
                title: Text(rule, maxLines: 1, overflow: TextOverflow.ellipsis),
                trailing: IconButton(
                  tooltip: l10n.commonDelete,
                  onPressed: () {
                    settings.setHttpsBypassRules({...bypass}..remove(rule));
                    _bump(ref);
                  },
                  icon: const Icon(TablerIcons.trash, size: 20),
                ),
              );
            },
          ),
          const SliverToBoxAdapter(child: SizedBox(height: 24)),
        ],
      ),
    );
  }

  Future<void> _add(
    BuildContext context,
    WidgetRef ref,
    LegacySettings settings,
    Set<String> current,
  ) async {
    final value = await showFloatingDialog<String>(
      context: context,
      child: const HttpInspectionBypassDialog(),
    );
    if (value == null) {
      return;
    }
    settings.setHttpsBypassRules({...current, value});
    _bump(ref);
  }

  static void _bump(WidgetRef ref) =>
      ref.read(legacySettingsRevisionProvider.notifier).bump();
}
