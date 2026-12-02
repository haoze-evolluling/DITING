// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math';

import 'package:flutter/widgets.dart';

extension AdaptiveSizeExt on num {
  double ap(BuildContext context) => this * _adaptiveScaleOf(context);

  double mAp(BuildContext context) => this * min(_adaptiveScaleOf(context), 1);
}

double _adaptiveScaleOf(BuildContext context) =>
    1 + (MediaQuery.textScalerOf(context).scale(1) - 1) * 0.5;

EdgeInsets listHeaderPaddingOf(BuildContext context) =>
    const EdgeInsets.only(left: 16, right: 16, top: 24, bottom: 8) *
    1.mAp(context);

const listRowMinHeight = 56.0;
const listRowVerticalPadding = 10.0;
const listTwoLineRowVerticalPadding = 10.0;

/// A row's leading glyph slot: its center 12 past the inset, the title 40.
const listLeadingSlotWidth = 24.0;

/// How tall a `ListRow` stands around a title and an optional subtitle this
/// tall, by default padded as one line or two.
double listRowExtent({
  required double titleHeight,
  double? subtitleHeight,
  double minHeight = listRowMinHeight,
  double? verticalPadding,
}) {
  final padding =
      verticalPadding ??
      (subtitleHeight == null
          ? listRowVerticalPadding
          : listTwoLineRowVerticalPadding);
  return max(minHeight, titleHeight + (subtitleHeight ?? 0) + 2 * padding);
}

const pageToolbarHeight = 72.0;
const sheetToolbarHeight = 48.0;
const sheetAppBarHeight = 68.0;

const midDuration = Duration(milliseconds: 200);
const commonDuration = Duration(milliseconds: 300);
