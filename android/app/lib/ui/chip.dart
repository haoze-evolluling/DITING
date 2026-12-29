// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/button.dart';
import 'package:diting_android/ui/card.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/measure.dart';
import 'package:diting_android/ui/press_surface.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/rendering.dart';

class CommonChip extends StatelessWidget {
  final String label;
  final VoidCallback? onDeleted;

  const CommonChip({super.key, required this.label, this.onDeleted});

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final deletable = onDeleted != null;
    return SizedBox(
      height: TonalButtonSize.section.button,
      child: CommonCard(
        shape: AppShape.standard,
        inert: !deletable,
        padding: EdgeInsets.only(left: 16, right: deletable ? 12 : 16),
        onPressed: onDeleted,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          spacing: 6,
          children: [
            Flexible(
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTextRole.bodyStrong
                    .of(context)
                    .copyWith(color: colorScheme.onSurface),
              ),
            ),
            if (deletable)
              Icon(
                TablerIcons.x,
                size: 16,
                color: colorScheme.onSurfaceVariant,
              ),
          ],
        ),
      ),
    );
  }
}

class TonalChip extends StatelessWidget {
  final String label;
  final Color color;
  final Color foregroundColor;
  final VoidCallback? onPressed;

  const TonalChip({
    super.key,
    required this.label,
    required this.color,
    required this.foregroundColor,
    this.onPressed,
  });

  static const _padding = EdgeInsets.symmetric(horizontal: 6, vertical: 1);

  static double widthOf(BuildContext context, String label) =>
      chipLabelWidth(context, label) + _padding.horizontal;

  @override
  Widget build(BuildContext context) {
    final style = AppTextRole.badge
        .of(context)
        .copyWith(color: foregroundColor);
    final content = Padding(
      padding: _padding,
      child: _CapCentered(
        capSize: style.fontSize!,
        child: Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: style,
        ),
      ),
    );
    if (onPressed == null) {
      return DecoratedBox(
        decoration: ShapeDecoration(color: color, shape: AppShape.standard),
        child: content,
      );
    }
    return PressSurface(
      fill: color,
      shape: AppShape.standard,
      inkColor: foregroundColor,
      childFills: true,
      onPressed: onPressed,
      child: content,
    );
  }
}

class _CapCentered extends SingleChildRenderObjectWidget {
  static const _capHeightPerEm = 0.7;

  final double capSize;

  const _CapCentered({required this.capSize, required super.child});

  double _capHeight(BuildContext context) =>
      MediaQuery.textScalerOf(context).scale(capSize) * _capHeightPerEm;

  @override
  _RenderCapCentered createRenderObject(BuildContext context) =>
      _RenderCapCentered(_capHeight(context));

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderCapCentered renderObject,
  ) {
    renderObject.capHeight = _capHeight(context);
  }
}

class _RenderCapCentered extends RenderShiftedBox {
  _RenderCapCentered(this._capHeight) : super(null);

  double _capHeight;

  set capHeight(double value) {
    if (_capHeight == value) {
      return;
    }
    _capHeight = value;
    markNeedsLayout();
  }

  double _shift(Size size, double alphabeticBaseline) =>
      (size.height + _capHeight) / 2 - alphabeticBaseline;

  @override
  Size computeDryLayout(covariant BoxConstraints constraints) =>
      child?.getDryLayout(constraints) ?? constraints.smallest;

  @override
  double? computeDryBaseline(
    covariant BoxConstraints constraints,
    TextBaseline baseline,
  ) {
    final child = this.child;
    if (child == null) {
      return null;
    }
    final alphabetic = child.getDryBaseline(
      constraints,
      TextBaseline.alphabetic,
    );
    final result = child.getDryBaseline(constraints, baseline);
    if (alphabetic == null || result == null) {
      return null;
    }
    return result + _shift(child.getDryLayout(constraints), alphabetic);
  }

  @override
  void performLayout() {
    final child = this.child;
    if (child == null) {
      size = constraints.smallest;
      return;
    }
    child.layout(constraints, parentUsesSize: true);
    size = child.size;
    final baseline = child.getDistanceToBaseline(TextBaseline.alphabetic)!;
    (child.parentData! as BoxParentData).offset = Offset(
      0,
      _shift(size, baseline),
    );
  }
}

double chipLabelWidth(BuildContext context, String label) =>
    MeasureScope.of(context)
        .computeTextSize(Text(label, style: AppTextRole.badge.of(context)))
        .width;

class MetaChip extends StatelessWidget {
  final String label;
  final double opacity;

  const MetaChip({super.key, required this.label, this.opacity = 1});

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final dim = opacity.clamp(0.0, 1.0).toDouble();
    final background = context.raisedSurfaceLevel.colorOf(colorScheme);
    final foreground = colorScheme.onSurfaceVariant;
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: dim >= 1
            ? background
            : background.withValues(alpha: background.a * dim),
        shape: AppShape.standard,
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
        child: Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: AppTextRole.badge
              .of(context)
              .copyWith(
                color: dim >= 1
                    ? foreground
                    : foreground.withValues(alpha: foreground.a * dim),
              ),
        ),
      ),
    );
  }
}
