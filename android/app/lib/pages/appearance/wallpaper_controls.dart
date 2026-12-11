part of 'wallpaper_page.dart';

String wallpaperEffectLabel(AppL10n l10n, WallpaperEffect effect) =>
    switch (effect) {
      WallpaperEffect.top => l10n.backgroundEffectTop,
      WallpaperEffect.clear => l10n.backgroundEffectClear,
      WallpaperEffect.muted => l10n.backgroundEffectMuted,
      WallpaperEffect.blur => l10n.backgroundEffectBlur,
      WallpaperEffect.fade => l10n.backgroundEffectFade,
      WallpaperEffect.original => l10n.backgroundEffectOriginal,
    };

class _WallpaperSection extends StatelessWidget {
  const _WallpaperSection({
    required this.title,
    this.footer,
    required this.child,
  });

  final String title;
  final String? footer;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ListHeader(title: title),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: child,
        ),
        if (footer != null) ListFooter(text: footer!),
      ],
    );
  }
}

class WallpaperEffectPicker extends StatelessWidget {
  const WallpaperEffectPicker({
    super.key,
    required this.selected,
    required this.frameOf,
    required this.onSelected,
  });

  static const _previewArea = 10000.0;

  final WallpaperEffect selected;
  final WallpaperFrame? Function(WallpaperEffect effect) frameOf;
  final ValueChanged<WallpaperEffect> onSelected;

