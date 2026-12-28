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

/// The least a section's header leaves above its rows.
const listHeaderGap = 6.0;

const listRowMinHeight = 56.0;
const listRowVerticalPadding = 10.0;
const listTwoLineRowVerticalPadding = 10.0;

/// The width of a column a row reserves for a mark of its own, such as a
/// rail's, or for an app icon sized to it.
const listLeadingSlotWidth = 24.0;

/// What the line glyphs leave bare on each side of their 24 grid: 1.8 to 2.7
/// for 24 of the 30 a row leads with, 2.25 at the median, 4.0 at the widest.
/// It is in grid units and scales with the size a glyph is drawn at. A row
/// hangs a leading glyph this far out of its inset so its ink starts on it,
/// and sets the title one gap past the ink's right edge.
const listLeadingGlyphInkInset = 2.25;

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

/// The plate a filled prefix icon stands on, and the glyph it draws on it.
const listBadgeSize = 30.0;
const listBadgeGlyphSize = 20.0;

/// The title gap a row sets after a badge, as iOS sets its settings icons.
const listBadgeTitleGap = 12.0;

/// From the box of an info header's line glyph to its label; the value is a
/// badge's gap to a title, but a header measures from the glyph box.
const infoHeaderGlyphGap = listBadgeTitleGap;

/// The title gap after a leading that declares none of its own.
const listLeadingTitleGap = 16.0;
