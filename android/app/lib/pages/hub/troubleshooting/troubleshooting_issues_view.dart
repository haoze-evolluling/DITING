library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/native/runtime_event.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_status_cards.dart';
import 'package:diting_android/state/runtime_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

enum IssueLevelFilter { all, warnPlus, errorOnly }

List<RuntimeEvent> filterIssueEvents(
  Iterable<RuntimeEvent> events, {
  required IssueLevelFilter level,
  String? module,
}) {
  return events
      .where((event) {
        if (level == IssueLevelFilter.warnPlus && !event.isWarnOrAbove) {
          return false;
        }
        if (level == IssueLevelFilter.errorOnly && !event.isError) return false;
        if (module != null && event.module != module) return false;
        return true;
      })
      .toList(growable: false);
}

AppErrorCode? issueErrorDefinition(RuntimeEvent event) {
  final direct = AppErrorCatalog.find(event.code);
  if (direct != null) return direct;
  final match = errorCodeInEvent.firstMatch(event.detail);
  return match == null ? null : AppErrorCatalog.find(match.group(1)!);
}

class TroubleshootingIssuesView extends ConsumerWidget {
  const TroubleshootingIssuesView({
    super.key,
    required this.level,
    required this.module,
    required this.onLevelChanged,
    required this.onModuleChanged,
  });

  final IssueLevelFilter level;
  final String? module;
  final ValueChanged<IssueLevelFilter> onLevelChanged;
  final ValueChanged<String?> onModuleChanged;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final asyncEvents = ref.watch(runtimeEventsProvider);
    final events = asyncEvents.value ?? const <RuntimeEvent>[];
    final summary = RuntimeEventSummary(events);
    final modules = (<String>{for (final event in events) event.module}.toList()
      ..sort());
    final filtered = filterIssueEvents(events, level: level, module: module);

    return SliverMainAxisGroup(
      slivers: [
        SliverToBoxAdapter(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const Padding(
                padding: EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: RecordingSettingsCard(),
              ),
            ],
          ),
        ),
        if (asyncEvents.isLoading && !asyncEvents.hasValue)
          SliverToBoxAdapter(
            child: _statusBlock(label: l10n.troubleshootLogsReading),
          )
        else if (events.isEmpty)
          SliverToBoxAdapter(
            child: _statusBlock(
              label: l10n.troubleshootEventsEmpty,
              description: l10n.troubleshootEventsEmptyBody,
            ),
          )
        else ...[
          SliverToBoxAdapter(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: CommonCard(
                child: StatStrip(
                  stats: [
                    StatItem(
                      label: l10n.troubleshootEventsStatTotal,
                      value: '${summary.count}',
                    ),
                    StatItem(
                      label: l10n.troubleshootEventsWarnPlus,
                      value: '${summary.warnOrAbove}',
                      color: colorScheme.warning,
                    ),
                    StatItem(
                      label: l10n.troubleshootEventsStatError,
                      value: '${summary.errors}',
                      color: colorScheme.error,
                    ),
                  ],
                ),
              ),
            ),
          ),
          if (summary.hasAnomaly)
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
                child: InlineNotice(
                  message: l10n.troubleshootEventsAnomaly(summary.anomalyCount),
                  glyph: TablerIcons.alert_triangle,
                  color: colorScheme.errorContainer,
                  foregroundColor: colorScheme.onErrorContainer,
                ),
              ),
            ),
          SliverToBoxAdapter(
            child: _FilterPanel(
              levelLabel: l10n.troubleshootEventsLevel,
              levelChoices: [
                MapEntry(l10n.troubleshootEventsAll, IssueLevelFilter.all),
                MapEntry(
                  l10n.troubleshootEventsWarnPlus,
                  IssueLevelFilter.warnPlus,
                ),
                MapEntry(
                  l10n.troubleshootEventsErrorOnly,
                  IssueLevelFilter.errorOnly,
                ),
              ],
              level: level,
              onLevel: onLevelChanged,
              moduleLabel: l10n.troubleshootEventsModule,
              moduleChoices: modules.length > 1
                  ? [
                      MapEntry<String, String?>(
                        l10n.troubleshootEventsModuleAll,
                        null,
                      ),
                      for (final module in modules)
                        MapEntry<String, String?>(module, module),
                    ]
                  : null,
              module: module,
              onModule: onModuleChanged,
            ),
          ),
          if (filtered.isEmpty) ...[
            SliverToBoxAdapter(
              child: ListHeader(title: l10n.troubleshootEventsRecentTitle),
            ),
            SliverToBoxAdapter(
              child: _NoMatch(
                message: l10n.troubleshootEventsNoMatch,
                detail: l10n.troubleshootEventsCount(0),
              ),
            ),
          ] else
            ...lazySectionSlivers(
              title: l10n.troubleshootEventsRecentTitle,
              itemCount: filtered.length,
              itemBuilder: (context, index) =>
                  _EventRow(event: filtered[filtered.length - 1 - index]),
              footer: SectionNoteCard(
                text: l10n.troubleshootEventsCount(filtered.length),
                compact: true,
              ),
            ),
        ],
        ...lazySectionSlivers(
          title: l10n.troubleshootLocalDb,
          itemCount: 1,
          itemBuilder: (context, _) => const DbHealthStatusCard(),
        ),
        SliverToBoxAdapter(
          child: SectionNoteCard(
            text: l10n.troubleshootCaptureWarning,
            tone: SectionNoteTone.warning,
            glyph: TablerIcons.alert_triangle,
          ),
        ),
        const SliverToBoxAdapter(child: SizedBox(height: 24)),
      ],
    );
  }

  Widget _statusBlock({required String label, String? description}) {
    return Padding(
      padding: const EdgeInsets.only(top: 48),
      child: NullStatus(
        label: label,
        description: description,
        illustration: NullStatusIllustration.logs,
      ),
    );
  }
}

