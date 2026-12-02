library;

import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/errors/ignore_error.dart';
import 'package:flutter/services.dart';

const autoBackupChannelName = 'com.haoze.diting/auto_backup';

/// 自动备份与崩溃恢复的原生桥。自动备份文件写在应用私有目录，
/// 崩溃恢复包由原生侧直接写入系统下载目录。
class AutoBackupBridge {
  AutoBackupBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(autoBackupChannelName);

  final MethodChannel _channel;

  Future<AutoBackupHandle> begin(String name) async {
    try {
      final raw = await _channel.invokeMethod<Object?>('begin', {'name': name});
      return AutoBackupHandle.fromMap(raw);
    } on MissingPluginException {
      return AutoBackupHandle.unavailable();
    } on PlatformException catch (error) {
      return AutoBackupHandle.failed(
        presentNativeError(error, domain: 'CF', source: 'auto_backup'),
      );
    }
  }

  Future<bool> append({required int handle, required String chunk}) async {
    try {
      return await _channel.invokeMethod<bool>('append', {
            'handle': handle,
            'chunk': chunk,
          }) ??
          false;
    } on MissingPluginException {
      return false;
    } on PlatformException {
      return false;
    }
  }

  Future<AutoBackupWriteResult> end(int handle) async {
    try {
      final raw = await _channel.invokeMethod<Object?>('end', {
        'handle': handle,
      });
      return AutoBackupWriteResult.fromMap(raw);
    } on MissingPluginException {
      return AutoBackupWriteResult.unavailable();
    } on PlatformException catch (error) {
      return AutoBackupWriteResult.failed(
        presentNativeError(error, domain: 'CF', source: 'auto_backup'),
      );
    }
  }

  Future<void> abort() async {
    try {
      await _channel.invokeMethod<void>('abort');
    } on MissingPluginException {
      ignoreError();
    } on PlatformException {
      ignoreError();
    }
  }

  Future<void> purge() async {
    try {
      await _channel.invokeMethod<void>('purge');
    } on MissingPluginException {
      ignoreError();
    } on PlatformException {
      ignoreError();
    }
  }

  Future<AutoBackupInfo> info() async {
    try {
      final raw = await _channel.invokeMethod<Object?>('info');
      return AutoBackupInfo.fromMap(raw);
    } on MissingPluginException {
      return const AutoBackupInfo();
    } on PlatformException {
      return const AutoBackupInfo();
    }
  }

  Future<CrashRecoveryNotice?> consumeCrashRecoveryNotice() async {
    try {
      final raw = await _channel.invokeMethod<Object?>(
        'consumeCrashRecoveryNotice',
      );
      return CrashRecoveryNotice.fromMap(raw);
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  Future<void> markStartupHealthy() async {
    try {
      await _channel.invokeMethod<void>('markStartupHealthy');
    } on MissingPluginException {
      ignoreError();
    } on PlatformException {
      ignoreError();
    }
  }
}

class AutoBackupHandle {
  const AutoBackupHandle({this.handle, this.name, this.error});

  AutoBackupHandle.unavailable()
    : handle = null,
      name = null,
      error = 'native auto backup unavailable';

  const AutoBackupHandle.failed(String this.error) : handle = null, name = null;

  final int? handle;
  final String? name;
  final String? error;

  bool get isOk => handle != null && error == null;

  static AutoBackupHandle fromMap(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    final handle = (map['handle'] as num?)?.toInt();
    return AutoBackupHandle(
      handle: handle,
      name: map['name'] as String?,
      error: map['error'] as String?,
    );
  }
}

class AutoBackupWriteResult {
  const AutoBackupWriteResult({
    required this.saved,
    this.path,
    this.name,
    this.error,
  });

  AutoBackupWriteResult.unavailable()
    : saved = false,
      path = null,
      name = null,
      error = 'native auto backup unavailable';

  const AutoBackupWriteResult.failed(String this.error)
    : saved = false,
      path = null,
      name = null;

  final bool saved;
  final String? path;
  final String? name;
  final String? error;

  static AutoBackupWriteResult fromMap(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    return AutoBackupWriteResult(
      saved: map['saved'] == true,
      path: map['path'] as String?,
      name: map['name'] as String?,
      error: map['error'] as String?,
    );
  }
}

class AutoBackupInfo {
  const AutoBackupInfo({
    this.count = 0,
    this.totalBytes = 0,
    this.latestMs = 0,
    this.latestName,
  });

  final int count;
  final int totalBytes;
  final int latestMs;
  final String? latestName;

  DateTime? get latestAt =>
      latestMs <= 0 ? null : DateTime.fromMillisecondsSinceEpoch(latestMs);

  static AutoBackupInfo fromMap(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    return AutoBackupInfo(
      count: (map['count'] as num?)?.toInt() ?? 0,
      totalBytes: (map['totalBytes'] as num?)?.toInt() ?? 0,
      latestMs: (map['latestMs'] as num?)?.toInt() ?? 0,
      latestName: map['latestName'] as String?,
    );
  }
}

class CrashRecoveryNotice {
  const CrashRecoveryNotice({
    required this.path,
    this.fileCount = 0,
    this.exportedAtMs = 0,
  });

  final String path;
  final int fileCount;
  final int exportedAtMs;

  DateTime? get exportedAt => exportedAtMs <= 0
      ? null
      : DateTime.fromMillisecondsSinceEpoch(exportedAtMs);

  static CrashRecoveryNotice? fromMap(Object? raw) {
    if (raw is! Map) return null;
    final path = raw['path'];
    if (path is! String || path.isEmpty) return null;
    return CrashRecoveryNotice(
      path: path,
      fileCount: (raw['fileCount'] as num?)?.toInt() ?? 0,
      exportedAtMs: (raw['exportedAtMs'] as num?)?.toInt() ?? 0,
    );
  }
}
