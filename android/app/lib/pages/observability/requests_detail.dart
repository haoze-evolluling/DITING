part of 'requests_page.dart';

String requestHandlingOf(ObservedRequest request, AppL10n l10n) {
  if (request.source == RequestSource.dns) {
    if (request.status == RequestStatus.bypassed) return l10n.obsBypassedDns;
    if (request.status == RequestStatus.blocked) return l10n.obsBlockedDns;
    if (request.status == RequestStatus.rewritten) return l10n.obsRewrittenDns;
    if (request.status == RequestStatus.error) return l10n.obsErrorDns;
    return l10n.obsPassedDns;
  }
  return switch (request.status) {
    RequestStatus.passed => l10n.obsPassedHttps,
    RequestStatus.rewritten => l10n.obsRewrittenHttps,
    RequestStatus.blocked => l10n.obsBlockedHttps,
    RequestStatus.bypassed => l10n.obsBypassedHttps,
    RequestStatus.error => l10n.obsErrorHttps,
    RequestStatus.all => '—',
  };
}

String requestRuleOf(ObservedRequest request, AppL10n l10n) {
  final rule = request.matchedRule?.trim();
  if (rule != null && rule.isNotEmpty) return rule;
  return request.source == RequestSource.https
      ? l10n.obsNoRuleHttps
      : l10n.obsNone;
}

String? requestHostOf(ObservedRequest request) {
  var text = request.title.trim();
  final lower = text.toLowerCase();
  if (lower.startsWith('tcp ') || lower.startsWith('udp ')) {
    text = text.substring(4).trim();
  }
  if (text.startsWith('[')) {
    final end = text.indexOf(']');
    return end > 1 ? text.substring(1, end) : null;
  }
  final colon = text.lastIndexOf(':');
  if (colon > 0 &&
      text.indexOf(':') == colon &&
      int.tryParse(text.substring(colon + 1)) != null) {
    text = text.substring(0, colon);
  }
  text = text.replaceFirst(RegExp(r'\.+$'), '');
  return text.isEmpty ? null : text;
}

class RequestDetailSheet extends StatelessWidget {
  const RequestDetailSheet({
    super.key,
    required this.request,
    this.showAppLink = true,
  });

  final ObservedRequest request;

  final bool showAppLink;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final host = requestHostOf(request);
    final parsed = DnsLogMessage.parse(request.message);
    final elapsed = request.elapsedMs;
    final startedAt = elapsed == null
        ? request.timestamp
        : request.timestamp - elapsed;
    final (statusColor, statusGlyph) = requestStatusStyle(
      context,
      request.status,
    );

