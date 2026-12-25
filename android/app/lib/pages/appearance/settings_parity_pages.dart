library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/notification_bridge.dart';
import 'package:diting_android/data/native/permissions_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/appearance/appearance_inputs.dart';
import 'package:diting_android/pages/appearance/notification_stats_section.dart';
import 'package:diting_android/state/notification_stats_providers.dart';
import 'package:diting_android/state/permission_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/nav_entry_row.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ThemeNotificationPage extends ConsumerStatefulWidget {
  const ThemeNotificationPage({super.key});

  @override
  ConsumerState<ThemeNotificationPage> createState() =>
      _ThemeNotificationPageState();
}

class _ThemeNotificationPageState extends ConsumerState<ThemeNotificationPage> {
  late final TextEditingController _running;
  late final TextEditingController _stopped;
  Timer? _refreshDebounce;

  @override
  void initState() {
    super.initState();
    final settings = ref.read(notificationSettingsProvider);
    _running = TextEditingController(text: settings.runningText);
    _stopped = TextEditingController(text: settings.stoppedText);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      writeNotificationStatLabels(
        ref.read(legacySettingsProvider),
        context.l10n,
      );
    });
  }

  @override
  void dispose() {
    _refreshDebounce?.cancel();
    _running.dispose();
    _stopped.dispose();
    super.dispose();
  }

  void _refreshNotification() {
    _refreshDebounce?.cancel();
    _refreshDebounce = Timer(const Duration(milliseconds: 300), () {
      ref.read(notificationBridgeProvider).refresh();
    });
  }

  @override
  Widget build(BuildContext context) {
    final settings = ref.watch(notificationSettingsProvider);
    final notifier = ref.read(notificationSettingsProvider.notifier);
    return CommonScaffold(
      title: context.l10n.appearanceNotification,
      body: PageBody(
        children: [
          generateSection(
            title: context.l10n.notificationPersistentSection,
            items: [
              ListItem.toggle(
                title: Text(context.l10n.notificationPersistent),
                leading: const Icon(TablerIcons.bell),
                value: settings.persistent,
                onChanged: (value) {
                  notifier.setPersistent(value);
                  _refreshNotification();
                },
              ),
            ],
          ),
          NotificationStatsSection(
            enabled: settings.persistent,
            onChanged: _refreshNotification,
          ),
          ListHeader(title: context.l10n.notificationTextSection),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: FieldGroupCard(
              children: [
                LabeledTextField(
                  label: context.l10n.notificationTextRunning,
                  controller: _running,
                  minLines: 2,
                  hintText: context.l10n.notificationTextHint,
                  onChanged: (value) {
                    notifier.setRunningText(value);
                    _refreshNotification();
                  },
                ),
                LabeledTextField(
                  label: context.l10n.notificationTextStopped,
                  controller: _stopped,
                  minLines: 2,
                  hintText: context.l10n.notificationTextHint,
                  onChanged: (value) {
                    notifier.setStoppedText(value);
                    _refreshNotification();
                  },
                ),
              ],
            ),
          ),
          generateSection(
            title: context.l10n.notificationPermissions,
            items: [
              NavEntryRow(
                glyph: TablerIcons.lock,
                title: context.l10n.notificationSystemPermission,
                onPressed: () => ref
                    .read(permissionStatesProvider.notifier)
                    .openSystemSettings(AppPermission.notification),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
