// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'popup.dart';

class _CommonPopupMenuState extends State<CommonPopupMenu>
    with SingleTickerProviderStateMixin {
  late final _unfold = AnimationController.unbounded(vsync: this, value: 1);
  late final Animation<double> _items = _unfold.drive(const _Span(0.05, 0.4));
  late final Animation<double> _arrow = _unfold.drive(_arrowTurns);

  ValueListenable<bool>? _platter;
  late Listenable _motion = _unfold;
  _CarriedPress? _carried;
  _PopupSurface? _surface;
  ValueSetter<VoidCallback>? _runPicked;

  final List<_MenuStep> _path = [];
  bool _folding = false;
  final _menuKey = GlobalKey();
  final _cardKeys = <GlobalKey>[];
  final _checkedKey = GlobalKey();
  ScrollController? _lazyController;

  int? _pressed;
  Timer? _dwell;

  bool _landed = false;
  bool _carrying = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _revealChecked());
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final scope = _PopupScope.maybeOf(context);
    final platter = scope?.platter;
    if (platter != _platter) {
      _platter = platter;
      _motion = Listenable.merge([_unfold, ?platter]);
    }
    _runPicked = scope?.runPicked;
    _carried = scope?.press
      ?..onMove = _slideCarried
      ..onRelease = _releaseCarried
      ..onCancel = _cancelCarried;
    _surface = scope?.surface?..rectIn = _topCardIn;
  }

  @override
  void dispose() {
    _carried
      ?..onMove = null
      ..onRelease = null
      ..onCancel = null;
    _surface?.rectIn = null;
    _dwell?.cancel();
    _unfold.dispose();
    _lazyController?.dispose();
    super.dispose();
  }

  bool _buildsLazily(_MenuLevel level) =>
      widget.maxVisibleItems != null &&
      level.owner == null &&
      level.items.every(
        (item) =>
            item.subItems.isEmpty &&
            item.subtitle == null &&
            item.section == null,
      );

  void _revealChecked() {
    final row = _checkedKey.currentContext;
    if (!mounted || row == null) {
      return;
    }
    final visible = _maxVisibleItems;
    final alignment = (visible ~/ 2) / (visible - 0.5);
    Scrollable.maybeOf(row)?.position
        .ensureVisible(row.findRenderObject()!, alignment: alignment);
  }

  double _rowExtentOf(BuildContext context) =>
      _rowPadding(arrow: false).vertical +
      MediaQuery.textScalerOf(context).scale(_labelStyle.leading);

  int get _maxVisibleItems => widget.maxVisibleItems ?? _defaultMaxVisibleItems;

  double _maxHeightOf(BuildContext context, _MenuLevel level) {
    if (level.owner != null) {
      return double.infinity;
    }
    return 2 * _cardInset + (_maxVisibleItems + 0.5) * _rowExtentOf(context);
  }

  double _lazyWidthOf(BuildContext context, List<CommonPopupMenuItem> items) {
    final style = _labelStyle.of(context);
    final root = DefaultTextStyle.of(context).style.merge(style);
    final textScaler = MediaQuery.textScalerOf(context);
    final boldText = MediaQuery.boldTextOf(context);
    final limit = _maxWidth - 2 * _cardInset;
    var width = 0.0;
    for (final item in items) {
      if (_labelWidths.length >= 1024) {
        _labelWidths.clear();
      }
      final label = _labelWidths[(item.label, root, textScaler, boldText)] ??=
          EmojiText.widthOf(context, item.label, root);
      final checked = item.checked == true;
      final row =
          _rowPadding(arrow: checked).horizontal +
          (item.glyph != null ? _iconSize + (widget.dense ? 10 : 12) : 0) +
          label +
          (checked ? 8 + _submenuArrowSize : 0);
      width = math.max(width, row);
      if (width >= limit) {
        break;
      }
    }
    return width;
  }

  Widget _buildLazyContent(BuildContext context, _MenuLevel level) {
    final items = level.items;
    final extent = _rowExtentOf(context);
    final visible = _maxVisibleItems;
    final height = math.min(items.length, visible + 0.5) * extent;
    final controller = _lazyController ??= () {
      final checked = items.indexWhere((item) => item.checked == true);
      return ScrollController(
        initialScrollOffset: ((checked - visible ~/ 2) * extent).clamp(
          0.0,
          math.max(0.0, items.length * extent - height),
        ),
      );
    }();
    return SizedBox(
      width: _lazyWidthOf(context, items),
      height: height,
      child: ListView.builder(
        controller: controller,
        padding: EdgeInsets.zero,
        physics: const ClampingScrollPhysics(),
        itemExtent: extent,
        itemCount: items.length,
        itemBuilder: (context, index) =>
            _buildItem(context, items[index], index, active: true),
      ),
    );
  }

  List<_MenuLevel> _resolveLevels() {
    final levels = [
      _MenuLevel(
        items: widget.items,
        top: 0,
        fromWidth: _minWidth,
        minWidth: _minWidth,
        maxWidth: _maxWidth,
      ),
    ];
    for (final step in _path) {
      final parent = levels.last;
      if (step.index >= parent.items.length) {
        break;
      }
      final item = parent.items[step.index];
      if (item.subItems.isEmpty) {
        break;
      }
      final fromWidth = math.max(step.cardWidth, parent.minWidth);
      final minWidth = fromWidth * _levelWidthScale;
      levels.add(
        _MenuLevel(
          items: item.subItems,
          owner: item,
          step: step,
          top: math.max(0, step.itemTop - _cardInset),
          fromWidth: fromWidth,
          minWidth: minWidth,
          maxWidth: math.max(minWidth, _maxWidth),
        ),
      );
    }
    return levels;
  }

  GlobalKey _cardKeyAt(int index) {
    while (_cardKeys.length <= index) {
      _cardKeys.add(GlobalKey());
    }
    return _cardKeys[index];
  }

  Rect? _topCardIn(RenderBox popup) {
    final top = _resolveLevels().length - 1;
    if (top == 0 || top >= _cardKeys.length) {
      return null;
    }
    final card = _cardKeys[top].currentContext?.findRenderObject();
    if (card is! _RenderPopupMenuCard || !card.hasSize || !card.attached) {
      return null;
    }
    return MatrixUtils.transformRect(card.getTransformTo(popup), card._rect);
  }

  void _push(BuildContext itemContext, int index) {
    final itemBox = itemContext.findRenderObject() as RenderBox?;
    final stackBox = context.findRenderObject() as RenderBox?;
    final placed =
        itemBox != null &&
        stackBox != null &&
        itemBox.hasSize &&
        stackBox.hasSize;
    const _PopupUnfoldNotification().dispatch(context);
    setState(() {
      _folding = false;
      _path.add(
        _MenuStep(
          index: index,
          itemTop: placed
              ? itemBox.localToGlobal(Offset.zero, ancestor: stackBox).dy
              : 0,
          itemHeight: placed ? itemBox.size.height : 0,
          cardWidth: placed ? itemBox.size.width + 2 * _cardInset : _minWidth,
        ),
      );
    });
    _unfold.value = 0;
    _unfoldTop();
  }

  TickerFuture _springTo(double target, SpringDescription spring) {
    return _unfold.animateWith(
      SpringSimulation(spring, _unfold.value, target, _unfold.velocity),
    );
  }

  void _unfoldTop() {
    _springTo(1, _unfoldSpring).then((_) {
      if (mounted && !_folding) {
        _unfold.value = 1;
      }
    });
  }

  void _pop() {
    if (_path.isEmpty || _folding) {
      return;
    }
    setState(() => _folding = true);
    _springTo(0, _foldSpring).then((_) {
      if (!mounted || !_folding) {
        return;
      }
      setState(() {
        _folding = false;
        final step = _path.removeLast();
        if (_pressed == _headerIndex) {
          _pressed = step.index;
        }
        _unfold.value = 1;
      });
    });
  }

  void _toggleTop() {
    if (!_folding) {
      _pop();
      return;
    }
    setState(() => _folding = false);
    _unfoldTop();
  }

  void _select(VoidCallback onPressed) {
    Navigator.of(context).pop();
    final runPicked = _runPicked;
    if (runPicked == null) {
      onPressed();
    } else {
      runPicked(onPressed);
    }
  }

  _MenuRow? _rowAt(Offset position) {
    final box = _menuKey.currentContext?.findRenderObject();
    if (box is! RenderBox || !box.hasSize || box.size.isEmpty) {
      return null;
    }
    final painted = ElasticPress.paintBoundsOf(box);
    final local = box.globalToLocal(position);
    final result = BoxHitTestResult();
    box.hitTest(
      result,
      position: Offset(
        (local.dx - painted.left) * box.size.width / painted.width,
        (local.dy - painted.top) * box.size.height / painted.height,
      ),
    );
    for (final entry in result.path) {
      if (entry.target case RenderMetaData(metaData: final _MenuRow row)) {
        return row;
      }
    }
    return null;
  }

  bool _startPress(Offset position) {
    final row = _rowAt(position);
    if (row == null) {
      return false;
    }
    _hold(row);
    return true;
  }

  void _slidePress(Offset position) {
    final row = _rowAt(position);
    final index = row?.onTap == null ? null : row!.index;
    if (index == _pressed) {
      return;
    }
    if (index != null) {
      AppHaptics.selection(context);
    }
    _hold(row);
  }

  void _hold(_MenuRow? row) {
    _dwell?.cancel();
    _landed = false;
    final onTap = row?.onTap;
    final index = onTap == null ? null : row!.index;
    setState(() => _pressed = index);
    if (onTap == null || !row!.togglesSubMenu) {
      return;
    }
    _dwell = Timer(_dwellDuration, () {
      if (!mounted || _pressed != index) {
        return;
      }
      onTap();
      AppHaptics.selection(context);
      setState(() {
        _pressed = _headerIndex;
        _landed = true;
      });
    });
  }

  void _endPress(Offset position) {
    final onTap = _landed ? null : _rowAt(position)?.onTap;
    _cancelPress();
    onTap?.call();
  }

  void _cancelPress() {
    _dwell?.cancel();
    _landed = false;
    if (mounted && _pressed != null) {
      setState(() => _pressed = null);
    }
  }

  ElasticPressHandle? get _elastic {
    final menu = _menuKey.currentContext;
    return menu == null ? null : ElasticPress.maybeOf(menu);
  }

  bool get _platterShows => _platter?.value ?? false;

  void _slideCarried(Offset position) {
    if (!_carrying && !_platterShows) {
      _carrying = true;
      _elastic?.press(position);
    }
    if (_carrying) {
      _elastic?.drag(position);
    }
    _slidePress(position);
  }

  void _releaseCarried(Offset position) {
    _carrying = false;
    _elastic?.release();
    _endPress(position);
  }

  void _cancelCarried() {
    _carrying = false;
    _elastic?.release();
    _cancelPress();
  }

  @override
  Widget build(BuildContext context) {
    final levels = _resolveLevels();
    final topIndex = levels.length - 1;
    return PopScope(
      canPop: topIndex == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          _pop();
        }
      },
      child: ValueListenableBuilder<bool>(
        valueListenable: _platter ?? const AlwaysStoppedAnimation(false),
        builder: (_, platter, child) =>
            ElasticPress(enabled: !platter, pullPastEdges: true, child: child!),
        child: RawGestureDetector(
          key: _menuKey,
          gestures: {
            _RowPressRecognizer:
                GestureRecognizerFactoryWithHandlers<_RowPressRecognizer>(
                  () => _RowPressRecognizer(debugOwner: this),
                  (recognizer) => recognizer
                    ..onStart = _startPress
                    ..onUpdate = _slidePress
                    ..onEnd = _endPress
                    ..onCancel = _cancelPress,
                ),
          },
          child: Stack(
            alignment: Alignment.topRight,
            children: [
              for (var index = 0; index <= topIndex; index++)
                Padding(
                  key: ValueKey(index),
                  padding: EdgeInsets.only(top: levels[index].top),
                  child: _buildLevel(
                    context,
                    levels[index],
                    cardKey: _cardKeyAt(index),
                    depth: topIndex - index,
                    pivot: index < topIndex
                        ? _path[index].itemTop - levels[index].top
                        : 0,
                    covered: index < topIndex ? _path[index].index : null,
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

const _headerIndex = -1;
const _levelWidthScale = 1.12;
const _levelScaleStep = 0.05;
const _levelFadeStep = 0.2;
const _levelShadowStep = 1 / 3;
const _minShadow = 1 / 6;
const _widthSpan = 0.3;
const _glassSpan = _Span(0, 0.35);
final _arrowTurns = const _Span(0, 1).chain(Tween(begin: 0.0, end: 0.25));
final _labelWidths = <(String, TextStyle, TextScaler, bool), double>{};

extension _CommonPopupMenuStateBuild on _CommonPopupMenuState {
  EdgeInsets _rowPadding({required bool arrow}) => widget.dense
      ? (arrow ? _denseItemArrowPadding : _denseItemPadding)
      : (arrow ? _itemArrowPadding : _itemPadding);

  double get _iconSize => widget.dense ? _denseItemIconSize : _itemIconSize;

  AppTextRole get _labelStyle =>
      widget.dense ? AppTextRole.supportingText : AppTextRole.body;

  double get _minWidth => widget.dense ? _denseMenuMinWidth : _menuMinWidth;

  double get _maxWidth => widget.dense ? _denseMenuMaxWidth : _menuMaxWidth;

  Widget _buildRow(
    BuildContext context, {
    required CommonPopupMenuItem item,
    required int index,
    required VoidCallback? onTap,
    bool pressed = false,
    Animation<double>? arrowTurns,
  }) {
    final colorScheme = context.colorScheme;
    final enabled = onTap != null;
    final color = item.danger ? colorScheme.error : colorScheme.onSurface;
    final foregroundColor = enabled ? color : color.opacity30;
    final dense = widget.dense;
    Widget? arrow;
    if (item.subItems.isNotEmpty) {
      arrow = Icon(
        TablerIcons.chevron_right,
        size: _submenuArrowSize,
        color: foregroundColor,
      );
      if (arrowTurns != null) {
        arrow = RotationTransition(turns: arrowTurns, child: arrow);
      }
    } else if (item.checked == true) {
      arrow = Icon(
        TablerIcons.check,
        size: _submenuArrowSize,
        color: foregroundColor,
      );
    }
    final child = InkWell(
      customBorder: AppShape.all(_itemRadius),
      onTap: onTap,
      splashFactory: NoSplash.splashFactory,
      highlightColor: Colors.transparent,
      hoverColor: item.danger ? colorScheme.error.opacity10 : null,
      child: DecoratedBox(
        decoration: ShapeDecoration(
          color: pressed ? Theme.of(context).highlightColor : null,
          shape: AppShape.all(_itemRadius),
        ),
        child: Padding(
          padding: _rowPadding(arrow: arrow != null),
          child: Row(
            children: [
              if (item.glyph case final glyph?) ...[
                Icon(glyph, size: _iconSize, color: foregroundColor),
                SizedBox(width: dense ? 10 : 12),
              ],
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    EmojiText(
                      item.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: _labelStyle
                          .of(context)
                          .copyWith(color: foregroundColor),
                    ),
                    if (item.subtitle case final subtitle?)
                      EmojiText(
                        subtitle,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style:
                            (dense
                                    ? AppTextRole.caption
                                    : AppTextRole.supportingText)
                                .of(context)
                                .copyWith(
                                  color: enabled
                                      ? colorScheme.onSurfaceVariant
                                      : colorScheme.onSurfaceVariant.opacity30,
                                ),
                      ),
                  ],
                ),
              ),
              if (arrow != null) ...[const SizedBox(width: 8), arrow],
            ],
          ),
        ),
      ),
    );
    return MetaData(
      metaData: _MenuRow(
        index,
        onTap,
        togglesSubMenu:
            item.subItems.isNotEmpty && !(index == _headerIndex && _folding),
      ),
      behavior: HitTestBehavior.opaque,
      child: Semantics(
        button: true,
        enabled: enabled,
        checked: item.checked,
        child: child,
      ),
    );
  }

  Widget _buildItem(
    BuildContext context,
    CommonPopupMenuItem item,
    int index, {
    required bool active,
  }) {
    final pressed = active && _pressed == index;
    if (item.subItems.isNotEmpty) {
      return Builder(
        builder: (itemContext) => _buildRow(
          itemContext,
          item: item,
          index: index,
          pressed: pressed,
          onTap: () => _push(itemContext, index),
        ),
      );
    }
    final onPressed = item.onPressed;
    return _buildRow(
      context,
      item: item,
      index: index,
      pressed: pressed,
      onTap: onPressed == null ? null : () => _select(onPressed),
    );
  }

  Widget _buildSectionTitle(BuildContext context, String title) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 2),
      child: Semantics(
        header: true,
        child: EmojiText(
          title,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: AppTextRole.supportingText
              .of(context)
              .copyWith(color: context.colorScheme.onSurfaceVariant),
        ),
      ),
    );
  }

  Widget _buildContent(
    BuildContext context,
    _MenuLevel level, {
    required bool active,
    required int? covered,
  }) {
    final owner = level.owner;
    final checked = owner == null
        ? level.items.indexWhere((item) => item.checked == true)
        : -1;
    final items = [
      for (var index = 0; index < level.items.length; index++) ...[
        if (level.items[index].section case final section?) ...[
          if (index > 0)
            const CommonDivider(height: _dividerHeight, thickness: 1),
          if (section.title case final title?)
            _buildSectionTitle(context, title),
        ],
        Opacity(
          key: index == checked ? _checkedKey : null,
          opacity: index == covered ? 0 : 1,
          child: _buildItem(context, level.items[index], index, active: active),
        ),
      ],
    ];
    if (owner == null) {
      return Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: items,
      );
    }
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _buildRow(
          context,
          item: owner,
          index: _headerIndex,
          pressed: active && _pressed == _headerIndex,
          onTap: _toggleTop,
          arrowTurns: active ? _arrow : const AlwaysStoppedAnimation(0.25),
        ),
        IgnorePointer(
          ignoring: active && _folding,
          child: FadeTransition(
            opacity: active ? _items : kAlwaysCompleteAnimation,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const CommonDivider(height: _dividerHeight, thickness: 1),
                ...items,
              ],
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildLevel(
    BuildContext context,
    _MenuLevel level, {
    required GlobalKey cardKey,
    required int depth,
    required double pivot,
    required int? covered,
  }) {
    final receding = depth > 0;
    final step = receding ? null : level.step;
    final colorScheme = context.colorScheme;
    final glass = LiquidGlassScope.of(context)
        ? LiquidGlassStyle.menu(colorScheme)
        : null;
    final rim = glass == null ? null : LiquidGlassRim.menu(colorScheme);
    final fill = SurfaceLevel.floatingOf(colorScheme).colorOf(colorScheme);
    return GestureDetector(
      excludeFromSemantics: true,
      onTap: receding ? _pop : null,
      child: ExcludeSemantics(
        excluding: receding,
        child: RepaintBoundary(
          child: AnimatedBuilder(
            animation: _motion,
            builder: (context, child) {
              final unfold = _unfold.value;
              final settled = unfold.clamp(0.0, 1.0);
              final width = step == null
                  ? 1.0
                  : (settled / _widthSpan).clamp(0.0, 1.0);
              final distance = receding ? depth - 1 + settled : 0.0;
              final scale = math.max(0.0, 1 - _levelScaleStep * distance);
              final shadow = receding
                  ? math.max(_minShadow, 1 - distance * _levelShadowStep)
                  : step == null
                  ? 1.0
                  : settled;
              return Transform(
                transform: Matrix4.diagonal3Values(scale, scale, 1),
                alignment: Alignment.topRight,
                origin: Offset(0, pivot),
                child: PopupMenuCard(
                  key: cardKey,
                  grow: step == null ? 1 : unfold,
                  origin: step == null
                      ? null
                      : (
                          top: step.itemTop - level.top,
                          height: step.itemHeight,
                        ),
                  shadows: glass == null
                      ? _cardShadows(colorScheme, shadow)
                      : glassMenuShadows(colorScheme, shadow),
                  fill: fill,
                  dim: colorScheme.surface.withValues(
                    alpha: math.min(0.4, _levelFadeStep * distance),
                  ),
                  glass: step == null
                      ? glass
                      : glass?.scale(_glassSpan.transform(unfold)),
                  rim: step == null
                      ? rim
                      : rim?.scale(_glassSpan.transform(unfold)),
                  bare: _platter?.value ?? false,
                  child: ConstrainedBox(
                    constraints: BoxConstraints(
                      minWidth: lerpDouble(
                        level.fromWidth,
                        level.minWidth,
                        width,
                      )!,
                      maxWidth: lerpDouble(
                        level.fromWidth,
                        level.maxWidth,
                        width,
                      )!,
                      maxHeight: _maxHeightOf(context, level),
                    ),
                    child: child,
                  ),
                ),
              );
            },
            child: IgnorePointer(
              ignoring: receding,
              child: Material(
                type: MaterialType.transparency,
                child: Padding(
                  padding: const EdgeInsets.all(_cardInset),
                  child: _buildsLazily(level)
                      ? _buildLazyContent(context, level)
                      : SingleChildScrollView(
                          physics: const ClampingScrollPhysics(),
                          child: IntrinsicWidth(
                            child: _buildContent(
                              context,
                              level,
                              active: !receding,
                              covered: covered,
                            ),
                          ),
                        ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
