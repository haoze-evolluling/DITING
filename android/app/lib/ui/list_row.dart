// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:diting_android/ui/list_leading_space.dart';
import 'package:diting_android/ui/list_leading_style.dart';
import 'package:diting_android/ui/list_text.dart';
import 'package:diting_android/ui/measure.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';

enum ListRowAlignment { center, top }

class ListRow extends StatelessWidget {
  const ListRow({
    super.key,
    this.leading,
    this.useItemIcon = false,
    required this.title,
    this.subtitle,
    this.trailing,
    this.padding = const EdgeInsets.symmetric(horizontal: 16),
    this.horizontalTitleGap,
    this.minVerticalPadding,
    this.minHeight,
    this.alignment = ListRowAlignment.center,
    this.leadingIgnoresPointer = false,
  });

  final Widget? leading;
  final bool useItemIcon;

  /// For a leading that a row's own press must not give way to.
  final bool leadingIgnoresPointer;
  final Widget title;
  final Widget? subtitle;

  final Widget? trailing;
  final EdgeInsetsGeometry padding;

  /// Between the title and the trailing; the leading declares its own gap to
  /// the title through [ListLeadingSpace].
  final double? horizontalTitleGap;
  final double? minVerticalPadding;
  final double? minHeight;
  final ListRowAlignment alignment;

  static const _defaultTitleGap = 16.0;

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;
    final iconColor = colorScheme.onSurfaceVariant;
    final iconTheme =
        context.dependOnInheritedWidgetOfExactType<IconTheme>()?.data ??
        const IconThemeData.fallback();
    return IconTheme(
      data: iconTheme.merge(IconThemeData(color: iconColor)),
      child: useItemIcon ? Builder(builder: _content) : _content(context),
    );
  }

  Widget _content(BuildContext context) {
    final textDirection = Directionality.of(context);
    final safe = MediaQuery.paddingOf(context);
    final inset = padding.resolve(textDirection);
    final titleStyle = context.listRowTitleStyle;
    final subtitleStyle = context.listRowSubtitleStyle;
    final sideStyle = AppTextRole.badge.of(context);
    final style =
        ListLeadingStyle.maybeOf(context) ??
        const ListLeadingStyle(child: SizedBox.shrink());
    final leading = style.apply(
      this.leading,
      itemContext: useItemIcon ? context : null,
    );
    final leadingFit = listLeadingFitOf(leading, context);
    final subtitle = this.subtitle;
    final trailing = this.trailing;
    return _ListRowLayout(
      padding: EdgeInsets.fromLTRB(
        math.max(safe.left, inset.left),
        math.max(0, inset.top),
        math.max(safe.right, inset.right),
        math.max(0, inset.bottom),
      ),
      textDirection: textDirection,
      horizontalTitleGap: horizontalTitleGap ?? _defaultTitleGap,
      minVerticalPadding:
          minVerticalPadding ??
          (subtitle == null
              ? listRowVerticalPadding
              : listTwoLineRowVerticalPadding),
      minHeight: minHeight ?? context.listRowHeight,
      alignment: alignment,
      leadingInk: leadingFit.ink,
      leadingTitleGap: leadingFit.titleGap,
      leading: leading == null
          ? null
          : DefaultTextStyle(
              style: sideStyle,
              child: IgnorePointer(
                ignoring: leadingIgnoresPointer,
                child: leading,
              ),
            ),
      title: DefaultTextStyle(style: titleStyle, child: title),
      subtitle: subtitle == null
          ? null
          : DefaultTextStyle(style: subtitleStyle, child: subtitle),
      trailing: trailing == null
          ? null
          : DefaultTextStyle(
              style: sideStyle,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              child: trailing,
            ),
    );
  }
}

enum _Slot { leading, title, subtitle, trailing }

