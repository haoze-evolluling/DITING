// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/text_loupe.dart';
import 'package:diting_android/ui/text_selection_controls.dart';
import 'package:diting_android/ui/text_selection_menu.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:flutter/gestures.dart' show DragStartBehavior;
import 'package:flutter/services.dart'
    show MaxLengthEnforcement, TextInputFormatter;
import 'package:material_ui/material_ui.dart';

/// An input field that selects with the app's own handles, loupe and menu.
///
/// Set [sensitive] for passwords, URLs and keys: it turns off autocorrect,
/// smart punctuation and the keyboard's personalized learning. Suggestions are
/// only disabled for obscured fields, because Android treats a visible field
/// with suggestions disabled as a password input.
class AppTextField extends StatelessWidget {
  const AppTextField({
    super.key,
    this.controller,
    this.focusNode,
    this.decoration = const InputDecoration(),
    this.keyboardType,
    this.textInputAction,
    this.textCapitalization = TextCapitalization.none,
    this.style,
    this.strutStyle,
    this.textAlign = TextAlign.start,
    this.textAlignVertical,
    this.autofocus = false,
    this.readOnly = false,
    this.obscureText = false,
    this.obscuringCharacter = '•',
    this.maxLines = 1,
    this.minLines,
    this.expands = false,
    this.maxLength,
    this.maxLengthEnforcement,
    this.onChanged,
    this.onSubmitted,
    this.onEditingComplete,
    this.onTap,
    this.onTapOutside,
    this.inputFormatters,
    this.enabled,
    this.autocorrect = true,
    this.enableSuggestions = true,
    this.enableIMEPersonalizedLearning = true,
    this.smartDashesType,
    this.smartQuotesType,
    this.sensitive = false,
    this.cursorWidth = 2.0,
    this.cursorHeight,
    this.cursorRadius,
    this.cursorColor,
    this.scrollPadding = const EdgeInsets.all(20.0),
    this.scrollController,
    this.scrollPhysics,
    this.textDirection,
    this.dragStartBehavior = DragStartBehavior.start,
    this.mouseCursor,
    this.showCursor,
    this.enableInteractiveSelection,
    this.contextMenuBuilder,
    this.magnifierConfiguration,
    this.selectionControls,
  });

