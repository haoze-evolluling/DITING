// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/list.dart';
import 'package:diting_android/ui/list_leading_space.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/models.dart';
import 'package:diting_android/ui/page_background.dart';
import 'package:diting_android/ui/press_surface.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

import 'fade_box.dart';

class Info {
  final String label;
  final IconData? glyph;

  const Info({required this.label, this.glyph});
}

class InfoHeader extends StatelessWidget {
  final Info info;
  final List<IconButtonData> actions;
  final EdgeInsets? padding;

  const InfoHeader({
    super.key,
    required this.info,
    this.padding,
    this.actions = const [],
  });

  /// Where a header set over a page's grouped lists starts: its glyph's ink
  /// on the lists' inner inset, as a row's leading glyph, and its end where
  /// a [ListHeader]'s does.
  EdgeInsetsGeometry _pagePaddingOf(BuildContext context, Widget? glyph) {
    final vertical = 8.mAp(context);
    return EdgeInsetsDirectional.fromSTEB(
      16 - listLeadingFitOf(glyph, context).ink,
      vertical,
      16,
      vertical,
    );
  }

  @override
  Widget build(BuildContext context) {
    final glyph = info.glyph == null
        ? null
        : ListLeadingIcon(
            info.glyph!,
            size: commonCardIconSize,
            color: context.colorScheme.onSurfaceVariant,
          );
    return HeaderWithActions(
      padding: padding ?? _pagePaddingOf(context, glyph),
      actions: actions,
      gap: 8,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Flexible(
            flex: 1,
            child: Row(
              mainAxisSize: MainAxisSize.max,
              children: [
                if (glyph != null) ...[
                  glyph,
                  const SizedBox(width: infoHeaderGlyphGap),
                ],
                Flexible(
                  flex: 1,
                  child: Text(
                    info.label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: AppTextRole.cardTitle.of(context),
                  ),
                ),
              ],
            ),
          ),
          if (actions.isEmpty) const SizedBox(width: 8),
        ],
      ),
    );
  }
}

const commonCardIconSize = 20.0;

class CommonCard extends StatelessWidget {
  const CommonCard({
    super.key,
    bool? isSelected,
    this.onPressed,
    this.radius,
    this.padding,
    this.minimum,
    this.tapTarget,
    this.enterAnimated = false,
    this.shape,
    this.isError = false,
    this.enterActionsOnRight = false,
    this.statesController,
    this.inert = false,
    this.fillsSelection = false,
    required this.child,
  }) : isSelected = isSelected ?? false;

  final bool inert;
  final bool enterAnimated;
  final bool enterActionsOnRight;

  final bool isSelected;
  final bool fillsSelection;
  final bool isError;
  final void Function()? onPressed;
  final Widget child;

  final EdgeInsets? padding;
  final BoxConstraints? minimum;
  final Size? tapTarget;
  final double? radius;
  final OutlinedBorder? shape;
  final WidgetStatesController? statesController;

  static const _minimumTapTarget = 48.0;

  static BoxConstraints _minimumOf(BuildContext context) => Theme.of(context)
      .visualDensity
      .effectiveConstraints(const BoxConstraints(minWidth: 64, minHeight: 40));

  static Size _tapTargetOf(BuildContext context) {
    final theme = Theme.of(context);
    if (theme.materialTapTargetSize != MaterialTapTargetSize.padded) {
      return Size.zero;
    }
    final adjustment = theme.visualDensity.baseSizeAdjustment;
    return Size(
      _minimumTapTarget + adjustment.dx,
      _minimumTapTarget + adjustment.dy,
    );
  }

  bool get _filled => isSelected && fillsSelection;

  Color _buildBackgroundColor(BuildContext context, SurfaceLevel level) {
    final colorScheme = context.colorScheme;
    if (isError) {
      return colorScheme.errorContainer;
    }
    if (_filled) {
      return colorScheme.primary;
    }
    final color = level.colorOf(colorScheme);
    final opacity = PageBackgroundScope.opacityOf(context);
    return opacity == null ? color : color.withValues(alpha: opacity);
  }

  ({Color text, Color icon}) _contentColorsOf(BuildContext context) {
    final colorScheme = context.colorScheme;
    if (onPressed == null && !inert) {
      final disabled = colorScheme.onSurface.withValues(alpha: 0.38);
      return (text: disabled, icon: disabled);
    }
    if (isError) {
      return (
        text: colorScheme.onErrorContainer,
        icon: colorScheme.onErrorContainer,
      );
    }
    if (_filled) {
      return (text: colorScheme.onPrimary, icon: colorScheme.onPrimary);
    }
    return (text: colorScheme.onSurfaceVariant, icon: colorScheme.primary);
  }

  Widget _buildButton(BuildContext context, SurfaceLevel level) {
    final colorScheme = context.colorScheme;
    final content = _contentColorsOf(context);
    final theme = Theme.of(context);
    final textStyle = (theme.textTheme.labelLarge ?? const TextStyle())
        .copyWith(color: content.text);
    final translucent =
        !isError && !_filled && PageBackgroundScope.isActiveOf(context);
    return Material(
      type: MaterialType.transparency,
      child: PressSurface(
        fill: _buildBackgroundColor(context, level),
        shape: shape ?? AppShape.all(radius ?? AppCorner.standard),
        side: translucent
            ? PageBackgroundScope.borderSideOf(colorScheme)
            : BorderSide.none,
        ringColor: isError ? colorScheme.error : null,
        padding: padding ?? EdgeInsets.zero,
        minimum: minimum ?? _minimumOf(context),
        tapTarget: tapTarget ?? _tapTargetOf(context),
        onPressed: inert ? null : onPressed,
        inert: inert,
        selected: isSelected,
        statesController: statesController,
        onKeyEvent: enterActionsOnRight ? _enterActionOnRight : null,
        clipsChild: true,
        child: DefaultTextStyle(
          style: textStyle,
          child: IconTheme.merge(
            data: IconThemeData(color: content.icon, size: commonCardIconSize),
            child: Semantics(
              selected: isSelected ? true : null,
              child: SurfaceScope(level: level, child: child),
            ),
          ),
        ),
      ),
    );
  }

  static KeyEventResult _enterActionOnRight(FocusNode _, KeyEvent event) {
    if (event is! KeyDownEvent ||
        event.logicalKey != LogicalKeyboardKey.arrowRight) {
      return KeyEventResult.ignored;
    }
    final focusNode = FocusManager.instance.primaryFocus;
    final context = focusNode?.context;
    if (focusNode == null || context == null) {
      return KeyEventResult.ignored;
    }
    final action = focusNode.descendants
        .where((node) => node.skipTraversal && node.canRequestFocus)
        .firstOrNull;
    if (action != null) {
      action.requestFocus();
      return KeyEventResult.handled;
    }
    if (focusNode.skipTraversal ||
        context.findAncestorWidgetOfExactType<IconButton>() != null) {
      return KeyEventResult.ignored;
    }
    return focusNode.nextFocus()
        ? KeyEventResult.handled
        : KeyEventResult.ignored;
  }

  @override
  Widget build(BuildContext context) {
    final card = _buildButton(context, context.raisedSurfaceLevel);
    return switch (enterAnimated) {
      true => FadeScaleEnterBox(child: card),
      false => card,
    };
  }
}
