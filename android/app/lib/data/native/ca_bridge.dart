library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:flutter/services.dart';

const httpsInspectionChannelName = 'com.haoze.diting/https_inspection';

class CaCertificateState {
  const CaCertificateState({
    required this.available,
    required this.installed,
    this.fingerprintSha256,
    this.pem,
    this.error,
  });

  const CaCertificateState.missing()
    : available = false,
      installed = false,
      fingerprintSha256 = null,
      pem = null,
      error = null;

  final bool available;

  final bool installed;

  final String? fingerprintSha256;

  final String? pem;

  final String? error;

  bool get ready => available && installed;

  static CaCertificateState fromMap(Map<Object?, Object?> map) =>
      CaCertificateState(
        available: map['available'] == true,
        installed: map['installed'] == true,
        fingerprintSha256: map['fingerprintSha256'] as String?,
        pem: map['pem'] as String?,
        error: map['error'] is String
            ? presentNativeError(
                PlatformException(code: 'ca_operation_failed'),
                source: 'ca_bridge',
              )
            : null,
      );
}

class CaSaveResult {
  const CaSaveResult({required this.saved, this.name, this.error});

  final bool saved;

  final String? name;

  final String? error;

  static CaSaveResult fromMap(Map<Object?, Object?> map) => CaSaveResult(
    saved: map['saved'] == true,
    name: map['name'] as String?,
    error: map['error'] is String
        ? presentNativeError(
            PlatformException(code: 'ca_operation_failed'),
            source: 'ca_bridge',
          )
        : null,
  );
}

abstract class CaCertificateService {
  Future<CaCertificateState> inspect({bool regenerate = false});

  Future<CaSaveResult> saveToDownloads();
}

class MethodChannelCaCertificateService implements CaCertificateService {
  MethodChannelCaCertificateService({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(httpsInspectionChannelName);

  final MethodChannel _channel;

  static Map<Object?, Object?> _snapshot(Object? raw) =>
      raw is Map ? Map<Object?, Object?>.from(raw) : const {};

  @override
  Future<CaCertificateState> inspect({bool regenerate = false}) async {
    final raw = await _channel.invokeMethod<Object?>('inspectCa', {
      'regenerate': regenerate,
    });
    return CaCertificateState.fromMap(_snapshot(raw));
  }

  @override
  Future<CaSaveResult> saveToDownloads() async => CaSaveResult.fromMap(
    _snapshot(await _channel.invokeMethod<Object?>('saveCa')),
  );
}

class UnavailableCaCertificateService implements CaCertificateService {
  const UnavailableCaCertificateService();

  @override
  Future<CaCertificateState> inspect({bool regenerate = false}) async =>
      const CaCertificateState.missing();

  @override
  Future<CaSaveResult> saveToDownloads() async =>
      CaSaveResult(saved: false, error: currentL10n.caChannelUnavailable);
}