  final TextEditingController? controller;
  final FocusNode? focusNode;
  final InputDecoration decoration;
  final TextInputType? keyboardType;
  final TextInputAction? textInputAction;
  final TextCapitalization textCapitalization;
  final TextStyle? style;
  final StrutStyle? strutStyle;
  final TextAlign textAlign;
  final TextAlignVertical? textAlignVertical;
  final bool autofocus;
  final bool readOnly;
  final bool obscureText;
  final String obscuringCharacter;
  final int? maxLines;
  final int? minLines;
  final bool expands;
  final int? maxLength;
  final MaxLengthEnforcement? maxLengthEnforcement;
  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onSubmitted;
  final VoidCallback? onEditingComplete;
  final GestureTapCallback? onTap;
  final TapRegionCallback? onTapOutside;
  final List<TextInputFormatter>? inputFormatters;
  final bool? enabled;
  final bool autocorrect;
  final bool enableSuggestions;
  final bool enableIMEPersonalizedLearning;
  final SmartDashesType? smartDashesType;
  final SmartQuotesType? smartQuotesType;
  final bool sensitive;
  final double cursorWidth;
  final double? cursorHeight;
  final Radius? cursorRadius;
  final Color? cursorColor;
  final EdgeInsets scrollPadding;
  final ScrollController? scrollController;
  final ScrollPhysics? scrollPhysics;
  final TextDirection? textDirection;
  final DragStartBehavior dragStartBehavior;
  final MouseCursor? mouseCursor;
  final bool? showCursor;
  final bool? enableInteractiveSelection;
  final EditableTextContextMenuBuilder? contextMenuBuilder;
  final TextMagnifierConfiguration? magnifierConfiguration;
  final TextSelectionControls? selectionControls;

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: controller,
      focusNode: focusNode,
      decoration: decoration,
      keyboardType: keyboardType,
      textInputAction: textInputAction,
      textCapitalization: textCapitalization,
      style: style,
      strutStyle: strutStyle,
      textAlign: textAlign,
      textAlignVertical: textAlignVertical,
      autofocus: autofocus,
      readOnly: readOnly,
      obscureText: obscureText,
      obscuringCharacter: obscuringCharacter,
      maxLines: maxLines,
      minLines: minLines,
      expands: expands,
      maxLength: maxLength,
      maxLengthEnforcement: maxLengthEnforcement,
      onChanged: onChanged,
      onSubmitted: onSubmitted,
      onEditingComplete: onEditingComplete,
      onTap: onTap,
      onTapOutside: onTapOutside,
      inputFormatters: inputFormatters,
      enabled: enabled,
      autocorrect: sensitive ? false : autocorrect,
      enableSuggestions: sensitive && obscureText ? false : enableSuggestions,
      enableIMEPersonalizedLearning: sensitive
          ? false
          : enableIMEPersonalizedLearning,
      smartDashesType: sensitive ? SmartDashesType.disabled : smartDashesType,
      smartQuotesType: sensitive ? SmartQuotesType.disabled : smartQuotesType,
      cursorWidth: cursorWidth,
      cursorHeight: cursorHeight,
      cursorRadius: cursorRadius,
      cursorColor: cursorColor,
      scrollPadding: scrollPadding,
      scrollController: scrollController,
      scrollPhysics: scrollPhysics,
      textDirection: textDirection,
      dragStartBehavior: dragStartBehavior,
      mouseCursor: mouseCursor,
      showCursor: showCursor,
      enableInteractiveSelection: enableInteractiveSelection,
      contextMenuBuilder: contextMenuBuilder ?? TextSelectionMenu.editableText,
      magnifierConfiguration: magnifierConfiguration ?? textLoupeConfiguration,
      selectionControls:
          selectionControls ?? textSelectionControlsFor(defaultTargetPlatform),
    );
  }
}

/// A validated input field that selects with the app's own handles, loupe and
/// menu. See [AppTextField.sensitive] for password, URL and key fields.
class AppTextFormField extends StatelessWidget {
  const AppTextFormField({
    super.key,
    this.controller,
    this.initialValue,
    this.focusNode,
    this.decoration = const InputDecoration(),
    this.keyboardType,
    this.textInputAction,
    this.textCapitalization = TextCapitalization.none,
    this.style,
    this.strutStyle,
    this.textAlign = TextAlign.start,
    this.textAlignVertical,
    this.autofocus = false,
    this.readOnly = false,
    this.obscureText = false,
    this.obscuringCharacter = '•',
    this.maxLines = 1,
    this.minLines,
    this.expands = false,
    this.maxLength,
    this.maxLengthEnforcement,
    this.onChanged,
    this.onFieldSubmitted,
    this.onEditingComplete,
    this.onTap,
    this.onTapOutside,
    this.inputFormatters,
    this.enabled,
    this.autocorrect = true,
    this.enableSuggestions = true,
    this.enableIMEPersonalizedLearning = true,
    this.smartDashesType,
    this.smartQuotesType,
    this.sensitive = false,
    this.validator,
    this.autovalidateMode,
    this.forceErrorText,
    this.cursorWidth = 2.0,
    this.cursorHeight,
    this.cursorRadius,
    this.cursorColor,
    this.scrollPadding = const EdgeInsets.all(20.0),
    this.scrollController,
    this.scrollPhysics,
    this.textDirection,
    this.dragStartBehavior = DragStartBehavior.start,
    this.mouseCursor,
    this.showCursor,
    this.enableInteractiveSelection,
    this.contextMenuBuilder,
    this.magnifierConfiguration,
    this.selectionControls,
    this.restorationId,
  }) : assert(controller == null || initialValue == null);