class _FilterPanel extends StatelessWidget {
  const _FilterPanel({
    required this.levelLabel,
    required this.levelChoices,
    required this.level,
    required this.onLevel,
    required this.moduleLabel,
    required this.moduleChoices,
    required this.module,
    required this.onModule,
  });

  final String levelLabel;
  final List<MapEntry<String, IssueLevelFilter>> levelChoices;
  final IssueLevelFilter level;
  final ValueChanged<IssueLevelFilter> onLevel;

  final String moduleLabel;
  final List<MapEntry<String, String?>>? moduleChoices;
  final String? module;
  final ValueChanged<String?> onModule;

  @override
  Widget build(BuildContext context) {
    final moduleChoices = this.moduleChoices;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 18, 16, 0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _FilterCaption(levelLabel),
          const SizedBox(height: 8),
          ChipRow(
            children: [
              for (final choice in levelChoices)
                FilterPill(
                  label: choice.key,
                  selected: choice.value == level,
                  onPressed: choice.value == level
                      ? null
                      : () => onLevel(choice.value),
                ),
            ],
          ),
          if (moduleChoices != null) ...[
            const SizedBox(height: 16),
            _FilterCaption(moduleLabel),
            const SizedBox(height: 8),
            ChipRow(
              children: [
                for (final choice in moduleChoices)
                  FilterPill(
                    label: choice.key,
                    selected: choice.value == module,
                    onPressed: choice.value == module
                        ? null
                        : () => onModule(choice.value),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

class _FilterCaption extends StatelessWidget {
  const _FilterCaption(this.label);

  final String label;

  @override
  Widget build(BuildContext context) {
    return Text(
      label,
      style: AppTextRole.supportingText
          .of(context)
          .copyWith(fontWeight: FontWeight.w600),
    );
  }
}

class _NoMatch extends StatelessWidget {
  const _NoMatch({required this.message, this.detail});

  final String message;
  final String? detail;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
      child: CommonCard(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 22),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              spacing: 8,
              children: [
                Icon(
                  TablerIcons.filter,
                  size: 18,
                  color: context.colorScheme.onSurfaceVariant,
                ),
                Flexible(
                  child: Text(
                    message,
                    style: AppTextRole.supportingText.of(context),
                  ),
                ),
              ],
            ),
            if (detail case final detail?) ...[
              const SizedBox(height: 6),
              Text(
                detail,
                textAlign: TextAlign.center,
                style: AppTextRole.supportingText.of(context),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _EventRow extends StatelessWidget {
  const _EventRow({required this.event});

  final RuntimeEvent event;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final definition = issueErrorDefinition(event);
    final (glyph, color) = event.isError
        ? (TablerIcons.alert_circle, colorScheme.error)
        : event.isWarnOrAbove
        ? (TablerIcons.alert_triangle, colorScheme.warning)
        : (TablerIcons.info_circle, colorScheme.onSurfaceVariant);
    final timeText = event.timeText.length >= 19
        ? event.timeText.substring(11, 19)
        : event.timeText;
    final subtitle = definition == null
        ? (event.detail.isEmpty ? event.code : '${event.code}  ${event.detail}')
        : '${definition.code} · ${definition.title(l10n)}';
    return ListItem(
      leading: Icon(glyph, size: 18, color: color),
      title: Text(
        '${event.levelName} · ${event.module}',
        style: AppTextRole.supportingText
            .of(context)
            .copyWith(
              color: event.isWarnOrAbove ? color : colorScheme.onSurfaceVariant,
              fontWeight: event.isWarnOrAbove ? FontWeight.w600 : null,
            ),
      ),
      subtitle: Text(subtitle, maxLines: 3, overflow: TextOverflow.ellipsis),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          Text(
            timeText,
            style: AppTextRole.micro
                .of(context)
                .copyWith(
                  color: colorScheme.onSurfaceVariant,
                  fontFeatures: appTabularFigures,
                ),
          ),
          if (definition != null)
            Icon(
              TablerIcons.chevron_right,
              size: 16,
              color: colorScheme.onSurfaceVariant,
            ),
        ],
      ),
      onTap: definition == null
          ? null
          : () => context.push(errorCodeDetailsPath(definition.code)),
    );
  }
}
