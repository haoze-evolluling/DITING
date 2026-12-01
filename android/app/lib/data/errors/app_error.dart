library;

import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/data/errors/error_code.dart';
import 'package:flutter/services.dart';

/// 业务异常与 UI 之间的稳定契约。cause/stackTrace 只进入受控诊断通道。
class AppException implements Exception {
  AppException({
    required String domain,
    required Object this.cause,
    this.stackTrace,
    String? technicalReason,
  }) : definition = AppErrorMapper.map(
         cause,
         domain: domain,
         technicalReason: technicalReason,
       );

  AppException.fromCode(String code, {this.cause, this.stackTrace})
    : definition =
          AppErrorCatalog.find(code) ??
          (throw ArgumentError.value(code, 'code', 'Unregistered error code'));

  final AppErrorCode definition;
  final Object? cause;
  final StackTrace? stackTrace;

  String get code => definition.code;

  /// 不把底层异常带入 toString，避免日志或 UI 意外展示内部细节。
  @override
  String toString() => 'AppException($code)';
}

abstract final class AppErrorMapper {
  static AppErrorCode map(
    Object error, {
    String domain = 'UI',
    String? technicalReason,
  }) {
    if (error is AppException) return error.definition;
    final normalizedDomain = domain.toUpperCase();
    final explicit = AppErrorCatalog.find(technicalReason ?? '');
    if (explicit != null) return explicit;

    final platformCode = error is PlatformException ? error.code : '';
    final errorType = error.runtimeType.toString().toLowerCase();
    final source = [
      technicalReason,
      platformCode,
      errorType,
      '$error',
    ].whereType<String>().join(' ').toLowerCase();

    if (_matches(source, 'permission_denied') ||
        _matches(source, 'securityexception') ||
        _matches(source, 'root_denied')) {
      return AppErrorCatalog.find('SY01')!;
    }
    if (_matches(source, 'missingpluginexception') ||
        _matches(source, 'unsupported')) {
      return AppErrorCatalog.find('SY02')!;
    }
    if (_matches(source, 'request_busy') ||
        _matches(source, 'picker_busy') ||
        _matches(source, 'busy')) {
      return AppErrorCatalog.find('SY03')!;
    }
    if (errorType.contains('formatexception') ||
        _matches(source, 'invalid_argument') ||
        _matches(source, 'invalid_args') ||
        _matches(source, 'invalid_config') ||
        _matches(source, 'invalid_value') ||
        _matches(source, 'badrequest')) {
      return AppErrorCatalog.find('CF01')!;
    }
    if (_matches(source, 'export_failed') ||
        _matches(source, 'export_closed')) {
      return AppErrorCatalog.find('CF02')!;
    }
    if (_matches(source, 'install_failed')) {
      return AppErrorCatalog.find('UP03')!;
    }
    if (_matches(source, 'download_failed') ||
        _matches(source, 'missing_file')) {
      return AppErrorCatalog.find('UP02')!;
    }

    if (normalizedDomain == 'DB' || errorType.contains('sqflite')) {
      if (source.contains('malformed') || source.contains('not a database')) {
        return AppErrorCatalog.find('DB02')!;
      }
      if (source.contains('locked') || source.contains('unable to open')) {
        return AppErrorCatalog.find('DB01')!;
      }
      return AppErrorCatalog.find(
        source.contains('databaseexception') ? 'DB03' : 'DB99',
      )!;
    }
    if (_matches(source, 'corruption_detected')) {
      return AppErrorCatalog.find('DB02')!;
    }

    if (errorType.contains('handshakeexception') ||
        errorType.contains('certificateexception') ||
        source.contains('tls handshake') ||
        source.contains('ssl')) {
      return AppErrorCatalog.find('NW04')!;
    }
    if (source.contains('http status') ||
        _matches(source, 'httpexception') ||
        RegExp(r'\bhttp[_ ]\d{3}\b').hasMatch(source)) {
      return AppErrorCatalog.find('NW03')!;
    }
    if (source.contains('timeout') ||
        source.contains('timed out') ||
        source.contains('deadline exceeded')) {
      return AppErrorCatalog.find(normalizedDomain == 'DN' ? 'DN01' : 'NW01')!;
    }
    if (errorType.contains('socketexception') ||
        source.contains('connection refused') ||
        source.contains('connection reset') ||
        source.contains('network unreachable') ||
        source.contains('failed host lookup')) {
      return AppErrorCatalog.find(normalizedDomain == 'DN' ? 'DN02' : 'NW02')!;
    }

    final candidate = switch (normalizedDomain) {
      'DN' => 'DN99',
      'NW' => 'NW99',
      'RU' => 'RU99',
      'DB' => 'DB99',
      'SY' => 'SY99',
      'CF' => 'CF99',
      'AI' => 'AI99',
      'UP' => 'UP99',
      _ => 'UI99',
    };
    return AppErrorCatalog.find(candidate)!;
  }

  static bool _matches(String source, String alias) =>
      RegExp('(?:^|[^a-z])${RegExp.escape(alias)}(?:[^a-z]|\$)')
          .hasMatch(source.toLowerCase());
}