  final TextEditingController? controller;
  final String? initialValue;
  final FocusNode? focusNode;
  final InputDecoration decoration;
  final TextInputType? keyboardType;
  final TextInputAction? textInputAction;
  final TextCapitalization textCapitalization;
  final TextStyle? style;
  final StrutStyle? strutStyle;
  final TextAlign textAlign;
  final TextAlignVertical? textAlignVertical;
  final bool autofocus;
  final bool readOnly;
  final bool obscureText;
  final String obscuringCharacter;
  final int? maxLines;
  final int? minLines;
  final bool expands;
  final int? maxLength;
  final MaxLengthEnforcement? maxLengthEnforcement;
  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onFieldSubmitted;
  final VoidCallback? onEditingComplete;
  final GestureTapCallback? onTap;
  final TapRegionCallback? onTapOutside;
  final List<TextInputFormatter>? inputFormatters;
  final bool? enabled;
  final bool autocorrect;
  final bool enableSuggestions;
  final bool enableIMEPersonalizedLearning;
  final SmartDashesType? smartDashesType;
  final SmartQuotesType? smartQuotesType;
  final bool sensitive;
  final FormFieldValidator<String>? validator;
  final AutovalidateMode? autovalidateMode;
  final String? forceErrorText;
  final double cursorWidth;
  final double? cursorHeight;
  final Radius? cursorRadius;
  final Color? cursorColor;
  final EdgeInsets scrollPadding;
  final ScrollController? scrollController;
  final ScrollPhysics? scrollPhysics;
  final TextDirection? textDirection;
  final DragStartBehavior dragStartBehavior;
  final MouseCursor? mouseCursor;
  final bool? showCursor;
  final bool? enableInteractiveSelection;
  final EditableTextContextMenuBuilder? contextMenuBuilder;
  final TextMagnifierConfiguration? magnifierConfiguration;
  final TextSelectionControls? selectionControls;
  final String? restorationId;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      initialValue: initialValue,
      focusNode: focusNode,
      decoration: decoration,
      keyboardType: keyboardType,
      textInputAction: textInputAction,
      textCapitalization: textCapitalization,
      style: style,
      strutStyle: strutStyle,
      textAlign: textAlign,
      textAlignVertical: textAlignVertical,
      autofocus: autofocus,
      readOnly: readOnly,
      obscureText: obscureText,
      obscuringCharacter: obscuringCharacter,
      maxLines: maxLines,
      minLines: minLines,
      expands: expands,
      maxLength: maxLength,
      maxLengthEnforcement: maxLengthEnforcement,
      onChanged: onChanged,
      onFieldSubmitted: onFieldSubmitted,
      onEditingComplete: onEditingComplete,
      onTap: onTap,
      onTapOutside: onTapOutside,
      inputFormatters: inputFormatters,
      enabled: enabled,
      autocorrect: sensitive ? false : autocorrect,
      enableSuggestions: sensitive && obscureText ? false : enableSuggestions,
      enableIMEPersonalizedLearning: sensitive
          ? false
          : enableIMEPersonalizedLearning,
      smartDashesType: sensitive ? SmartDashesType.disabled : smartDashesType,
      smartQuotesType: sensitive ? SmartQuotesType.disabled : smartQuotesType,
      validator: validator,
      autovalidateMode: autovalidateMode,
      forceErrorText: forceErrorText,
      cursorWidth: cursorWidth,
      cursorHeight: cursorHeight,
      cursorRadius: cursorRadius,
      cursorColor: cursorColor,
      scrollPadding: scrollPadding,
      scrollController: scrollController,
      scrollPhysics: scrollPhysics,
      textDirection: textDirection,
      dragStartBehavior: dragStartBehavior,
      mouseCursor: mouseCursor,
      showCursor: showCursor,
      enableInteractiveSelection: enableInteractiveSelection,
      contextMenuBuilder: contextMenuBuilder ?? TextSelectionMenu.editableText,
      magnifierConfiguration: magnifierConfiguration ?? textLoupeConfiguration,
      selectionControls:
          selectionControls ?? textSelectionControlsFor(defaultTargetPlatform),
      restorationId: restorationId,
    );
  }
}
