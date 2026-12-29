library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/native/ca_bridge.dart'
    show httpsInspectionChannelName;
import 'package:diting_android/data/native/probe_messages.dart';
import 'package:flutter/services.dart';

class MitmHostListResult {
  const MitmHostListResult({
    this.accepted = 0,
    this.errors = const [],
    this.error,
  });

  final int accepted;

  final List<String> errors;

  final String? error;

  bool get failed => error != null;

  bool get rejectedAny => errors.isNotEmpty;

  static MitmHostListResult failure(String reason) =>
      MitmHostListResult(error: reason);

  /// A malformed answer goes through the shared native error presenter, so the
  /// caller only ever has to look at [error].
  static MitmHostListResult fromJson(String text) {
    final map = _decodeObject(text);
    if (map == null) {
      return MitmHostListResult.failure(
        presentNativeError(
          const FormatException('malformed host scope answer'),
          domain: 'CF',
          source: 'mitm_host_scope',
        ),
      );
    }
    final rawErrors = map['errors'];
    final rawError = map['error'];
    final rawCode = map['errorCode'];
    final error = switch (rawCode) {
      final String code when code.trim().isNotEmpty =>
        dataPlaneErrorText(code.trim()) ??
            (rawError is String && rawError.trim().isNotEmpty
                ? rawError.trim()
                : currentL10n.dataPlaneErrUnknown),
      _ =>
        rawError is String && rawError.trim().isNotEmpty
            ? rawError.trim()
            : null,
    };
    return MitmHostListResult(
      accepted: (map['accepted'] as num?)?.toInt() ?? 0,
      errors: [
        if (rawErrors is List)
          for (final item in rawErrors)
            if (item is String && item.trim().isNotEmpty) item.trim(),
      ],
      error: error,
    );
  }
}

Map<Object?, Object?>? _decodeObject(String text) {
  if (text.trim().isEmpty) return null;
  try {
    final decoded = jsonDecode(text);
    return decoded is Map ? Map<Object?, Object?>.from(decoded) : null;
  } on FormatException {
    return null;
  }
}

abstract class MitmInspectionService {
  /// The host scope is applied to the running engine only; without a tunnel the
  /// answer is [MitmHostListResult.failure] carrying the native reason.
  Future<MitmHostListResult> setHostScope(String content);
}

class MethodChannelMitmInspectionService implements MitmInspectionService {
  MethodChannelMitmInspectionService({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(httpsInspectionChannelName);

  final MethodChannel _channel;

  @override
  Future<MitmHostListResult> setHostScope(String content) async => _guard(
    () =>
        _channel.invokeMethod<String>('setMitmHostScope', {'content': content}),
    MitmHostListResult.fromJson,
    MitmHostListResult.failure,
    source: 'mitm_host_scope',
  );

  static Future<T> _guard<T>(
    Future<String?> Function() call,
    T Function(String text) parse,
    T Function(String reason) failure, {
    required String source,
  }) async {
    try {
      return parse(await call() ?? '');
    } on PlatformException catch (error) {
      return failure(presentNativeError(error, source: source));
    } on MissingPluginException catch (error) {
      return failure(presentNativeError(error, source: source));
    }
  }
}

class UnavailableMitmInspectionService implements MitmInspectionService {
  const UnavailableMitmInspectionService();

  @override
  Future<MitmHostListResult> setHostScope(String content) async =>
      MitmHostListResult.failure(currentL10n.caChannelUnavailable);
}
