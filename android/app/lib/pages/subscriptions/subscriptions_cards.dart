part of 'subscriptions_page.dart';

class _UpdateProgressBar extends StatefulWidget {
  const _UpdateProgressBar({
    required this.progress,
    required this.visible,
    required this.text,
    required this.value,
    this.padding = EdgeInsets.zero,
    this.opacity = 1,
  });

  final double progress;
  final bool visible;
  final String text;
  final String value;
  final EdgeInsetsGeometry padding;
  final double opacity;

  @override
  State<_UpdateProgressBar> createState() => _UpdateProgressBarState();
}

class _UpdateProgressBarState extends State<_UpdateProgressBar>
    with SingleTickerProviderStateMixin {
  late final AnimationController _reveal;
  double _lastProgress = 0;

  @override
  void initState() {
    super.initState();
    _reveal = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 240),
      reverseDuration: const Duration(milliseconds: 320),
      value: widget.visible ? 1 : 0,
    );
  }

  @override
  void didUpdateWidget(_UpdateProgressBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.visible != oldWidget.visible) {
      if (widget.visible) {
        _reveal.forward();
      } else {
        _reveal.reverse();
      }
    }
  }

  @override
  void dispose() {
    _reveal.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final stepDuration = widget.progress < _lastProgress
        ? Duration.zero
        : const Duration(milliseconds: 220);
    _lastProgress = widget.progress;
    return AnimatedBuilder(
      animation: _reveal,
      builder: (context, child) => ClipRect(
        child: Align(
          alignment: Alignment.topCenter,
          heightFactor: Curves.easeOutCubic.transform(_reveal.value),
          child: Opacity(opacity: _reveal.value * widget.opacity, child: child),
        ),
      ),
      child: Padding(
        padding: widget.padding,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 6,
          children: [
            Row(
              children: [
                Text(
                  widget.text,
                  style: AppTextRole.supportingText.of(context),
                ),
                const Spacer(),
                Text(
                  widget.value,
                  style: AppTextRole.supportingText
                      .of(context)
                      .copyWith(fontFeatures: appTabularFigures),
                ),
              ],
            ),
            TweenAnimationBuilder<double>(
              tween: Tween<double>(begin: 0, end: widget.progress),
              duration: stepDuration,
              curve: Curves.easeOutCubic,
              builder: (context, value, _) =>
                  CommonLinearProgress(value: value, minHeight: 4),
            ),
          ],
        ),
      ),
    );
  }
}

class _SubscriptionUpdateBanner extends ConsumerWidget {
  const _SubscriptionUpdateBanner();

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final update = ref.watch(subscriptionUpdateProvider);
    final percent = (update.progress * 100).round().clamp(0, 100);
    final value = update.totalCount > 1
        ? '${update.currentIndex}/${update.totalCount} · $percent%'
        : '$percent%';
    return _UpdateProgressBar(
      progress: update.progress,
      visible: update.progressVisible,
      text: context.l10n.subsUpdating,
      value: value,
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
    );
  }
}

class _CardUpdateProgress extends ConsumerWidget {
  const _CardUpdateProgress({required this.entryId, this.opacity = 1});

  final int entryId;
  final double opacity;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final progress = ref.watch(
      subscriptionUpdateProvider.select(
        (state) => state.cardProgressId == entryId ? state.cardProgress : 0.0,
      ),
    );
    final visible = ref.watch(
      subscriptionUpdateProvider.select(
        (state) => state.cardProgressId == entryId && state.cardProgressVisible,
      ),
    );
    final percent = (progress * 100).round().clamp(0, 100);
    return _UpdateProgressBar(
      progress: progress,
      visible: visible,
      text: context.l10n.subsUpdating,
      value: '$percent%',
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
      opacity: opacity,
    );
  }
}

class _SubscriptionCard extends StatelessWidget {
  const _SubscriptionCard({
    required this.entry,
    required this.isUpdating,
    required this.busy,
    required this.onToggle,
    required this.onUpdate,
    required this.onDelete,
    required this.onEdit,
    required this.onConfigure,
  });

  final SubscriptionEntry entry;

  final bool isUpdating;

