import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// Shows [message] as an iOS-style banner when a [BannerHost] is above
/// [context], and reports whether it did.
bool showAppBanner(
  BuildContext context,
  String message, {
  BannerLevel level = BannerLevel.info,
  VoidCallback? onTap,
  Duration? duration,
}) {
  final host = BannerHost.maybeOf(context);
  if (host == null) {
    return false;
  }
  host.show(message, level: level, onTap: onTap, duration: duration);
  return true;
}

void showAppSnack(
  BuildContext context,
  String message, {
  Duration duration = const Duration(seconds: 4),
}) {
  if (showAppBanner(context, message, duration: duration)) {
    return;
  }
  ScaffoldMessenger.maybeOf(context)?.showSnackBar(
    SnackBar(
      content: Text(message),
      behavior: SnackBarBehavior.floating,
      duration: duration,
    ),
  );
}
