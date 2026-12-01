library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// Shows the standard cancel/delete confirmation dialog.
///
/// Returns `true` only when the user taps the confirm action.
Future<bool> showDestructiveConfirm(
  BuildContext context, {
  required String title,
  required Widget message,
  String? confirmLabel,
}) async {
  final confirmed = await showFloatingDialog<bool>(
    context: context,
    child: CommonDialog(
      title: title,
      destructive: true,
      actions: [
        TextButton(
          onPressed: () => popFloatingDialog(context, false),
          child: Text(context.l10n.commonCancel),
        ),
        TextButton(
          onPressed: () => popFloatingDialog(context, true),
          child: Text(confirmLabel ?? context.l10n.commonDelete),
        ),
      ],
      child: message,
    ),
  );
  return confirmed ?? false;
}