  final bool busy;
  final ValueChanged<bool> onToggle;
  final VoidCallback onUpdate;
  final VoidCallback onDelete;
  final VoidCallback onEdit;

  final VoidCallback onConfigure;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final hasError = entry.isFailed;
    final mirror = entry.record.mirrorTemplate;
    final dim = entry.enabled ? 1.0 : 0.6;
    Color fade(Color color) =>
        dim >= 1 ? color : color.withValues(alpha: color.a * dim);
    final titleStyle = AppTextRole.rowTitle.of(context);
    final supportingStyle = AppTextRole.supportingText.of(context);
    final supportingColor = fade(
      supportingStyle.color ?? colorScheme.onSurfaceVariant,
    );
    return CommonCard(
      isError: hasError,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ListItem(
            leading: Icon(
              entry.isRemote
                  ? TablerIcons.cloud_network
                  : TablerIcons.file_import,
              size: 20,
              color: fade(hasError ? colorScheme.error : colorScheme.primary),
            ),
            title: Text(
              entry.name,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: titleStyle.copyWith(
                color: fade(titleStyle.color ?? colorScheme.onSurface),
              ),
            ),
            subtitle: Text(
              '${entry.groupKey} · ${entry.sourceType.label(context.l10n)}',
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: supportingStyle.copyWith(color: supportingColor),
            ),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              spacing: 2,
              children: [
                if (isUpdating || entry.isImporting)
                  Padding(
                    padding: const EdgeInsets.only(right: 4),
                    child: CommonCircleLoading(
                      size: 16,
                      color: fade(colorScheme.primary),
                    ),
                  ),
                CommonSwitch(
                  value: entry.enabled,
                  onChanged: onToggle,
                  opacity: dim,
                ),
                CommonPopupBox(
                  targetBuilder: (open) => IconButton(
                    tooltip: UiLocalizations.of(context).more,
                    onPressed: open,
                    icon: Icon(
                      TablerIcons.dots,
                      color: fade(colorScheme.onSurfaceVariant),
                    ),
                  ),
                  popupBuilder: (_) => CommonPopupMenu(
                    items: [
                      CommonPopupMenuItem(
                        label: entry.isRemote
                            ? context.l10n.subsUpdateNow
                            : context.l10n.subsReimport,
                        glyph: TablerIcons.refresh,
                        onPressed: busy ? null : onUpdate,
                      ),
                      CommonPopupMenuItem(
                        label: context.l10n.subsEdit,
                        glyph: TablerIcons.adjustments,
                        onPressed: busy ? null : onConfigure,
                      ),
                      CommonPopupMenuItem(
                        label: context.l10n.subsRename,
                        glyph: TablerIcons.pencil,
                        onPressed: onEdit,
                      ),
                      if (entry.isRemote)
                        CommonPopupMenuItem(
                          label: context.l10n.subsQrCode,
                          glyph: TablerIcons.qrcode,
                          onPressed: busy
                              ? null
                              : () => showSheet<void>(
                                  context: context,
                                  builder: (_) => _SubscriptionQrSheet(
                                    name: entry.name,
                                    url: entry.url,
                                  ),
                                ),
                        ),
                      CommonPopupMenuItem(
                        label: context.l10n.subsDeleteTitle,
                        glyph: TablerIcons.trash,
                        danger: true,
                        onPressed: onDelete,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 8,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    MetaChip(
                      label: _lineCountLabel(entry, context.l10n),
                      opacity: dim,
                    ),
                    MetaChip(
                      label: _updatedLabel(entry, context.l10n),
                      opacity: dim,
                    ),
                    if (entry.health != SubscriptionHealth.ok)
                      MetaChip(
                        label: _healthLabel(context.l10n, entry.health),
                        opacity: dim,
                      ),
                    if (entry.consecutiveFailureCount > 0)
                      MetaChip(
                        label: context.l10n.subsConsecutiveFailures(
                          entry.consecutiveFailureCount,
                        ),
                        opacity: dim,
                      ),
                    if (!entry.isRemote)
                      MetaChip(
                        label: context.l10n.subsLocalFileSubscription,
                        opacity: dim,
                      ),
                    if (mirror != null)
                      MetaChip(
                        label: entry.record.mirrorFallback
                            ? context.l10n.subsMirrorFallbackShort
                            : context.l10n.subsMirrorNoFallback,
                        opacity: dim,
                      ),
                  ],
                ),
                Text(
                  entry.isRemote ? entry.url : _fileNameOf(entry.url),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: supportingStyle.copyWith(
                    color: supportingColor,
                    fontFeatures: appTabularFigures,
                  ),
                ),
                if (mirror != null)
                  Text(
                    context.l10n.subsMirrorName(mirror),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: supportingStyle.copyWith(
                      color: supportingColor,
                      fontFeatures: appTabularFigures,
                    ),
                  ),
                if (hasError)
                  Row(
                    spacing: 6,
                    children: [
                      Icon(
                        TablerIcons.alert_circle,
                        size: 16,
                        color: fade(colorScheme.error),
                      ),
                      Expanded(
                        child: Text(
                          entry.importError ??
                              context.l10n.subsLastUpdateFailed,
                          style: supportingStyle.copyWith(
                            color: fade(colorScheme.error),
                          ),
                        ),
                      ),
                    ],
                  ),
                Text(
                  context.l10n.subsRulesStored(
                    _formatCount(entry.ruleCount),
                    entry.isRemote
                        ? context.l10n.subsActionRemote
                        : context.l10n.subsActionLocal,
                  ),
                  style: supportingStyle.copyWith(color: supportingColor),
                ),
              ],
            ),
          ),
          _CardUpdateProgress(entryId: entry.id, opacity: dim),
        ],
      ),
    );
  }

  static String _fileNameOf(String uri) {
    final segment = Uri.tryParse(uri)?.pathSegments.lastOrNull ?? uri;
    return segment.isEmpty ? uri : segment;
  }

  static String _lineCountLabel(SubscriptionEntry entry, AppL10n l10n) =>
      l10n.subsRuleCountValue(_formatCount(entry.ruleCount));

  static String _updatedLabel(SubscriptionEntry entry, AppL10n l10n) {
    if (entry.lastUpdated <= 0) {
      return l10n.subsNeverUpdated;
    }
    return _formatTimestamp(entry.lastUpdated);
  }

  static String _healthLabel(AppL10n l10n, SubscriptionHealth health) =>
      switch (health) {
        SubscriptionHealth.ok => l10n.subscriptionHealthOk,
        SubscriptionHealth.unchanged => l10n.subscriptionHealthUnchanged,
        SubscriptionHealth.cached => l10n.subscriptionHealthCached,
        SubscriptionHealth.failed => l10n.subscriptionHealthFailed,
      };
}

