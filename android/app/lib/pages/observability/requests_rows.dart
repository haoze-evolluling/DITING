part of 'requests_page.dart';

(Color, IconData) requestStatusStyle(BuildContext context, RequestStatus status) {
  final colorScheme = context.colorScheme;
  return switch (status) {
    RequestStatus.passed => (colorScheme.success, TablerIcons.circle_check),
    RequestStatus.rewritten => (colorScheme.primary, TablerIcons.pencil),
    RequestStatus.blocked => (colorScheme.warning, TablerIcons.ban),
    RequestStatus.error => (colorScheme.error, TablerIcons.alert_circle),
    RequestStatus.bypassed => (colorScheme.onSurfaceVariant, TablerIcons.arrows_shuffle),
    RequestStatus.all => (colorScheme.onSurfaceVariant, TablerIcons.info_circle),
  };
}

String _twoDigits(int value) => value.toString().padLeft(2, '0');

String _timeOfDay(int timestamp) {
  final time = DateTime.fromMillisecondsSinceEpoch(timestamp);
  return '${_twoDigits(time.hour)}:${_twoDigits(time.minute)}:'
      '${_twoDigits(time.second)}';
}

String _stampOf(int timestamp) {
  final time = DateTime.fromMillisecondsSinceEpoch(timestamp);
  return '${time.year}-${_twoDigits(time.month)}-${_twoDigits(time.day)} '
      '${_twoDigits(time.hour)}:${_twoDigits(time.minute)}:'
      '${_twoDigits(time.second)}';
}

class RequestRow extends ConsumerWidget {
  const RequestRow({super.key, required this.request, required this.onTap});

  final ObservedRequest request;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final colorScheme = context.colorScheme;
    final (statusColor, statusGlyph) = requestStatusStyle(
      context,
      request.status,
    );
    final title = request.title.isEmpty ? '—' : request.title;
    final packageName = request.packageName;
    final appLabel = packageName == null || packageName.isEmpty
        ? null
        : ref.watch(appLabelMapProvider)[packageName] ?? packageName;

    return ListItem(
      leading: Icon(statusGlyph, size: 20, color: statusColor),
      title: Row(
        children: [
          Expanded(
            child: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis),
          ),
          const SizedBox(width: 8),
          Text(
            _timeOfDay(request.timestamp),
            style: AppTextRole.supportingText
                .of(context)
                .copyWith(
                  color: colorScheme.onSurfaceVariant,
                  fontFeatures: appTabularFigures,
                ),
          ),
        ],
      ),
      subtitle: Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 8,
          runSpacing: 4,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text(
              request.source.label(context.l10n),
              style: AppTextRole.supportingText
                  .of(context)
                  .copyWith(color: colorScheme.onSurfaceVariant),
            ),
            if (appLabel case final label?)
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTextRole.supportingText
                    .of(context)
                    .copyWith(color: colorScheme.onSurfaceVariant),
              ),
            TonalChip(
              label: request.status.label(context.l10n),
              color: statusColor.withValues(alpha: 0.14),
              foregroundColor: statusColor,
            ),
            if (request.elapsedMs case final elapsed?)
              Text(
                obsFormatLatency(elapsed, context.l10n),
                style: AppTextRole.supportingText
                    .of(context)
                    .copyWith(
                      color: elapsed >= 600
                          ? colorScheme.warning
                          : colorScheme.onSurfaceVariant,
                      fontFeatures: appTabularFigures,
                    ),
              ),
          ],
        ),
      ),
      trailing: Icon(
        TablerIcons.chevron_right,
        size: 18,
        color: colorScheme.onSurfaceVariant,
      ),
      onTap: onTap,
    );
  }
}

sealed class _RequestFeedEntry {
  const _RequestFeedEntry();
}

class _MinuteEntry extends _RequestFeedEntry {
  const _MinuteEntry({
    required this.minute,
    required this.total,
    required this.failed,
  });

  final DateTime minute;
  final int total;
  final int failed;
}

class _RequestEntry extends _RequestFeedEntry {
  const _RequestEntry({required this.request, required this.position});

  final ObservedRequest request;
  final ItemPosition position;
}

List<_RequestFeedEntry> _requestEntries(List<ObservedRequest> items) {
  final entries = <_RequestFeedEntry>[];
  final byMinute = <int, List<ObservedRequest>>{};
  for (final request in items) {
    byMinute.putIfAbsent(request.timestamp ~/ 60000, () => []).add(request);
  }
  for (final group in byMinute.values) {
    final failed = group
        .where((request) => request.status == RequestStatus.error)
        .length;
    entries.add(
      _MinuteEntry(
        minute: DateTime.fromMillisecondsSinceEpoch(group.first.timestamp),
        total: group.length,
        failed: failed,
      ),
    );
    for (var index = 0; index < group.length; index++) {
      entries.add(
        _RequestEntry(
          request: group[index],
          position: ItemPosition.get(index, group.length),
        ),
      );
    }
  }
  return entries;
}

String _minuteOf(DateTime time) =>
    '${_twoDigits(time.hour)}:${_twoDigits(time.minute)}';

class _MinuteHeader extends StatelessWidget {
  const _MinuteHeader({
    required this.minute,
    required this.total,
    required this.failed,
  });

  final DateTime minute;
  final int total;
  final int failed;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 18, 20, 6),
      child: Row(
        spacing: 6,
        children: [
          Text(
            _minuteOf(minute),
            style: AppTextRole.sectionLabel.of(context),
          ),
          const Spacer(),
          Text('$total', style: AppTextRole.numeric.of(context)),
          if (failed > 0) ...[
            Icon(
              TablerIcons.alert_circle,
              size: 14,
              color: colorScheme.error,
            ),
            Text(
              '$failed',
              style: AppTextRole.numeric
                  .of(context)
                  .copyWith(color: colorScheme.error),
            ),
          ],
        ],
      ),
    );
  }
}
