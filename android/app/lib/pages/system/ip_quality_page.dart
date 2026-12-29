library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/tools/ip_quality_checker.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/note_card.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:diting_android/widgets/status_pill.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

enum IpType {
  residential(TablerIcons.user),
  mobile(TablerIcons.devices),
  business(TablerIcons.file_text),
  hosting(TablerIcons.cpu);

  const IpType(this.glyph);

  final IconData glyph;

  String label(AppL10n l10n) => switch (this) {
    residential => l10n.ipTypeResidential,
    mobile => l10n.ipTypeMobile,
    business => l10n.ipTypeBusiness,
    hosting => l10n.ipTypeHosting,
  };
}

enum IpQualityLevel {
  good,
  normal,
  risky;

  String label(AppL10n l10n) => switch (this) {
    good => l10n.ipLevelGood,
    normal => l10n.ipLevelNormal,
    risky => l10n.ipLevelRisky,
  };
}

enum IpQualitySourceStatus {
  ok,
  noType,
  timeout,
  rateLimited,
  failed,
  ipMismatch;

  String label(AppL10n l10n) => switch (this) {
    ok => l10n.ipStatusOk,
    noType => l10n.ipStatusNoType,
    timeout => l10n.ipStatusTimeout,
    rateLimited => l10n.ipStatusRateLimited,
    failed => l10n.commonFailed,
    ipMismatch => l10n.ipStatusMismatch,
  };

  bool get isError => this != ok;
}

IpQualitySourceStatus _statusOf(String raw) => switch (raw) {
  'hit' => IpQualitySourceStatus.ok,
  'noType' => IpQualitySourceStatus.noType,
  'timeout' => IpQualitySourceStatus.timeout,
  'rateLimited' => IpQualitySourceStatus.rateLimited,
  'ipMismatch' => IpQualitySourceStatus.ipMismatch,
  _ => IpQualitySourceStatus.failed,
};

IpType _typeOf(String raw) => switch (raw) {
  'residential' => IpType.residential,
  'mobile' => IpType.mobile,
  'business' => IpType.business,
  _ => IpType.hosting,
};

IpQualityLevel _levelOf(String raw) => switch (raw) {
  'good' => IpQualityLevel.good,
  'normal' => IpQualityLevel.normal,
  _ => IpQualityLevel.risky,
};

String? _detailOf(BuildContext context, String? raw) {
  if (raw == null || raw.isEmpty) return null;
  return switch (raw) {
    'connectFailed' => context.l10n.ipQualityDetailConnectFailed,
    'invalidJson' => context.l10n.ipQualityDetailInvalidJson,
    _ => raw,
  };
}

class IpQualityPage extends ConsumerStatefulWidget {
  const IpQualityPage({super.key});

  @override
  ConsumerState<IpQualityPage> createState() => _IpQualityPageState();
}

class _IpQualityPageState extends ConsumerState<IpQualityPage> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(ipQualityProvider.notifier).detect();
    });
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(ipQualityProvider);
    return CommonScaffold(
      title: context.l10n.devIpQuality,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.refresh,
          tooltip: context.l10n.ipQualityRedetect,
          isLoading: state.stage == IpQualityStage.loading,
          onPressed: () => ref.read(ipQualityProvider.notifier).detect(),
        ),
      ],
      body: ListTextScope(
        scale: ListTextScale.compact,
        child: PageBody(
          children: [
            IpQualitySheet(
              report: state.report,
              stage: state.stage,
              error: state.error,
              onRetry: () => ref.read(ipQualityProvider.notifier).detect(),
            ),
          ],
        ),
      ),
    );
  }
}

class IpQualitySheet extends StatelessWidget {
  const IpQualitySheet({
    super.key,
    required this.report,
    required this.stage,
    this.error,
    this.onRetry,
  });