  @override
  Widget build(BuildContext context) {
    final aspectRatio = wallpaperAreaOf(MediaQuery.sizeOf(context)).aspectRatio;
    final width = math.sqrt(_previewArea * aspectRatio);
    return CommonCard(
      inert: true,
      padding: const EdgeInsets.symmetric(vertical: 14),
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 14),
        child: Row(
          spacing: 10,
          children: [
            for (final effect in WallpaperEffect.values)
              SizedBox(
                width: width,
                child: _WallpaperEffectOption(
                  label: wallpaperEffectLabel(context.l10n, effect),
                  aspectRatio: aspectRatio,
                  frame: frameOf(effect),
                  isSelected: effect == selected,
                  onPressed: () => onSelected(effect),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _WallpaperEffectOption extends StatelessWidget {
  const _WallpaperEffectOption({
    required this.label,
    required this.aspectRatio,
    required this.frame,
    required this.isSelected,
    required this.onPressed,
  });

  static const _corner = 12.0;

  final String label;
  final double aspectRatio;
  final WallpaperFrame? frame;
  final bool isSelected;
  final VoidCallback onPressed;

  Widget _buildSample(ColorScheme colorScheme, double opacity) {
    final color = SurfaceLevel.card
        .colorOf(colorScheme)
        .withValues(alpha: opacity);
    Widget card(int flex) => Expanded(
      flex: flex,
      child: DecoratedBox(
        decoration: BoxDecoration(
          color: color,
          borderRadius: BorderRadius.circular(5),
        ),
      ),
    );
    return FractionallySizedBox(
      widthFactor: 0.82,
      heightFactor: 0.72,
      alignment: const Alignment(0, 0.5),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 4,
        children: [
          card(3),
          Expanded(
            flex: 4,
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 4,
              children: [card(1), card(1)],
            ),
          ),
          card(3),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final frame = this.frame;
    final shape = AppShape.all(_corner);
    final border = isSelected
        ? BorderSide(color: colorScheme.primary, width: 2)
        : BorderSide(color: colorScheme.outlineVariant);
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: onPressed,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        spacing: 8,
        children: [
          AspectRatio(
            aspectRatio: aspectRatio,
            child: Container(
              clipBehavior: Clip.antiAlias,
              decoration: ShapeDecoration(
                color: SurfaceLevel.page.colorOf(colorScheme),
                shape: shape,
              ),
              foregroundDecoration: ShapeDecoration(
                shape: shape.copyWith(side: border),
              ),
              child: frame == null
                  ? null
                  : Stack(
                      fit: StackFit.expand,
                      children: [
                        CustomPaint(painter: WallpaperPainter(frame)),
                        _buildSample(colorScheme, frame.opacity),
                      ],
                    ),
            ),
          ),
          Text(
            label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: AppTextRole.supportingText
                .of(context)
                .copyWith(
                  color: isSelected
                      ? colorScheme.primary
                      : colorScheme.onSurfaceVariant,
                ),
          ),
        ],
      ),
    );
  }
}

class WallpaperFocusEditor extends StatefulWidget {
  const WallpaperFocusEditor({
    super.key,
    required this.picture,
    required this.target,
    required this.focus,
    required this.onChanged,
  });

  final WallpaperPicture picture;
  final Size target;
  final Offset focus;
  final ValueChanged<Offset> onChanged;

  @override
  State<WallpaperFocusEditor> createState() => _WallpaperFocusEditorState();
}

class _WallpaperFocusEditorState extends State<WallpaperFocusEditor> {
  static const _maxWidth = 320.0;
  static const _maxHeight = 200.0;

  late Offset _focus = widget.focus;
  Offset _grab = Offset.zero;
  bool _dragging = false;

  @override
  void didUpdateWidget(covariant WallpaperFocusEditor oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!_dragging && widget.focus != oldWidget.focus) {
      _focus = widget.focus;
    }
  }

  @override
  Widget build(BuildContext context) {
    final source = widget.picture.sourceSize;
    final colorScheme = context.colorScheme;
    return CommonCard(
      inert: true,
      padding: const EdgeInsets.all(16),
      child: Column(
        spacing: 12,
        children: [
          ConstrainedBox(
            constraints: const BoxConstraints(
              maxWidth: _maxWidth,
              maxHeight: _maxHeight,
            ),
            child: AspectRatio(
              aspectRatio: source.aspectRatio,
              child: LayoutBuilder(
                builder: (_, constraints) {
                  final size = constraints.biggest;
                  Rect frameOf(Offset focus) =>
                      wallpaperSourceRect(size, widget.target, focus);
                  Offset normalize(Offset center) =>
                      Offset(center.dx / size.width, center.dy / size.height);
                  final frame = frameOf(_focus);
                  void moveTo(Offset position) {
                    final center = frameOf(normalize(position - _grab)).center;
                    final next = normalize(center);
                    if (next == _focus) return;
                    setState(() => _focus = next);
                  }

                  void commit() => widget.onChanged(_focus);
                  void start(Offset position) {
                    _dragging = true;
                    _grab = frame.contains(position)
                        ? position - frame.center
                        : Offset.zero;
                  }

                  void end() {
                    if (!_dragging) return;
                    _dragging = false;
                    commit();
                  }

                  final isHorizontal =
                      size.width - frame.width > size.height - frame.height;
                  void down(DragDownDetails details) =>
                      start(details.localPosition);
                  void update(DragUpdateDetails details) =>
                      moveTo(details.localPosition);
                  return GestureDetector(
                    onTapUp: (details) {
                      _grab = Offset.zero;
                      moveTo(details.localPosition);
                      commit();
                    },
                    onHorizontalDragDown: isHorizontal ? down : null,
                    onHorizontalDragUpdate: isHorizontal ? update : null,
                    onHorizontalDragEnd: isHorizontal ? (_) => end() : null,
                    onHorizontalDragCancel: isHorizontal ? end : null,
                    onVerticalDragDown: isHorizontal ? null : down,
                    onVerticalDragUpdate: isHorizontal ? null : update,
                    onVerticalDragEnd: isHorizontal ? null : (_) => end(),
                    onVerticalDragCancel: isHorizontal ? null : end,
                    child: ClipRSuperellipse(
                      borderRadius: AppRadius.standard,
                      child: CustomPaint(
                        size: size,
                        foregroundPainter: _WallpaperFocusPainter(
                          frame: frame,
                          scrim: colorScheme.scrim.withValues(alpha: 0.5),
                          border: colorScheme.brightness == Brightness.light
                              ? colorScheme.surfaceContainerLowest
                              : colorScheme.onSurface,
                        ),
                        child: RawImage(
                          image: widget.picture.image,
                          fit: BoxFit.fill,
                        ),
                      ),
                    ),
                  );
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _WallpaperFocusPainter extends CustomPainter {
  final Rect frame;
  final Color scrim;
  final Color border;

  const _WallpaperFocusPainter({
    required this.frame,
    required this.scrim,
    required this.border,
  });

  @override
  void paint(Canvas canvas, Size size) {
    final shape = RRect.fromRectAndRadius(frame, const Radius.circular(12));
    canvas
      ..drawDRRect(
        RRect.fromRectAndRadius(Offset.zero & size, Radius.zero),
        shape,
        Paint()..color = scrim,
      )
      ..drawRRect(
        shape.deflate(1),
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 2
          ..color = border,
      );
  }

  @override
  bool shouldRepaint(_WallpaperFocusPainter oldDelegate) =>
      oldDelegate.frame != frame ||
      oldDelegate.scrim != scrim ||
      oldDelegate.border != border;
}

class WallpaperSliderRow extends StatelessWidget {
  const WallpaperSliderRow({
    super.key,
    required this.label,
    required this.value,
    required this.isCustom,
    required this.onChanged,
    this.description,
    this.min = 0,
    this.max = 1,
    this.divisions,
    this.formatValue,
  });

  final String label;
  final String? description;
  final double value;
  final double min;
  final double max;
  final int? divisions;
  final bool isCustom;
  final ValueChanged<double?> onChanged;
  final String Function(double value)? formatValue;

  String _textOf(BuildContext context, double value) {
    final format = formatValue;
    if (format != null) return format(value);
    return '${(value * 100).round()}%';
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final text = isCustom
        ? _textOf(context, value)
        : '${context.l10n.backgroundAuto} · ${_textOf(context, value)}';
    final style = AppTextRole.supportingText
        .of(context)
        .copyWith(
          color: colorScheme.onSurfaceVariant,
          fontFeatures: appTabularFigures,
        );
    return DecorationListItem(
      contentPadding: const EdgeInsets.fromLTRB(16, 8, 8, 4),
      minVerticalPadding: 4,
      title: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        spacing: 2,
        children: [
          Row(
            spacing: 10,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(label, style: AppTextRole.rowTitle.of(context)),
                    if (description != null)
                      Text(
                        description!,
                        style: AppTextRole.supportingText
                            .of(context)
                            .copyWith(color: colorScheme.onSurfaceVariant),
                      ),
                  ],
                ),
              ),
              Text(text, style: style),
              if (isCustom)
                IconButton(
                  onPressed: () => onChanged(null),
                  tooltip: context.l10n.backgroundResetAuto,
                  iconSize: 18,
                  color: colorScheme.primary,
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints.tightFor(
                    width: 32,
                    height: 32,
                  ),
                  style: const ButtonStyle(
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  icon: const Icon(TablerIcons.restore, size: 18),
                )
              else
                const SizedBox(width: 32, height: 32),
            ],
          ),
          CommonSlider(
            value: value.clamp(min, max).toDouble(),
            min: min,
            max: max,
            divisions: divisions ?? ((max - min) * 100).round(),
            label: _textOf(context, value),
            onChanged: (next) => onChanged(next),
          ),
        ],
      ),
    );
  }
}