class _ListRowLayout
    extends SlottedMultiChildRenderObjectWidget<_Slot, RenderBox> {
  const _ListRowLayout({
    required this.padding,
    required this.textDirection,
    required this.horizontalTitleGap,
    required this.minVerticalPadding,
    required this.minHeight,
    required this.alignment,
    required this.leadingInk,
    required this.leadingTitleGap,
    this.leading,
    required this.title,
    this.subtitle,
    this.trailing,
  });

  final EdgeInsets padding;
  final TextDirection textDirection;
  final double horizontalTitleGap;
  final double minVerticalPadding;
  final double minHeight;
  final ListRowAlignment alignment;
  final double leadingInk;
  final double leadingTitleGap;
  final Widget? leading;
  final Widget title;
  final Widget? subtitle;
  final Widget? trailing;

  @override
  Iterable<_Slot> get slots => _Slot.values;

  @override
  Widget? childForSlot(_Slot slot) => switch (slot) {
    _Slot.leading => leading,
    _Slot.title => title,
    _Slot.subtitle => subtitle,
    _Slot.trailing => trailing,
  };

  @override
  _RenderListRow createRenderObject(BuildContext context) => _RenderListRow(
    padding: padding,
    textDirection: textDirection,
    horizontalTitleGap: horizontalTitleGap,
    minVerticalPadding: minVerticalPadding,
    minHeight: minHeight,
    alignment: alignment,
    leadingInk: leadingInk,
    leadingTitleGap: leadingTitleGap,
  );

  @override
  void updateRenderObject(BuildContext context, _RenderListRow renderObject) {
    renderObject
      ..padding = padding
      ..textDirection = textDirection
      ..horizontalTitleGap = horizontalTitleGap
      ..minVerticalPadding = minVerticalPadding
      ..minHeight = minHeight
      ..alignment = alignment
      ..leadingInk = leadingInk
      ..leadingTitleGap = leadingTitleGap;
  }
}

typedef _Sizes = ({double titleY, BoxConstraints text, Size size});