  final IpQualityReport? report;
  final IpQualityStage stage;
  final String? error;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    if (report == null) {
      return _EmptyReport(stage: stage, error: error, onRetry: onRetry);
    }
    final current = report!;
    final type = _typeOf(current.ipType);
    final level = _levelOf(current.level);
    final levelColor = switch (level) {
      IpQualityLevel.good => colorScheme.success,
      IpQualityLevel.normal => colorScheme.onSurfaceVariant,
      IpQualityLevel.risky => colorScheme.error,
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
          child: CommonCard(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 12,
              children: [
                Row(
                  spacing: 10,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        spacing: 4,
                        children: [
                          Text(
                            context.l10n.ipQualityEgress,
                            style: AppTextRole.supportingText.of(context),
                          ),
                          Text(
                            current.ip,
                            style: AppTextRole.sectionTitle
                                .of(context)
                                .copyWith(fontFeatures: appTabularFigures),
                          ),
                        ],
                      ),
                    ),
                    if (stage == IpQualityStage.loading)
                      const CommonCircleLoading()
                    else
                      StatusPill(
                        label: level.label(context.l10n),
                        color: levelColor,
                        alpha: 0.14,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 4,
                        ),
                        style: AppTextRole.body,
                      ),
                  ],
                ),
                Row(
                  spacing: 8,
                  children: [
                    _TypeBadge(type: type),
                    if (current.asn.isNotEmpty)
                      ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 120),
                        child: MetaChip(label: current.asn),
                      ),
                    Expanded(
                      child: Text(
                        current.organization,
                        textAlign: TextAlign.end,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: AppTextRole.supportingText.of(context),
                      ),
                    ),
                  ],
                ),
                if (stage == IpQualityStage.loading) const ProgressLine(),
              ],
            ),
          ),
        ),
        generateSection(
          title: context.l10n.ipQualitySources,
          items: [
            for (final source in current.sources) _SourceRow(source: source),
          ],
        ),
        if (stage == IpQualityStage.loading)
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 0),
            child: Text(
              context.l10n.ipQualityQuerying,
              style: AppTextRole.supportingText.of(context),
            ),
          ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 16),
          child: TonalButton(
            label: stage == IpQualityStage.loading
                ? context.l10n.ipQualityChecking
                : context.l10n.ipQualityRedetect,
            glyph: TablerIcons.refresh,
            size: TonalButtonSize.section,
            onPressed: stage == IpQualityStage.loading ? null : onRetry,
          ),
        ),
      ],
    );
  }
}

class _EmptyReport extends StatelessWidget {
  const _EmptyReport({required this.stage, this.error, this.onRetry});

  final IpQualityStage stage;
  final String? error;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final loading = stage == IpQualityStage.loading;
    final failed = stage == IpQualityStage.failed;
    final title = switch (stage) {
      IpQualityStage.loading => context.l10n.ipQualityDetecting,
      IpQualityStage.failed => context.l10n.ipQualityFailed,
      _ => context.l10n.ipQualityNotYet,
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
          child: CommonCard(
            padding: const EdgeInsets.all(16),
            isError: failed,
            child: Row(
              spacing: 12,
              children: [
                if (loading)
                  const CommonCircleLoading()
                else
                  Icon(
                    failed
                        ? TablerIcons.alert_circle
                        : TablerIcons.cloud_network,
                    size: 22,
                    color: failed
                        ? colorScheme.error
                        : colorScheme.onSurfaceVariant,
                  ),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 4,
                    children: [
                      Text(title, style: AppTextRole.rowTitle.of(context)),
                      Text(
                        error ??
                            (loading
                                ? context.l10n.ipQualityDetectingBody
                                : context.l10n.ipQualityStartBody),
                        style: AppTextRole.supportingText
                            .of(context)
                            .copyWith(color: failed ? colorScheme.error : null),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 16),
          child: TonalButton(
            label: loading
                ? context.l10n.ipQualityChecking
                : context.l10n.ipQualityStart,
            glyph: TablerIcons.refresh,
            size: TonalButtonSize.section,
            onPressed: loading ? null : onRetry,
          ),
        ),
      ],
    );
  }
}

class _TypeBadge extends StatelessWidget {
  const _TypeBadge({required this.type});

  final IpType type;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return StatusPill(
      label: type.label(context.l10n),
      color: colorScheme.secondaryContainer,
      foregroundColor: colorScheme.onSecondaryContainer,
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      leading: type.glyph,
    );
  }
}

class _SourceRow extends StatelessWidget {
  const _SourceRow({required this.source});

  final IpSourceResult source;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final status = _statusOf(source.status);
    final used = !status.isError;
    final color = used ? colorScheme.success : colorScheme.error;
    final ipType = source.ipType;
    final latency = source.latencyMs;
    final detail = _detailOf(context, source.detail);
    return ListItem(
      leading: Icon(
        used ? TablerIcons.circle_check : TablerIcons.alert_triangle,
        color: color,
      ),
      title: Text(source.name),
      subtitle: Wrap(
        spacing: 8,
        runSpacing: 2,
        children: [
          Text(
            status.label(context.l10n),
            style: AppTextRole.supportingText
                .of(context)
                .copyWith(color: color),
          ),
          if (ipType != null)
            Text(
              context.l10n.ipQualityJudgedAs(
                _typeOf(ipType).label(context.l10n),
              ),
              style: AppTextRole.supportingText.of(context),
            ),
          if (latency != null)
            Text(
              '${latency}ms',
              style: AppTextRole.supportingText
                  .of(context)
                  .copyWith(fontFeatures: appTabularFigures),
            ),
          if (detail != null)
            Text(detail, style: AppTextRole.supportingText.of(context)),
        ],
      ),
      trailing: TonalChip(
        label: used
            ? context.l10n.ipQualityUsed
            : context.l10n.ipQualityNotUsed,
        color: used ? colorScheme.successContainer : colorScheme.errorContainer,
        foregroundColor: used
            ? colorScheme.onSuccessContainer
            : colorScheme.onErrorContainer,
      ),
    );
  }
}
