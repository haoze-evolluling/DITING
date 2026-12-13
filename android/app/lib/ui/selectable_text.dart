// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/text_loupe.dart';
import 'package:diting_android/ui/text_selection_controls.dart';
import 'package:diting_android/ui/text_selection_menu.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:flutter/rendering.dart' show SelectedContent;
import 'package:material_ui/material_ui.dart';

/// Read-only text that selects with the app's own handles, loupe and menu.
class AppSelectableText extends StatelessWidget {
  const AppSelectableText(
    String this.data, {
    super.key,
    this.style,
    this.textAlign = TextAlign.start,
    this.maxLines,
    this.minLines,
    this.selectionColor,
    this.contextMenuBuilder,
  }) : textSpan = null;

  const AppSelectableText.rich(
    TextSpan this.textSpan, {
    super.key,
    this.style,
    this.textAlign = TextAlign.start,
    this.maxLines,
    this.minLines,
    this.selectionColor,
    this.contextMenuBuilder,
  }) : data = null;

  final String? data;
  final TextSpan? textSpan;
  final TextStyle? style;
  final TextAlign textAlign;
  final int? maxLines;
  final int? minLines;
  final Color? selectionColor;
  final EditableTextContextMenuBuilder? contextMenuBuilder;

  @override
  Widget build(BuildContext context) {
    final controls = textSelectionControlsFor(defaultTargetPlatform);
    final menu = contextMenuBuilder ?? TextSelectionMenu.editableText;
    final color = selectionColor ?? textSelectionColorOf(context.colorScheme);
    return switch (textSpan) {
      final span? => SelectableText.rich(
        span,
        style: style,
        textAlign: textAlign,
        maxLines: maxLines,
        minLines: minLines,
        selectionColor: color,
        selectionControls: controls,
        magnifierConfiguration: textLoupeConfiguration,
        contextMenuBuilder: menu,
      ),
      null => SelectableText(
        data ?? '',
        style: style,
        textAlign: textAlign,
        maxLines: maxLines,
        minLines: minLines,
        selectionColor: color,
        selectionControls: controls,
        magnifierConfiguration: textLoupeConfiguration,
        contextMenuBuilder: menu,
      ),
    };
  }
}

/// Lets the [Text]s under it be selected together, on the app's own terms.
class AppSelectionArea extends StatelessWidget {
  const AppSelectionArea({
    super.key,
    this.focusNode,
    this.contextMenuBuilder,
    this.onSelectionChanged,
    required this.child,
  });

  final FocusNode? focusNode;
  final SelectableRegionContextMenuBuilder? contextMenuBuilder;
  final ValueChanged<SelectedContent?>? onSelectionChanged;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return DefaultSelectionStyle(
      selectionColor: textSelectionColorOf(context.colorScheme),
      child: SelectionArea(
        focusNode: focusNode,
        selectionControls: textSelectionControlsFor(defaultTargetPlatform),
        magnifierConfiguration: textLoupeConfiguration,
        contextMenuBuilder:
            contextMenuBuilder ?? TextSelectionMenu.selectableRegion,
        onSelectionChanged: onSelectionChanged,
        child: child,
      ),
    );
  }
}
