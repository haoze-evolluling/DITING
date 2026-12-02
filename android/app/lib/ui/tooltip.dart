// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:material_ui/material_ui.dart';

/// A short message over a widget, shown by hovering or long pressing it.
class CommonTooltip extends StatelessWidget {
  const CommonTooltip({
    super.key,
    required this.message,
    this.preferBelow = true,
    this.triggerMode = TooltipTriggerMode.longPress,
    this.excludeFromSemantics = false,
    required this.child,
  });

  final String message;
  final bool preferBelow;
  final TooltipTriggerMode triggerMode;
  final bool excludeFromSemantics;
  final Widget child;

  static const _verticalOffset = 24.0;

  @override
  Widget build(BuildContext context) {
    if (message.isEmpty) {
      return child;
    }
    return RawTooltip(
      semanticsTooltip: excludeFromSemantics ? null : message,
      tooltipBuilder: (context, animation) => FadeTransition(
        opacity: animation,
        child: _TooltipBox(message: message),
      ),
      triggerMode: triggerMode,
      positionDelegate: (position) => positionDependentBox(
        size: position.overlaySize,
        childSize: position.tooltipSize,
        target: position.target,
        verticalOffset: _verticalOffset,
        preferBelow: preferBelow,
      ),
      ignorePointer: true,
      child: child,
    );
  }
}

class _TooltipBox extends StatelessWidget {
  const _TooltipBox({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    final desktop = switch (defaultTargetPlatform) {
      TargetPlatform.macOS ||
      TargetPlatform.linux ||
      TargetPlatform.windows => true,
      TargetPlatform.android ||
      TargetPlatform.fuchsia ||
      TargetPlatform.iOS => false,
    };
    final dark = Theme.of(context).brightness == Brightness.dark;
    final style = (desktop ? AppTextRole.caption : AppTextRole.body)
        .of(context)
        .copyWith(color: dark ? Colors.black : Colors.white);
    return ConstrainedBox(
      constraints: BoxConstraints(minHeight: desktop ? 24 : 32),
      child: DefaultTextStyle(
        style: style,
        child: DecoratedBox(
          decoration: ShapeDecoration(
            shape: AppShape.all(4),
            color: dark ? const Color(0xE6FFFFFF) : const Color(0xE6616161),
          ),
          child: Padding(
            padding: EdgeInsets.symmetric(
              horizontal: desktop ? 8 : 16,
              vertical: 4,
            ),
            child: Center(
              widthFactor: 1,
              heightFactor: 1,
              child: Text(message, style: style),
            ),
          ),
        ),
      ),
    );
  }
}