    return CommonScaffold(
      title: context.l10n.obsRequestDetailTitle,
      body: PageBody(
        children: [
          DetailHeroCard(
            glyph: statusGlyph,
            color: statusColor,
            title: request.title.isEmpty ? '—' : request.title,
            subtitle: request.status.explanation,
            chips: [
              TonalChip(
                label: request.status.label,
                color: statusColor.withValues(alpha: 0.14),
                foregroundColor: statusColor,
              ),
              DetailMetaChip(label: request.source.label),
              if (request.cached)
                DetailMetaChip(label: context.l10n.obsCachedChip),
              DetailMetaChip(label: _stampOf(request.timestamp)),
            ],
          ),
          DomainActionRow(host: host),
          SectionBlock(
            title: context.l10n.obsTimeline,
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
            child: CommonCard(
              padding: EdgeInsets.zero,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
                child: _RequestTimeline(
                  steps: [
                    (
                      glyph: TablerIcons.send,
                      color: colorScheme.primary,
                      label: context.l10n.obsTime,
                      value: _stampOf(startedAt),
                    ),
                    (
                      glyph: TablerIcons.filter,
                      color: colorScheme.onSurfaceVariant,
                      label: context.l10n.obsRule,
                      value: requestRuleOf(request, context.l10n),
                    ),
                    (
                      glyph: statusGlyph,
                      color: statusColor,
                      label: context.l10n.obsHandling,
                      value: requestHandlingOf(request, context.l10n),
                    ),
                  ],
                ),
              ),
            ),
          ),
          SectionBlock(
            title: context.l10n.obsBasicInfo,
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
            child: DetailInfoCard(
              children: [
                KeyValueRow(
                  label: context.l10n.obsTime,
                  value: _stampOf(request.timestamp),
                  tabular: true,
                ),
                KeyValueRow(
                  label: context.l10n.obsSource,
                  value: request.source.label,
                ),
                if (request.protocol case final protocol?
                    when protocol.isNotEmpty)
                  KeyValueRow(
                    label: context.l10n.obsProtocol,
                    value: protocol,
                    tabular: true,
                  ),
                if (request.packageName case final packageName?
                    when packageName.isNotEmpty)
                  KeyValueRow(
                    label: context.l10n.obsAppPackage,
                    value: packageName,
                    tabular: true,
                  ),
                if (request.packageName case final packageName?
                    when showAppLink && packageName.isNotEmpty)
                  ListItem(
                    title: Text(context.l10n.obsViewAppRequests),
                    trailing: Icon(
                      TablerIcons.chevron_right,
                      size: 18,
                      color: colorScheme.onSurfaceVariant,
                    ),
                    onTap: () {
                      Navigator.of(context).pop();
                      context.push(ObservabilityPaths.appRequests(packageName));
                    },
                  ),
                if (parsed.resolved case final resolved?)
                  KeyValueRow(
                    label: context.l10n.obsResolved,
                    value: resolved,
                    tabular: true,
                  ),
                if (request.elapsedMs case final elapsed?)
                  KeyValueRow(
                    label: context.l10n.obsElapsed,
                    value: obsFormatLatency(elapsed, context.l10n),
                    tabular: true,
                  ),
                if (request.blockSubscriptionId case final id?)
                  KeyValueRow(
                    label: context.l10n.obsBlockingSubscription,
                    value: 'sub_$id',
                    tabular: true,
                  ),
              ],
            ),
          ),
          SectionBlock(
            title: context.l10n.obsRuleMatch,
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
            child: DetailInfoCard(
              children: [
                KeyValueRow(
                  label: context.l10n.obsRule,
                  value: requestRuleOf(request, context.l10n),
                  tabular: true,
                ),
                KeyValueRow(
                  label: context.l10n.obsHandling,
                  value: requestHandlingOf(request, context.l10n),
                ),
                if (parsed.error case final error?)
                  KeyValueRow(
                    label: context.l10n.obsError,
                    value: error,
                    tabular: true,
                  ),
              ],
            ),
          ),
          if (host != null) AgentAnalysisSection(domain: host),
          if (request.message case final message? when message.isNotEmpty)
            SectionBlock(
              title: context.l10n.obsRawRecord,
              footer: context.l10n.obsRawRecordFooter,
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
              child: CommonCard(
                padding: const EdgeInsets.all(14),
                inert: true,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    SelectableText(
                      message.split(',').map((part) => part.trim()).join('\n'),
                      textAlign: TextAlign.start,
                      style: AppTextRole.code
                          .of(context)
                          .copyWith(color: colorScheme.onSurface),
                    ),
                  ],
                ),
              ),
            ),
          ListFooter(
            text: request.status == RequestStatus.error
                ? context.l10n.obsFailedHint
                : context.l10n.obsRulesHint,
          ),
          const SizedBox(height: 16),
        ],
      ),
    );
  }
}

typedef _TimelineStep = ({
  IconData glyph,
  Color color,
  String label,
  String value,
});

class _RequestTimeline extends StatelessWidget {
  const _RequestTimeline({required this.steps});

  final List<_TimelineStep> steps;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        for (var index = 0; index < steps.length; index++)
          _TimelineRow(
            step: steps[index],
            last: index == steps.length - 1,
          ),
      ],
    );
  }
}

class _TimelineRow extends StatelessWidget {
  const _TimelineRow({required this.step, required this.last});

  final _TimelineStep step;
  final bool last;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          SizedBox(
            width: 24,
            child: Column(
              children: [
                Container(
                  width: 22,
                  height: 22,
                  decoration: BoxDecoration(
                    color: step.color.withValues(alpha: 0.14),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(step.glyph, size: 13, color: step.color),
                ),
                if (!last)
                  Expanded(
                    child: Container(
                      width: 2,
                      margin: const EdgeInsets.symmetric(vertical: 3),
                      decoration: BoxDecoration(
                        color: colorScheme.outlineVariant,
                        borderRadius: BorderRadius.circular(1),
                      ),
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Padding(
              padding: EdgeInsets.only(top: 1, bottom: last ? 0 : 16),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Text(
                      step.label,
                      style: AppTextRole.supportingText.of(context),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Flexible(
                    child: Text(
                      step.value,
                      textAlign: TextAlign.end,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: AppTextRole.numeric
                          .of(context)
                          .copyWith(color: colorScheme.onSurface),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
