library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:diting_android/data/errors/error_journal.dart';

String appErrorMessage(AppL10n l10n, AppErrorCode definition) =>
    '${definition.title(l10n)} · ${l10n.errorCodeLabel(definition.code)}';

/// 业务层统一出口：原始异常进入受控日志，返回值保证不含异常正文。
String presentAppError(
  Object error, {
  String domain = 'UI',
  String source = 'app',
  String? technicalReason,
  StackTrace? stackTrace,
}) {
  final exception = appErrorJournal.capture(
    error,
    domain: domain,
    source: source,
    technicalReason: technicalReason,
    stackTrace: stackTrace,
  );
  return appErrorMessage(currentL10n, exception.definition);
}
