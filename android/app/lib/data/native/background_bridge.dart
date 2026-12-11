library;

import 'package:flutter/services.dart';

const _backgroundChannelName = 'com.haoze.diting/background';

class WallpaperPickResult {
  const WallpaperPickResult.picked({required this.file, required this.path})
    : cancelled = false;

  const WallpaperPickResult.cancelled()
    : file = null,
      path = null,
      cancelled = true;

  const WallpaperPickResult.failed()
    : file = null,
      path = null,
      cancelled = false;

  final String? file;
  final String? path;
  final bool cancelled;

  bool get ok => file != null && file!.isNotEmpty;

  static WallpaperPickResult fromMap(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    if (map['cancelled'] == true) return const WallpaperPickResult.cancelled();
    final file = map['file'] as String?;
    if (file == null || file.trim().isEmpty) {
      return const WallpaperPickResult.failed();
    }
    return WallpaperPickResult.picked(file: file, path: map['path'] as String?);
  }
}

class BackgroundBridge {
  BackgroundBridge({MethodChannel? channel})
    : _channel = channel ?? const MethodChannel(_backgroundChannelName);

  final MethodChannel _channel;

  Future<WallpaperPickResult> pick() async {
    try {
      final raw = await _channel.invokeMethod<Object?>('pick');
      return WallpaperPickResult.fromMap(raw);
    } on MissingPluginException {
      return const WallpaperPickResult.failed();
    } on PlatformException {
      return const WallpaperPickResult.failed();
    }
  }

  Future<String?> wallpaperDir() async {
    try {
      return await _channel.invokeMethod<String>('dir');
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  Future<String?> resolve(String uri) async {
    try {
      return await _channel.invokeMethod<String>('resolve', {'uri': uri});
    } on MissingPluginException {
      return null;
    } on PlatformException {
      return null;
    }
  }

  Future<bool> release(String uri) async {
    try {
      final result = await _channel.invokeMethod<bool>('release', {'uri': uri});
      return result ?? false;
    } on MissingPluginException {
      return false;
    } on PlatformException {
      return false;
    }
  }
}