class _RenderListRow extends RenderBox
    with SlottedContainerRenderObjectMixin<_Slot, RenderBox> {
  _RenderListRow({
    required EdgeInsets padding,
    required TextDirection textDirection,
    required double horizontalTitleGap,
    required double minVerticalPadding,
    required double minHeight,
    required ListRowAlignment alignment,
    required double leadingInk,
    required double leadingTitleGap,
  }) : _padding = padding,
       _textDirection = textDirection,
       _horizontalTitleGap = horizontalTitleGap,
       _minVerticalPadding = minVerticalPadding,
       _minHeight = minHeight,
       _alignment = alignment,
       _leadingInk = leadingInk,
       _leadingTitleGap = leadingTitleGap;

  static const _minTrailingWidth = 32.0;
  static const _maxSideHeight = 56.0;

  static const _minTitleWidth = 48.0;

  RenderBox? get _leading => childForSlot(_Slot.leading);
  RenderBox get _title => childForSlot(_Slot.title)!;
  RenderBox? get _subtitle => childForSlot(_Slot.subtitle);
  RenderBox? get _trailing => childForSlot(_Slot.trailing);

  @override
  Iterable<RenderBox> get children => [
    ?_leading,
    ?childForSlot(_Slot.title),
    ?_subtitle,
    ?_trailing,
  ];

  EdgeInsets _padding;

  set padding(EdgeInsets value) {
    if (_padding == value) {
      return;
    }
    _padding = value;
    markNeedsLayout();
  }

  TextDirection _textDirection;

  set textDirection(TextDirection value) {
    if (_textDirection == value) {
      return;
    }
    _textDirection = value;
    markNeedsLayout();
  }

  double _horizontalTitleGap;

  set horizontalTitleGap(double value) {
    if (_horizontalTitleGap == value) {
      return;
    }
    _horizontalTitleGap = value;
    markNeedsLayout();
  }

  double _minVerticalPadding;

  set minVerticalPadding(double value) {
    if (_minVerticalPadding == value) {
      return;
    }
    _minVerticalPadding = value;
    markNeedsLayout();
  }

  double _minHeight;

  set minHeight(double value) {
    if (_minHeight == value) {
      return;
    }
    _minHeight = value;
    markNeedsLayout();
  }

  ListRowAlignment _alignment;

  set alignment(ListRowAlignment value) {
    if (_alignment == value) {
      return;
    }
    _alignment = value;
    markNeedsLayout();
  }

  double _leadingInk;

  set leadingInk(double value) {
    if (_leadingInk == value) {
      return;
    }
    _leadingInk = value;
    markNeedsLayout();
  }

  double _leadingTitleGap;

  set leadingTitleGap(double value) {
    if (_leadingTitleGap == value) {
      return;
    }
    _leadingTitleGap = value;
    markNeedsLayout();
  }

  Rect _content = Rect.zero;

  double _height(double titleHeight, double? subtitleHeight) => listRowExtent(
    titleHeight: titleHeight,
    subtitleHeight: subtitleHeight,
    minHeight: _minHeight,
    verticalPadding: _minVerticalPadding,
  );

  bool get _solidLeading =>
      _leadingInk == 0 && _leadingTitleGap == listLeadingTitleGap;

  double _titleStartFor(double leadingWidth) => _solidLeading
      ? math.max(listLeadingSlotWidth, leadingWidth) + _horizontalTitleGap
      : leadingWidth - 2 * _leadingInk + _leadingTitleGap;

  double _leadingX(double leadingWidth, double width, bool ltr) {
    if (_solidLeading) {
      final inset =
          (math.max(listLeadingSlotWidth, leadingWidth) - leadingWidth) / 2;
      return ltr ? inset : width - leadingWidth - inset;
    }
    return ltr ? -_leadingInk : width - leadingWidth + _leadingInk;
  }

  double _sideExtent(double? height) => switch ((height, _alignment)) {
    (null, _) => 0,
    (final height?, ListRowAlignment.center) => height,
    (final height?, ListRowAlignment.top) => height + 2 * _minVerticalPadding,
  };

  double _rowHeight(
    double titleHeight,
    double? subtitleHeight,
    double? leadingHeight,
    double? trailingHeight,
  ) => math.max(
    _height(titleHeight, subtitleHeight),
    math.max(_sideExtent(leadingHeight), _sideExtent(trailingHeight)),
  );

  double _sideY(double height, double rowHeight) => switch (_alignment) {
    ListRowAlignment.center => (rowHeight - height) / 2,
    ListRowAlignment.top => _minVerticalPadding,
  };

  double _intrinsicWidth(
    double height,
    double Function(RenderBox box, double height) measure,
  ) {
    final inner = math.max(0.0, height - _padding.vertical);
    final leading = _leading;
    final subtitle = _subtitle;
    final trailing = _trailing;
    final leadingWidth = leading == null
        ? 0.0
        : _titleStartFor(measure(leading, inner));
    return leadingWidth +
        math.max(
          measure(_title, inner),
          subtitle == null ? 0.0 : measure(subtitle, inner),
        ) +
        (trailing == null ? 0.0 : trailing.getMaxIntrinsicWidth(inner)) +
        _padding.horizontal;
  }

  @override
  double computeMinIntrinsicWidth(double height) => _intrinsicWidth(
    height,
    (box, height) => box.getMinIntrinsicWidth(height),
  );

  @override
  double computeMaxIntrinsicWidth(double height) => _intrinsicWidth(
    height,
    (box, height) => box.getMaxIntrinsicWidth(height),
  );

  @override
  double computeMinIntrinsicHeight(double width) => _computeSizes(
    ChildLayoutHelper.dryLayoutChild,
    BoxConstraints(maxWidth: width),
  ).size.height;

  @override
  double computeMaxIntrinsicHeight(double width) =>
      computeMinIntrinsicHeight(width);

  @override
  double? computeDistanceToActualBaseline(TextBaseline baseline) {
    final parentData = _title.parentData! as BoxParentData;
    return (BaselineOffset(_title.getDistanceToActualBaseline(baseline)) +
            parentData.offset.dy)
        .offset;
  }

  Size _layoutTrailing(
    RenderBox trailing,
    ChildLayouter layoutChild,
    BoxConstraints sideConstraints,
    double available,
  ) {
    final maxTrailing = math.max(0.0, available - _minTitleWidth);
    return layoutChild(
      trailing,
      sideConstraints.copyWith(maxWidth: maxTrailing),
    );
  }

  _Sizes _computeSizes(
    ChildLayouter layoutChild,
    BoxConstraints constraints, {
    void Function(RenderBox child, Offset offset)? position,
  }) {
    final loose = constraints.deflate(_padding).loosen();
    final width = loose.maxWidth;
    final sideConstraints = loose.enforce(
      const BoxConstraints(maxHeight: _maxSideHeight),
    );
    final leading = _leading;
    final subtitle = _subtitle;
    final trailing = _trailing;
    final leadingSize = leading == null
        ? null
        : layoutChild(leading, sideConstraints);
    final titleStart = leadingSize == null
        ? 0.0
        : _titleStartFor(leadingSize.width);
    final trailingSize = trailing == null
        ? null
        : _layoutTrailing(
            trailing,
            layoutChild,
            sideConstraints,
            width - titleStart,
          );
    final trailingWidth = trailingSize == null
        ? 0.0
        : math.max(trailingSize.width + _horizontalTitleGap, _minTrailingWidth);
    final text = loose.tighten(width: width - titleStart - trailingWidth);
    final titleHeight = layoutChild(_title, text).height;
    final ltr = _textDirection == TextDirection.ltr;
    final textX = ltr ? titleStart : trailingWidth;
    final subtitleHeight = subtitle == null
        ? null
        : layoutChild(subtitle, text).height;
    final height = constraints
        .deflate(_padding)
        .constrainHeight(
          _rowHeight(
            titleHeight,
            subtitleHeight,
            leadingSize?.height,
            trailingSize?.height,
          ),
        );
    final blockHeight = subtitleHeight == null
        ? titleHeight
        : titleHeight + subtitleHeight;
    final titleY = (height - blockHeight) / 2;
    if (subtitle != null) {
      position?.call(subtitle, Offset(textX, titleY + titleHeight));
    }
    if (position != null) {
      position(_title, Offset(textX, titleY));
      if (leading != null && leadingSize != null) {
        position(
          leading,
          Offset(
            _leadingX(leadingSize.width, width, ltr),
            _sideY(leadingSize.height, height),
          ),
        );
      }
      if (trailing != null && trailingSize != null) {
        position(
          trailing,
          Offset(
            ltr ? width - trailingSize.width : 0,
            _sideY(trailingSize.height, height),
          ),
        );
      }
    }
    final inner = constraints.deflate(_padding).constrain(Size(width, height));
    return (
      titleY: titleY,
      text: text,
      size: constraints.constrain(
        Size(
          inner.width + _padding.horizontal,
          inner.height + _padding.vertical,
        ),
      ),
    );
  }

  @override
  double? computeDryBaseline(
    covariant BoxConstraints constraints,
    TextBaseline baseline,
  ) {
    final sizes = _computeSizes(ChildLayoutHelper.dryLayoutChild, constraints);
    return (BaselineOffset(_title.getDryBaseline(sizes.text, baseline)) +
            sizes.titleY +
            _padding.top)
        .offset;
  }

  @override
  Size computeDryLayout(covariant BoxConstraints constraints) =>
      _computeSizes(ChildLayoutHelper.dryLayoutChild, constraints).size;

  @override
  void performLayout() {
    final origin = Offset(_padding.left, _padding.top);
    size = _computeSizes(
      ChildLayoutHelper.layoutChild,
      constraints,
      position: (child, offset) =>
          (child.parentData! as BoxParentData).offset = origin + offset,
    ).size;
    _content = _padding.deflateRect(Offset.zero & size);
  }

  @override
  void paint(PaintingContext context, Offset offset) {
    for (final child in children) {
      context.paintChild(
        child,
        offset + (child.parentData! as BoxParentData).offset,
      );
    }
  }

  @override
  bool hitTestSelf(Offset position) => _content.contains(position);

  @override
  bool hitTestChildren(BoxHitTestResult result, {required Offset position}) {
    for (final child in children) {
      final parentData = child.parentData! as BoxParentData;
      final hit = result.addWithPaintOffset(
        offset: parentData.offset,
        position: position,
        hitTest: (result, transformed) =>
            child.hitTest(result, position: transformed),
      );
      if (hit) {
        return true;
      }
    }
    return false;
  }
}
