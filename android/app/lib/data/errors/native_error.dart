library;

import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:flutter/services.dart';

String presentNativeError(
  Object error, {
  String domain = 'SY',
  String source = 'native_bridge',
}) {
  final reason = error is PlatformException ? error.code : null;
  return presentAppError(
    error,
    domain: domain,
    source: source,
    technicalReason: reason,
  );
}
