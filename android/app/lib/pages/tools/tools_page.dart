library;

import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/routes/feature_routes.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/routes/system_routes.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/hub_settings_providers.dart';
import 'package:diting_android/state/network_diagnostics_providers.dart';
import 'package:diting_android/state/network_tools_providers.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/form_section_card.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:url_launcher/url_launcher.dart';

part 'tools_shared.dart';
part 'speed_test_page.dart';
part 'ping_test_page.dart';
part 'dns_lookup_page.dart';
part 'traceroute_page.dart';
part 'dns_leak_page.dart';
part 'captive_portal_page.dart';

enum NetworkTool {
  speedTest(TablerIcons.gauge, ToolPaths.speedTest),
  ping(TablerIcons.topology_star, ToolPaths.ping),
  dnsLookup(TablerIcons.server_2, ToolPaths.dnsLookup),
  traceroute(TablerIcons.arrows_split, ToolPaths.traceroute);

  const NetworkTool(this.glyph, this.path);

  final IconData glyph;
  final String path;

  String label(AppL10n l10n) => switch (this) {
    speedTest => l10n.toolSpeedTest,
    ping => l10n.toolPing,
    dnsLookup => l10n.toolDnsLookup,
    traceroute => l10n.toolTraceroute,
  };
}

class ToolsPage extends ConsumerWidget {
  const ToolsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final agentEnabled = ref.watch(
      agentApiProvider.select((state) => state.enabled),
    );
    return CommonScaffold(
      title: l10n.bottomBarNetworkTools,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.refresh,
          tooltip: l10n.toolRefreshInfo,
          onPressed: () => ref.invalidate(networkInfoProvider),
        ),
      ],
      body: PageBody(
        children: [
          ListHeader(title: l10n.toolOverviewTitle),
          const _NetworkOverviewCard(),
          generateSection(
            title: l10n.toolToolsSection,
            items: [
              for (final tool in NetworkTool.values)
                _ToolEntry(
                  glyph: tool.glyph,
                  title: tool.label(l10n),
                  onTap: () => context.push(tool.path),
                ),
            ],
          ),
          generateSection(
            title: l10n.hubDiagnostics,
            items: [
              _ToolEntry(
                glyph: TablerIcons.shield_lock,
                title: l10n.dnsLeakSection,
                onTap: () => context.push(ToolPaths.dnsLeak),
              ),
              _ToolEntry(
                glyph: TablerIcons.wifi,
                title: l10n.captiveSection,
                onTap: () => context.push(ToolPaths.captivePortal),
              ),
              _ToolEntry(
                glyph: TablerIcons.target,
                title: l10n.devIpQuality,
                onTap: () => context.push(SystemPaths.ipQuality),
              ),
            ],
          ),
          generateSection(
            title: l10n.hubAiAnalysis,
            items: [
              _ToolEntry(
                glyph: TablerIcons.sparkles,
                title: l10n.agentApiSettingsEntry,
                subtitle: agentEnabled
                    ? l10n.agentApiEnabled
                    : l10n.agentApiDisabled,
                onTap: () => context.push(HubPaths.agentApi),
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}

class _ToolEntry extends StatelessWidget {
  const _ToolEntry({
    required this.glyph,
    required this.title,
    this.subtitle,
    required this.onTap,
  });

  final IconData glyph;
  final String title;
  final String? subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final subtitle = this.subtitle;
    return ListItem(
      leading: _ToolBadge(glyph: glyph),
      title: Text(title),
      subtitle: subtitle == null ? null : Text(subtitle),
      trailing: const Icon(TablerIcons.chevron_right),
      onTap: onTap,
    );
  }
}

class _ToolBadge extends StatelessWidget {
  const _ToolBadge({required this.glyph});

  final IconData glyph;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Container(
      width: 36,
      height: 36,
      alignment: Alignment.center,
      decoration: ShapeDecoration(
        shape: AppShape.standard,
        color: context.raisedSurfaceLevel.colorOf(colorScheme),
      ),
      child: Icon(glyph, size: 20, color: colorScheme.primary),
    );
  }
}

class _NetworkOverviewCard extends ConsumerWidget {
  const _NetworkOverviewCard();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final colorScheme = context.colorScheme;
    final info = ref.watch(networkInfoProvider).value;
    final hasAddress = info?.localIpv4.isNotEmpty ?? false;
    final hasDns = info?.dnsServers.isNotEmpty ?? false;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16),
      child: CommonCard(
        padding: const EdgeInsets.fromLTRB(0, 6, 0, 10),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 8,
          children: [
            StatStrip(
              stats: [
                StatItem(
                  label: context.l10n.toolActiveInterface,
                  value: info == null ? '—' : networkInterfaceLabel(info),
                  color: info?.vpnActive == true
                      ? colorScheme.warning
                      : colorScheme.success,
                ),
                StatItem(
                  label: context.l10n.toolLocalAddress,
                  value: hasAddress ? info!.localIpv4 : '—',
                ),
                StatItem(
                  label: context.l10n.toolDnsServers,
                  value: hasDns ? '${info!.dnsServers.length}' : '—',
                  unit: hasDns ? context.l10n.toolCountUnit : null,
                ),
              ],
            ),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12),
              child: DecoratedBox(
                decoration: ShapeDecoration(
                  shape: AppShape.standard,
                  color: context.raisedSurfaceLevel.colorOf(colorScheme),
                ),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 8,
                  ),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 6,
                    children: [
                      Icon(
                        TablerIcons.info_circle,
                        size: 14,
                        color: colorScheme.onSurfaceVariant,
                      ),
                      Expanded(
                        child: Text(
                          info != null && info.privateDns != 'off'
                              ? context.l10n.toolPrivateDnsProbe(
                                  info.privateDns,
                                )
                              : context.l10n.toolPhysicalProbe,
                          style: AppTextRole.supportingText.of(context),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
