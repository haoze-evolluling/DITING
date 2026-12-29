library;

import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/pages/health/health_score.dart';
import 'package:diting_android/state/health_providers.dart';
import 'package:diting_android/state/service_stats_visibility.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class HealthPage extends ConsumerStatefulWidget {
  const HealthPage({super.key});

  @override
  ConsumerState<HealthPage> createState() => _HealthPageState();
}

class _HealthPageState extends ConsumerState<HealthPage>
    with
        PageVisibilityMixin<HealthPage>,
        ServiceStatsVisibilityMixin<HealthPage> {
  @override
  Widget build(BuildContext context) {
    final asyncReport = ref.watch(healthReportProvider);
    return CommonScaffold(
      title: context.l10n.healthTitle,
      body: PageBody(
        children: [
          asyncReport.when(
            loading: () =>
                _paddedCard(context, Text(context.l10n.healthLoading)),
            error: (error, _) => _paddedCard(
              context,
              Text(presentAppError(error, domain: 'DB', source: 'health')),
            ),
            data: (report) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 12,
              children: [
                _ScoreCard(report: report),
                generateSection(
                  title: context.l10n.healthDimensionsTitle,
                  items: [
                    for (final dimension in report.dimensions)
                      _DimensionRow(dimension: dimension),
                  ],
                ),
                generateSection(
                  title: context.l10n.healthAdviceTitle,
                  items: [
                    for (final advice in report.advices)
                      _AdviceRow(advice: advice),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

Color _severityColor(BuildContext context, HealthSeverity severity) {
  final scheme = context.colorScheme;
  return switch (severity) {
    HealthSeverity.ok => scheme.success,
    HealthSeverity.warning => scheme.warning,
    HealthSeverity.critical => scheme.error,
  };
}

HealthSeverity _severityForScore(int score) {
  if (score >= 80) return HealthSeverity.ok;
  if (score >= 55) return HealthSeverity.warning;
  return HealthSeverity.critical;
}

String _levelLabel(AppL10n l10n, HealthSeverity level) => switch (level) {
  HealthSeverity.ok => l10n.healthLevelOk,
  HealthSeverity.warning => l10n.healthLevelWarning,
  HealthSeverity.critical => l10n.healthLevelCritical,
};

String _dimensionLabel(AppL10n l10n, HealthDimensionKind kind) =>
    switch (kind) {
      HealthDimensionKind.permissions => l10n.healthDimPermissions,
      HealthDimensionKind.dns => l10n.healthDimDns,
      HealthDimensionKind.filter => l10n.healthDimFilter,
      HealthDimensionKind.cache => l10n.healthDimCache,
    };

String _adviceText(AppL10n l10n, String id) => switch (id) {
  'grantPermissions' => l10n.healthAdviceGrantPermissions,
  'startProtection' => l10n.healthAdviceStartProtection,
  'importRules' => l10n.healthAdviceImportRules,
  'updateSubscriptions' => l10n.healthAdviceUpdateSubscriptions,
  'lowCache' => l10n.healthAdviceLowCache,
  'noBlocking' => l10n.healthAdviceNoBlocking,
  _ => l10n.healthAdviceAllGood,
};

class _ScoreCard extends StatelessWidget {
  const _ScoreCard({required this.report});

  final HealthReport report;

  @override
  Widget build(BuildContext context) {
    final color = _severityColor(context, report.level);
    return _paddedCard(
      context,
      Row(
        spacing: 16,
        children: [
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${report.score}',
                style: AppTextRole.metricLarge
                    .of(context)
                    .copyWith(color: color),
              ),
              Text(
                context.l10n.healthScoreLabel,
                style: AppTextRole.supportingText.of(context),
              ),
            ],
          ),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 4,
              children: [
                Text(
                  _levelLabel(context.l10n, report.level),
                  style: AppTextRole.rowTitle
                      .of(context)
                      .copyWith(color: color),
                ),
                Text(
                  context.l10n.healthIntroShort,
                  style: AppTextRole.body.of(context),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _DimensionRow extends StatelessWidget {
  const _DimensionRow({required this.dimension});

  final HealthDimension dimension;

  @override
  Widget build(BuildContext context) {
    final severity = _severityForScore(dimension.score);
    final color = _severityColor(context, severity);
    return ListItem(
      leading: Icon(TablerIcons.circle_check, color: color),
      title: Text(_dimensionLabel(context.l10n, dimension.kind)),
      trailing: Text(
        '${dimension.score}',
        style: AppTextRole.bodyStrong
            .of(context)
            .toTabular
            .copyWith(color: color),
      ),
    );
  }
}

class _AdviceRow extends StatelessWidget {
  const _AdviceRow({required this.advice});

  final HealthAdvice advice;

  @override
  Widget build(BuildContext context) {
    final icon = switch (advice.severity) {
      HealthSeverity.ok => TablerIcons.circle_check,
      HealthSeverity.warning => TablerIcons.alert_triangle,
      HealthSeverity.critical => TablerIcons.alert_circle,
    };
    return ListItem(
      leading: Icon(icon, color: _severityColor(context, advice.severity)),
      title: Text(_adviceText(context.l10n, advice.id)),
    );
  }
}

Widget _paddedCard(BuildContext context, Widget child) => Padding(
  padding: const EdgeInsets.symmetric(horizontal: 16),
  child: CommonCard(padding: const EdgeInsets.all(16), child: child),
);
