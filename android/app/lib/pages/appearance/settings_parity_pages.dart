library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/notification_bridge.dart';
import 'package:diting_android/routes/system_routes.dart';
import 'package:diting_android/data/native/permissions_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/appearance/ipv6_mode_labels.dart';
import 'package:diting_android/pages/appearance/appearance_inputs.dart';
import 'package:diting_android/pages/appearance/notification_stats_section.dart';
import 'package:diting_android/state/notification_stats_providers.dart';
import 'package:diting_android/state/permission_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/nav_entry_row.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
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
            footer: context.l10n.notificationPersistentFooter,
            items: [
              ListItem.toggle(
                title: Text(context.l10n.notificationPersistent),
                subtitle: Text(context.l10n.notificationPersistentSubtitle),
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
          ListFooter(text: context.l10n.notificationTextFooter),
          generateSection(
            title: context.l10n.notificationPermissions,
            items: [
              NavEntryRow(
                glyph: TablerIcons.lock,
                title: context.l10n.notificationSystemPermission,
                subtitle: context.l10n.notificationSystemPermissionSubtitle,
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

class SettingsBackgroundPage extends ConsumerWidget {
  const SettingsBackgroundPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(foregroundBackgroundProvider);
    final notifier = ref.read(foregroundBackgroundProvider.notifier);
    final mode = ref.watch(workModeProvider);
    final tunnelMode = mode.hasTunnelFeatures;
    return CommonScaffold(
      title: context.l10n.foregroundTitle,
      body: PageBody(
        children: [
          generateSection(
            title: context.l10n.foregroundStartupSection,
            items: [
              ListItem.toggle(
                title: Text(context.l10n.settingsBootAutoStartTitle),
                subtitle: Text(context.l10n.settingsBootAutoStartSubtitle),
                leading: const Icon(TablerIcons.power),
                value: ref.watch(autoStartOnBootProvider),
                onChanged: ref.read(autoStartOnBootProvider.notifier).toggle,
              ),
              ListItem.toggle(
                title: Text(context.l10n.settingsAutoStartTitle),
                subtitle: Text(context.l10n.settingsAutoStartSubtitle),
                leading: const Icon(TablerIcons.rotate_clockwise),
                value: ref.watch(autoStartOnLaunchProvider),
                onChanged: ref.read(autoStartOnLaunchProvider.notifier).toggle,
              ),
              ListItem.toggle(
                title: Text(context.l10n.settingsVpnWatchdogTitle),
                subtitle: Text(context.l10n.settingsVpnWatchdogSubtitle),
                leading: const Icon(TablerIcons.shield_lock),
                value: ref.watch(vpnWatchdogProvider),
                onChanged: ref.read(vpnWatchdogProvider.notifier).toggle,
              ),
            ],
          ),
          if (tunnelMode)
            generateSection(
              title: context.l10n.foregroundRouting,
              items: [
                ListItem.toggle(
                  title: Text(context.l10n.foregroundBypassLan),
                  subtitle: Text(context.l10n.foregroundBypassLanSubtitle),
                  leading: const Icon(TablerIcons.devices),
                  value: state.bypassLan,
                  onChanged: notifier.setBypassLan,
                ),
                NavEntryRow(
                  glyph: TablerIcons.link,
                  title: context.l10n.ipv6ModeTitle,
                  subtitle: ipv6ModeLabel(context.l10n, state.ipv6Mode),
                  onPressed: () => context.push(SystemPaths.ipv6Mode),
                ),
                NavEntryRow(
                  glyph: TablerIcons.route,
                  title: context.l10n.routeIncludeTitle,
                  subtitle: state.routeAddress.isEmpty
                      ? context.l10n.routeIncludeAll
                      : context.l10n.routeCidrCount(state.routeAddress.length),
                  onPressed: () => context.push(SystemPaths.routeInclude),
                ),
                NavEntryRow(
                  glyph: TablerIcons.route_off,
                  title: context.l10n.routeExcludeTitle,
                  subtitle: state.routeExcludeAddress.isEmpty
                      ? context.l10n.routeIncludeAll
                      : context.l10n.routeCidrCount(
                          state.routeExcludeAddress.length,
                        ),
                  onPressed: () => context.push(SystemPaths.routeExclude),
                ),
              ],
            ),
          generateSection(
            title: context.l10n.foregroundBackgroundPermissions,
            footer: context.l10n.foregroundBatteryFooter,
            items: [
              ListItem.toggle(
                title: Text(context.l10n.foregroundHide),
                subtitle: Text(context.l10n.foregroundHideSubtitle),
                leading: const Icon(TablerIcons.eye_off),
                value: state.hideFromRecents,
                onChanged: notifier.setHideFromRecents,
              ),
              NavEntryRow(
                glyph: TablerIcons.battery,
                title: context.l10n.foregroundIgnoreBattery,
                subtitle: context.l10n.foregroundIgnoreBatterySubtitle,
                onPressed: () => ref
                    .read(permissionStatesProvider.notifier)
                    .request(AppPermission.batteryOptimization),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class SettingsLanguagePage extends ConsumerWidget {
  const SettingsLanguagePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final mode = ref.watch(languageModeProvider);
    return CommonScaffold(
      title: context.l10n.languageTitle,
      body: PageBody(
        children: [
          generateSection(
            title: context.l10n.languageInterfaceSection,
            footer: context.l10n.languageInterfaceFooter,
            items: [
              ListItem<AppLanguageMode>.options(
                title: Text(context.l10n.languageTitle),
                leading: const Icon(TablerIcons.language),
                value: mode,
                options: AppLanguageMode.values,
                textBuilder: (option) => option.label(context.l10n),
                onChanged: (option) =>
                    ref.read(languageModeProvider.notifier).select(option),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
