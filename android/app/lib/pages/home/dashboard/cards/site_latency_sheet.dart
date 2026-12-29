library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/dashboard/site_latency_targets.dart';
import 'package:diting_android/state/primary_provider_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

class SiteLatencyTargetSheet extends StatelessWidget {
  const SiteLatencyTargetSheet({
    super.key,
    required this.target,
    required this.summary,
    required this.lastRunAt,
  });

  final SiteLatencyTarget target;
  final PingSummary? summary;
  final DateTime? lastRunAt;

  @override
  Widget build(BuildContext context) {
    final summary = this.summary;
    String ms(double? value) => value == null ? '—' : '${value.round()} ms';
    return CommonScaffold(
      title: target.name,
      body: ListView(
        padding: EdgeInsets.only(top: context.contentTopPadding, bottom: 24),
        children: [
          generateSection(
            title: context.l10n.siteLatencySheetLatency,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.link, size: 20),
                title: Text(context.l10n.siteLatencySheetCategory),
                trailing: Text(target.category.label(context.l10n)),
              ),
              ListItem(
                leading: const Icon(TablerIcons.link, size: 20),
                title: Text(context.l10n.siteLatencySheetTarget),
                subtitle: Text(target.host),
              ),
              ListItem(
                leading: const Icon(TablerIcons.gauge, size: 20),
                title: Text(context.l10n.siteLatencySheetAverage),
                trailing: Text(ms(summary?.avgMs)),
              ),
              ListItem(
                leading: const Icon(TablerIcons.arrow_down, size: 20),
                title: Text(context.l10n.siteLatencySheetMinMax),
                trailing: Text('${ms(summary?.minMs)} / ${ms(summary?.maxMs)}'),
              ),
              ListItem(
                leading: const Icon(TablerIcons.wind, size: 20),
                title: Text(context.l10n.siteLatencySheetJitter),
                trailing: Text(ms(summary?.jitterMs)),
              ),
              ListItem(
                leading: const Icon(TablerIcons.alert_triangle, size: 20),
                title: Text(context.l10n.siteLatencySheetLoss),
                trailing: Text(
                  summary == null
                      ? '—'
                      : '${summary.lossPercent.toStringAsFixed(0)}%'
                            '${context.l10n.commonParenthesized('${summary.received}/${summary.transmitted}')}',
                ),
              ),
              if (summary?.resolvedAddress case final address?
                  when address.isNotEmpty)
                ListItem(
                  leading: const Icon(TablerIcons.server_2, size: 20),
                  title: Text(context.l10n.siteLatencySheetDns),
                  subtitle: Text(
                    '${summary!.addressFamily ?? ''} $address'.trim(),
                  ),
                ),
              ListItem(
                leading: const Icon(TablerIcons.clock, size: 20),
                title: Text(context.l10n.siteLatencySheetLastRun),
                trailing: Text(elapsedAgoLabel(lastRunAt)),
              ),
            ],
          ),
          if (summary == null)
            SectionNote(
              text: context.l10n.siteLatencySheetNotTested,
              tone: SectionNoteTone.info,
              glyph: TablerIcons.info_circle,
            )
          else if (!summary.success)
            SectionNote(
              text: summary.message?.isNotEmpty == true
                  ? summary.message!
                  : context.l10n.siteLatencySheetNoReply,
              tone: SectionNoteTone.error,
              glyph: TablerIcons.alert_circle,
            ),
        ],
      ),
    );
  }
}
