import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/ca_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/routes/branches.dart';
import 'package:diting_android/routes/standalone_routes.dart';
import 'package:diting_android/state/ca_inspection_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// The switches that tune how decrypted traffic is handled. They are kept off
/// the overview page because each one is a trade-off (stability, compatibility
/// or completeness) that only matters once inspection itself is on.
class HttpInspectionAdvancedPage extends ConsumerWidget {
  const HttpInspectionAdvancedPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final settings = ref.watch(legacySettingsProvider);
    final ca = ref.watch(caCertificateStateProvider).value;
    final caReady = ca?.ready ?? false;
    final enabled = caReady && settings.httpInspectionEnabled;
    final blockedHint = !caReady
        ? _caHint(context, ca)
        : l10n.httpInspNeedEnable;
    final urlRules = enabled && settings.addressRulesEnabled;
    final http3 = enabled && settings.http3InspectionEnabled;
    final encryptedDns = enabled && settings.encryptedDnsBlockingEnabled;
    return CommonScaffold(
      title: l10n.httpInspAdvancedTitle,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.httpInspContentSection,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.target),
                title: Text(l10n.httpInspUrlRules),
                subtitle: Text(
                  !enabled
                      ? blockedHint
                      : urlRules
                      ? l10n.httpInspUrlOn
                      : l10n.httpInspUrlPaused,
                ),
                value: urlRules,
                onChanged: enabled
                    ? (value) => _setToggles(ref, settings, addressRules: value)
                    : null,
              ),
            ],
          ),
          generateSection(
            title: l10n.httpInspProtocolSection,
            items: [
              ListItem.toggle(
                leading: const Icon(TablerIcons.ban),
                title: Text(l10n.httpInspBlockHttp3),
                subtitle: Text(
                  !enabled ? blockedHint : l10n.httpInspBlockHttp3Subtitle,
                ),
                value: http3,
                onChanged: enabled
                    ? (value) => _setToggles(ref, settings, http3: value)
                    : null,
              ),
              ListItem.toggle(
                leading: const Icon(TablerIcons.lock),
                title: Text(l10n.httpInspBlockDot),
                subtitle: Text(
                  !enabled ? blockedHint : l10n.httpInspBlockDotSubtitle,
                ),
                value: encryptedDns,
                onChanged: enabled
                    ? (value) => _setToggles(ref, settings, encryptedDns: value)
                    : null,
              ),
            ],
          ),
          const ListSectionGap(),
          generateSection(
            items: [
              ListItem(
                leading: const Icon(TablerIcons.logs),
                title: Text(l10n.httpInspRequestLogs),
                subtitle: Text(l10n.httpInspViewRequestLogs),
                onTap: () {
                  if (!pushStandalone(context, '/logs')) {
                    openLocation(context, '/logs');
                  }
                },
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  /// Explains why the switches stay disabled while the root certificate is not
  /// trusted yet, mirroring the wording the overview page uses.
  static String _caHint(BuildContext context, CaCertificateState? ca) {
    if (ca == null) {
      return context.l10n.httpInspCheckingCa;
    }
    if (!ca.available) {
      return context.l10n.httpInspCaMissing;
    }
    if (!ca.installed) {
      return context.l10n.httpInspCaNotInstalled;
    }
    return context.l10n.httpInspCaReadyShort;
  }

  static void _setToggles(
    WidgetRef ref,
    LegacySettings settings, {
    bool? http3,
    bool? encryptedDns,
    bool? addressRules,
  }) {
    settings.setHttpInspectionToggles(
      http3: http3 ?? settings.http3InspectionEnabled,
      encryptedDns: encryptedDns ?? settings.encryptedDnsBlockingEnabled,
      addressRules: addressRules ?? settings.addressRulesEnabled,
    );
    ref.read(legacySettingsRevisionProvider.notifier).bump();
  }
}
