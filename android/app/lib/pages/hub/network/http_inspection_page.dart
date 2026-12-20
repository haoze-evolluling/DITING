import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/data/native/ca_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/ca_inspection_providers.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_list_view.dart';
import 'package:diting_android/widgets/installed_apps_list.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

part 'http_inspection_apps_page.dart';

class HttpInspectionPage extends ConsumerWidget {
  const HttpInspectionPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final settings = ref.watch(legacySettingsProvider);
    final ca = ref.watch(caCertificateStateProvider).value;
    final caReady = ca?.ready ?? false;
    final apps = settings.httpInspectionPackages;
    final enabled = caReady && settings.httpInspectionEnabled;
    final caHint = _caHint(context, ca, caReady, apps.length);
    final bypassCount = settings.httpsBypassRules.length;
    final hostScopeCount = settings.httpsHostScopeRules.length;
    final advanced = _advancedSummary(context, settings, enabled);
    return CommonScaffold(
      title: l10n.hubHttpsInspection,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.httpInspGroupStatus,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.lock),
                title: Text(l10n.httpInspEnable),
                subtitle: Text(caHint),
                value: enabled,
                onChanged: caReady
                    ? (value) => _setEnabled(context, ref, settings, value)
                    : (_) => _explainCaMissing(context, ca),
              ),
              ListItem(
                leading: const Icon(TablerIcons.rosette_discount_check),
                title: Text(l10n.httpInspCaCert),
                subtitle: Text(_caStatus(context, ca)),
                onTap: () => context.push(HubPaths.caCertificate),
              ),
            ],
          ),
          generateSection(
            title: l10n.httpInspGroupSettings,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.list),
                title: Text(l10n.httpInspTargetApps),
                subtitle: Text(
                  _appsHint(context, caReady, caHint, apps.length),
                ),
                onTap: caReady
                    ? () => context.push(HubPaths.httpInspectionApps)
                    : () => _explainCaMissing(context, ca),
              ),
              ListItem(
                leading: const Icon(TablerIcons.route),
                title: Text(l10n.httpInspHostScopePageTitle),
                subtitle: Text(
                  hostScopeCount == 0
                      ? l10n.httpInspHostScopeEmptySubtitle
                      : l10n.httpInspRuleCount(hostScopeCount),
                ),
                onTap: () => context.push(HubPaths.httpInspectionHostScope),
              ),
              ListItem(
                leading: const Icon(TablerIcons.arrows_split),
                title: Text(l10n.httpInspBypassPageTitle),
                subtitle: Text(
                  bypassCount == 0
                      ? l10n.httpInspBypassEmpty
                      : l10n.httpInspRuleCount(bypassCount),
                ),
                onTap: () => context.push(HubPaths.httpInspectionBypass),
              ),
              ListItem(
                leading: const Icon(TablerIcons.adjustments),
                title: Text(l10n.httpInspAdvancedTitle),
                subtitle: Text(advanced),
                onTap: () => context.push(HubPaths.httpInspectionAdvanced),
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  /// The advanced page turns several switches; the row summarises which ones
  /// are on so the user does not have to open it to know that a rule applies.
  static String _advancedSummary(
    BuildContext context,
    LegacySettings settings,
    bool enabled,
  ) {
    final l10n = context.l10n;
    if (!enabled) {
      return l10n.httpInspNeedEnable;
    }
    final items = [
      if (settings.addressRulesEnabled) l10n.httpInspAdvancedUrlShort,
      if (settings.http3InspectionEnabled) l10n.httpInspAdvancedHttp3Short,
      if (settings.encryptedDnsBlockingEnabled) l10n.httpInspAdvancedDotShort,
    ];
    return items.isEmpty
        ? l10n.httpInspAdvancedNone
        : l10n.httpInspAdvancedSummary(items.join(' · '));
  }

  static Future<void> _explainCaMissing(
    BuildContext context,
    CaCertificateState? state,
  ) async {
    final opened = await showFloatingDialog<bool>(
      context: context,
      child: CommonDialog(
        title: context.l10n.httpInspCaRequiredTitle,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(context.l10n.commonLater),
          ),
          if (state != null)
            TextButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: Text(context.l10n.httpInspGoInstall),
            ),
        ],
        child: Text(
          state == null
              ? context.l10n.httpInspCaReadingBody
              : context.l10n.httpInspCaRequiredBody(
                  _caProblem(context.l10n, state.available, state.installed),
                ),
        ),
      ),
    );
    if (opened == true && context.mounted) {
      context.push(HubPaths.caCertificate);
    }
  }

  static String _caHint(
    BuildContext context,
    CaCertificateState? ca,
    bool caReady,
    int appCount,
  ) {
    if (!caReady) {
      return ca == null
          ? context.l10n.httpInspCheckingCa
          : _caProblem(context.l10n, ca.available, ca.installed);
    }
    return appCount == 0
        ? context.l10n.httpInspNoAppsHint
        : context.l10n.httpInspSelectedHint(appCount);
  }

  static String _appsHint(
    BuildContext context,
    bool caReady,
    String caHint,
    int appCount,
  ) {
    if (!caReady) {
      return caHint;
    }
    return appCount == 0
        ? context.l10n.httpInspNoApps
        : context.l10n.httpInspSelectedApps(appCount);
  }

  /// The CA row states the certificate itself, while the master switch states
  /// what inspection would cover, so the two rows never repeat one sentence.
  static String _caStatus(BuildContext context, CaCertificateState? ca) {
    if (ca == null) {
      return context.l10n.httpInspCheckingCa;
    }
    return switch ((ca.available, ca.installed)) {
      (false, _) => context.l10n.caCertStatusMissing,
      (true, false) => context.l10n.caCertStatusUntrusted,
      (true, true) => context.l10n.caCertStatusTrusted,
    };
  }

  static String _caProblem(AppL10n l10n, bool available, bool installed) {
    if (!available) {
      return l10n.httpInspCaMissing;
    }
    if (!installed) {
      return l10n.httpInspCaNotInstalled;
    }
    return l10n.httpInspCaReadyShort;
  }

  static void _bump(WidgetRef ref) =>
      ref.read(legacySettingsRevisionProvider.notifier).bump();

  Future<void> _setEnabled(
    BuildContext context,
    WidgetRef ref,
    LegacySettings settings,
    bool value,
  ) async {
    if (!value) {
      settings.setHttpInspectionApps(
        packages: settings.httpInspectionPackages,
        enabled: false,
      );
      _bump(ref);
      return;
    }
    if (!settings.dataset.domainRulesEnabled) {
      final confirmed = await showFloatingDialog<bool>(
        context: context,
        child: CommonDialog(
          title: context.l10n.httpInspNeedDomainRulesTitle,
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: Text(context.l10n.uiCancel),
            ),
            TextButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: Text(context.l10n.httpInspEnableAll),
            ),
          ],
          child: Text(context.l10n.httpInspNeedDomainRulesBody),
        ),
      );
      if (confirmed != true || !context.mounted) {
        return;
      }
      settings.dataset.setDomainRulesEnabled(true);
    }
    settings.setHttpInspectionApps(
      packages: settings.httpInspectionPackages,
      enabled: true,
    );
    _bump(ref);
  }
}
