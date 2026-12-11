// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'dart:io';

import 'package:diting_android/data/native/background_bridge.dart';
import 'package:path/path.dart' as p;

enum WallpaperImportStatus { picked, cancelled, failed }

class WallpaperImportResult {
  const WallpaperImportResult._(this.status, [this.file]);

  const WallpaperImportResult.picked(String file)
    : this._(WallpaperImportStatus.picked, file);

  const WallpaperImportResult.cancelled()
    : this._(WallpaperImportStatus.cancelled);

  const WallpaperImportResult.failed() : this._(WallpaperImportStatus.failed);

  final WallpaperImportStatus status;
  final String? file;
}

class WallpaperStore {
  WallpaperStore(this._bridge);

  final BackgroundBridge _bridge;

  Future<String?> directory() => _bridge.wallpaperDir();

  Future<String?> pathOf(String file) async {
    final dir = await directory();
    return dir == null ? null : p.join(dir, file);
  }

  Future<WallpaperImportResult> pickAndImport() async {
    final result = await _bridge.pick();
    if (result.cancelled) return const WallpaperImportResult.cancelled();
    if (!result.ok) return const WallpaperImportResult.failed();
    return WallpaperImportResult.picked(result.file!);
  }

  Future<void> delete(String file) async {
    final path = await pathOf(file);
    if (path == null) return;
    final target = File(path);
    if (await target.exists()) {
      await target.delete();
    }
  }

  Future<void> clean({required Set<String> keep}) async {
    final dir = await directory();
    if (dir == null) return;
    final folder = Directory(dir);
    if (!await folder.exists()) return;
    await for (final entity in folder.list()) {
      if (entity is! File) continue;
      if (keep.contains(p.basename(entity.path))) continue;
      try {
        await entity.delete();
      } catch (_) {}
    }
  }

  Future<Map<String, String>> importLegacy(Iterable<String> uris) async {
    final dir = await directory();
    if (dir == null) return const {};
    final folder = Directory(dir);
    if (!await folder.exists()) {
      await folder.create(recursive: true);
    }
    final imported = <String, String>{};
    final stamp = DateTime.now().millisecondsSinceEpoch;
    var index = 0;
    for (final uri in uris) {
      if (uri.trim().isEmpty || imported.containsKey(uri)) continue;
      final source = await _bridge.resolve(uri);
      if (source == null) continue;
      final sourceFile = File(source);
      if (!await sourceFile.exists()) continue;
      final extension = p.extension(source);
      final file =
          'legacy_${stamp}_${index++}'
          '${extension.isEmpty ? '.jpg' : extension}';
      try {
        await sourceFile.copy(p.join(folder.path, file));
        imported[uri] = file;
        await _bridge.release(uri);
      } catch (_) {}
    }
    return imported;
  }
}
