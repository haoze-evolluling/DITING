// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:collection/collection.dart';
import 'package:diting_android/ui/support/input_limits.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/dialog.dart';
import 'package:diting_android/ui/divider.dart';
import 'package:diting_android/ui/focus.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/input.dart';
import 'package:diting_android/ui/list_row.dart';
import 'package:diting_android/ui/list_text.dart';
import 'package:diting_android/ui/loading.dart';
import 'package:diting_android/ui/measure.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/models.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

import 'card.dart';
import 'liquid_glass.dart';
import 'open_container.dart';
import 'page_background.dart';
import 'paged_sheet.dart';
import 'popup.dart';
import 'press_surface.dart';
import 'prism_list.dart';
import 'section_note.dart';
import 'sheet.dart';
import 'sortable.dart';
import 'surface.dart';
import 'switch.dart';

part 'list_row_separator.dart';
part 'list_selected.dart';
part 'list_grouped_card.dart';
part 'list_item.dart';
part 'list_sections.dart';

sealed class _ListItemAction {
  const _ListItemAction();
}

final class _DefaultAction extends _ListItemAction {
  const _DefaultAction();
}

final class _ToggleAction extends _ListItemAction {
  final bool value;
  final ValueChanged<bool>? onChanged;

  const _ToggleAction({required this.value, this.onChanged});
}

final class _CheckboxAction extends _ListItemAction {
  final bool value;
  final ValueChanged<bool?>? onChanged;

  const _CheckboxAction({required this.value, this.onChanged});
}

final class _NextAction extends _ListItemAction {
  final Widget widget;

  const _NextAction({required this.widget});
}

final class _OptionsAction<T> extends _ListItemAction {
  final List<T> options;
  final T value;
  final String Function(T value) textBuilder;
  final ValueChanged<T> onChanged;

  const _OptionsAction({
    required this.options,
    required this.textBuilder,
    required this.value,
    required this.onChanged,
  });
}

final class _InputAction extends _ListItemAction {
  final String title;
  final String value;
  final String? suffixText;
  final ValueChanged<String?> onChanged;
  final FormFieldValidator<String>? validator;
  final int? maxLength;
  final TextInputType? keyboardType;
  final String? resetValue;

  const _InputAction({
    required this.title,
    required this.value,
    this.suffixText,
    required this.onChanged,
    this.resetValue,
    this.validator,
    this.maxLength,
    this.keyboardType,
  });
}
