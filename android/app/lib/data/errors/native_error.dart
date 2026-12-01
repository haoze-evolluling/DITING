library;

import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:flutter/services.dart';

/// 技术原因默认使用通道 code。message 永不用于用户文案，避免泄漏底层细节。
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
