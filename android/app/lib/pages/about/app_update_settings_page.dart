library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class AppUpdateSettingsPage extends ConsumerWidget {
  const AppUpdateSettingsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final autoUpdate = ref.watch(appAutoUpdateProvider);
    return CommonScaffold(
      title: l10n.aboutUpdateSettings,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.aboutUpdateSection,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.rotate_clockwise),
                title: Text(l10n.aboutAutoUpdate),
                subtitle: Text(
                  autoUpdate ? l10n.aboutAutoUpdateOn : l10n.aboutAutoUpdateOff,
                ),
                value: autoUpdate,
                onChanged: ref.read(appAutoUpdateProvider.notifier).toggle,
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
