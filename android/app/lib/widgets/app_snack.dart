import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// Widest text, measured in half-width cells, the top banner is allowed to show.
///
/// Anything wider wraps onto several lines and crowds the top edge, so it is
/// presented in a dialog instead.
const int appBannerMaxTextWidth = 15;

/// Display width of [text] in half-width cells, counting CJK, full-width forms
/// and emoji as two cells.
double appTextDisplayWidth(String text) {
  var width = 0.0;
  for (final rune in text.runes) {
    width += _isWideRune(rune) ? 2 : 1;
  }
  return width;
}

bool appTextFitsBanner(String text) =>
    appTextDisplayWidth(text) <= appBannerMaxTextWidth;

bool _isWideRune(int rune) =>
    (rune >= 0x1100 && rune <= 0x115F) ||
    (rune >= 0x2E80 && rune <= 0xA4CF) ||
    (rune >= 0xAC00 && rune <= 0xD7A3) ||
    (rune >= 0xF900 && rune <= 0xFAFF) ||
    (rune >= 0xFE30 && rune <= 0xFE4F) ||
    (rune >= 0xFF00 && rune <= 0xFF60) ||
    (rune >= 0xFFE0 && rune <= 0xFFE6) ||
    (rune >= 0x1F300 && rune <= 0x1FAFF) ||
    (rune >= 0x20000 && rune <= 0x3FFFD);

String? _shownNotice;

/// Shows [message] in a dismissible dialog, with the level as its title.
///
/// A message carrying [onTap] gets a view action instead of the plain dismiss
/// button, so the banner's "tap to view" affordance survives the move. Repeats
/// of a message whose dialog is still open are ignored, which is what the
/// banner host does for repeated banners.
Future<void> showAppNoticeDialog(
  BuildContext context,
  String message, {
  BannerLevel level = BannerLevel.info,
  VoidCallback? onTap,
}) async {
  if (_shownNotice == message) {
    return;
  }
  _shownNotice = message;
  final l10n = context.l10n;
  final label = onTap == null ? l10n.commonGotIt : l10n.commonView;
  try {
    await showFloatingDialog<void>(
      context: context,
      child: CommonDialog(
        title: _noticeTitle(l10n, level),
        actions: [
          TextButton(
            onPressed: () {
              popFloatingDialog(context);
              onTap?.call();
            },
            child: Text(label),
          ),
        ],
        child: Text(message),
      ),
    );
  } finally {
    if (_shownNotice == message) {
      _shownNotice = null;
    }
  }
}

String _noticeTitle(AppL10n l10n, BannerLevel level) => switch (level) {
  BannerLevel.info => l10n.errorSeverityInfo,
  BannerLevel.success => l10n.commonSuccess,
  BannerLevel.warning => l10n.errorSeverityWarning,
  BannerLevel.error => l10n.errorSeverityError,
};

bool showAppBanner(
  BuildContext context,
  String message, {
  BannerLevel level = BannerLevel.info,
  VoidCallback? onTap,
  Duration? duration,
}) {
  if (appTextFitsBanner(message)) {
    final host = BannerHost.maybeOf(context);
    if (host == null) {
      return false;
    }
    host.show(message, level: level, onTap: onTap, duration: duration);
    return true;
  }
  unawaited(
    showAppNoticeDialog(context, message, level: level, onTap: onTap),
  );
  return true;
}

void showAppSnack(
  BuildContext context,
  String message, {
  BannerLevel level = BannerLevel.info,
  VoidCallback? onTap,
  Duration duration = const Duration(seconds: 4),
}) {
  if (showAppBanner(
    context,
    message,
    level: level,
    onTap: onTap,
    duration: duration,
  )) {
    return;
  }
  ScaffoldMessenger.maybeOf(context)?.showSnackBar(
    SnackBar(
      content: Text(message),
      behavior: SnackBarBehavior.floating,
      duration: duration,
      action: onTap == null
          ? null
          : SnackBarAction(label: context.l10n.commonView, onPressed: onTap),
    ),
  );
}