String _formatTimestamp(int epochMs) {
  final time = DateTime.fromMillisecondsSinceEpoch(epochMs);
  String two(int value) => value.toString().padLeft(2, '0');
  return '${two(time.month)}-${two(time.day)} '
      '${two(time.hour)}:${two(time.minute)}';
}

class _SubscriptionQrSheet extends StatelessWidget {
  const _SubscriptionQrSheet({required this.name, required this.url});

  final String name;
  final String url;

  @override
  Widget build(BuildContext context) {
    return CommonScaffold(
      title: context.l10n.subsQrCode,
      body: PageBody(
        children: [
          const SizedBox(height: 8),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  name,
                  textAlign: TextAlign.center,
                  style: AppTextRole.sectionTitle.of(context),
                ),
                const SizedBox(height: 18),
                Center(child: QrCodeView(data: url, size: 260)),
                const SizedBox(height: 16),
                Text(
                  context.l10n.subsQrCodeHint,
                  textAlign: TextAlign.center,
                  style: AppTextRole.supportingText.of(context),
                ),
                const SizedBox(height: 10),
                AppSelectableText(
                  url,
                  textAlign: TextAlign.center,
                  style: AppTextRole.numeric.of(context),
                ),
                const SizedBox(height: 8),
                Center(
                  child: TextButton.icon(
                    onPressed: () async {
                      await Clipboard.setData(ClipboardData(text: url));
                      if (context.mounted) {
                        showAppSnack(context, context.l10n.commonCopied(url));
                      }
                    },
                    icon: const Icon(TablerIcons.copy, size: 18),
                    label: Text(context.l10n.commonCopy),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
