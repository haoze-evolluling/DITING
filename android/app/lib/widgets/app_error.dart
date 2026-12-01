library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:diting_android/data/errors/error_presenter.dart';

export 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

void showAppError(BuildContext context, AppErrorCode definition) {
  showAppSnack(context, appErrorMessage(context.l10n, definition));
}

void showCaughtAppError(
  BuildContext context,
  Object error, {
  String domain = 'UI',
  String source = 'app',
  String? technicalReason,
  StackTrace? stackTrace,
}) {
  showAppSnack(
    context,
    presentAppError(
      error,
      domain: domain,
      source: source,
      technicalReason: technicalReason,
      stackTrace: stackTrace,
    ),
  );
}

class AppErrorNotice extends StatelessWidget {
  const AppErrorNotice({super.key, required this.definition, this.onDetails});

  final AppErrorCode definition;
  final VoidCallback? onDetails;

  @override
  Widget build(BuildContext context) {
    return InlineNotice(
      message: appErrorMessage(context.l10n, definition),
      glyph: TablerIcons.alert_circle,
      color: context.colorScheme.errorContainer,
      foregroundColor: context.colorScheme.onErrorContainer,
    );
  }
}

class ErrorCodeCard extends StatelessWidget {
  const ErrorCodeCard({super.key, required this.definition, this.onTap});

  final AppErrorCode definition;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      leading: Icon(
        TablerIcons.alert_circle,
        size: 20,
        color: definition.severity.index >= AppErrorSeverity.error.index
            ? context.colorScheme.error
            : context.colorScheme.warning,
      ),
      title: Text('${definition.code} · ${definition.title(context.l10n)}'),
      subtitle: Text(definition.description(context.l10n)),
      trailing: const Icon(TablerIcons.chevron_right, size: 18),
      onTap: onTap,
    );
  }
}

Future<void> copyErrorCode(BuildContext context, String code) async {
  await Clipboard.setData(ClipboardData(text: code));
  if (context.mounted) showAppSnack(context, context.l10n.errorCodeCopied);
}

String errorCodeDetailsPath(String code) =>
    '${HubPaths.errorCodes}/${Uri.encodeComponent(code)}';
