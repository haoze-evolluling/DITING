library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/errors/ignore_error.dart';
import 'package:flutter/services.dart';

const autoBackupChannelName = 'com.haoze.diting/auto_backup';

String? _autoBackupError(Object? raw) {
  if (raw is! String || raw.isEmpty) return null;
  return switch (raw) {
    'busy' => currentL10n.transferAutoBackupErrBusy,
    'mkdirFailed' => currentL10n.transferAutoBackupErrMkdir,
    'writeFailed' => currentL10n.transferAutoBackupErrWrite,
    'sessionClosed' => currentL10n.transferAutoBackupErrSessionClosed,
    'saveFailed' => currentL10n.transferAutoBackupErrSave,
    'listFailed' => currentL10n.transferAutoBackupErrList,
    'notFound' => currentL10n.transferAutoBackupErrNotFound,
    'tooLarge' => currentL10n.transferAutoBackupErrTooLarge,
    'readFailed' => currentL10n.transferAutoBackupErrRead,
    'unavailable' => currentL10n.transferAutoBackupErrUnavailable,
    _ => raw,
  };
}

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

  Future<List<AutoBackupEntry>> list() async {
    try {
      final raw = await _channel.invokeMethod<Object?>('list');
      final items = raw is Map ? raw['items'] : null;
      if (items is! List) return const [];
      return items
          .map(AutoBackupEntry.fromMap)
          .whereType<AutoBackupEntry>()
          .toList(growable: false);
    } on MissingPluginException {
      return const [];
    } on PlatformException {
      return const [];
    }
  }

  Future<AutoBackupRead> read(String name) async {
    try {
      final raw = await _channel.invokeMethod<Object?>('read', {'name': name});
      return AutoBackupRead.fromMap(raw);
    } on MissingPluginException {
      return AutoBackupRead(
        error: currentL10n.transferAutoBackupErrUnavailable,
      );
    } on PlatformException catch (error) {
      return AutoBackupRead(
        error: presentNativeError(error, domain: 'CF', source: 'auto_backup'),
      );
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
      error = currentL10n.transferAutoBackupErrUnavailable;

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
      error: _autoBackupError(map['error']),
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
      error = currentL10n.transferAutoBackupErrUnavailable;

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
      error: _autoBackupError(map['error']),
    );
  }
}

class AutoBackupEntry {
  const AutoBackupEntry({
    required this.name,
    required this.sizeBytes,
    required this.modifiedAt,
  });

  final String name;
  final int sizeBytes;
  final DateTime modifiedAt;

  static AutoBackupEntry? fromMap(Object? raw) {
    if (raw is! Map) return null;
    final name = raw['name'];
    if (name is! String || name.isEmpty) return null;
    return AutoBackupEntry(
      name: name,
      sizeBytes: (raw['sizeBytes'] as num?)?.toInt() ?? 0,
      modifiedAt: DateTime.fromMillisecondsSinceEpoch(
        (raw['modifiedMs'] as num?)?.toInt() ?? 0,
      ),
    );
  }
}

class AutoBackupRead {
  const AutoBackupRead({this.content, this.error});

  final String? content;
  final String? error;

  bool get isOk => content != null && error == null;

  static AutoBackupRead fromMap(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    final content = map['content'];
    return AutoBackupRead(
      content: content is String ? content : null,
      error: _autoBackupError(map['error']),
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
