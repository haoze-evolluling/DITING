library;

import 'dart:io';

import 'package:diting_android/data/db/database_recovery_policy.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:flutter/foundation.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

typedef RecoveryInstaller = Future<void> Function(File source, File target);

@visibleForTesting
class DatabaseFileRecovery {
  const DatabaseFileRecovery({this.install});

  final RecoveryInstaller? install;
  static const _suffixes = ['', '-wal', '-shm', '-journal'];
  static const snapshotInterval = Duration(hours: 24);
  static const maxBackupBytes = 2 * 1024 * 1024 * 1024;

  Future<String> check(String path, DatabaseKind kind) async {
    final file = File(path);
    if (!await file.exists()) return 'absent';
    final inspection = await _inspect(file, kind);
    if (inspection == null) return 'ok';
    if (!inspection.corrupt) return 'unavailable';

    final quarantine = Directory(
      p.join(
        file.parent.path,
        'recovery',
        '${kind.fileName}-${DateTime.now().microsecondsSinceEpoch}',
      ),
    );
    final original = File(p.join(quarantine.path, kind.fileName));
    final replacement = File('$path.restore');
    var preserved = false;
    try {
      await quarantine.create(recursive: true);
      await _copyGroup(file, original);
      preserved = true;
      final snapshots = [
        File(
          p.join(
            file.parent.path,
            'database-backups',
            kind.fileName,
            'current.sqlite',
          ),
        ),
        File(
          p.join(
            file.parent.path,
            'database-backups',
            kind.fileName,
            'previous.sqlite',
          ),
        ),
      ];
      final candidates = <File>[];
      for (final snapshot in snapshots) {
        if (await snapshot.exists()) candidates.add(snapshot);
      }
      for (final snapshot in candidates) {
        if (await _inspect(snapshot, kind) != null) continue;
        await _deleteGroup(replacement);
        await snapshot.copy(replacement.path);
        if (await _inspect(replacement, kind) != null) continue;
        await _deleteSidecars(file);
        await (install ?? _replace)(replacement, file);
        if (await _inspect(file, kind) != null) {
          throw const FileSystemException(
            'restored database validation failed',
          );
        }
        return 'restored';
      }
      await _deleteGroup(file);
      return 'rebuilt';
    } on FileSystemException catch (error) {
      debugPrint('database recovery failed: $error');
      if (preserved) {
        try {
          await _deleteGroup(file);
          await _copyGroup(original, file);
        } on FileSystemException catch (rollbackError) {
          debugPrint(
            'database rollback failed; originals kept at ${quarantine.path}: $rollbackError',
          );
        }
      }
      return 'failed';
    } finally {
      try {
        await _deleteGroup(replacement);
      } on FileSystemException catch (error) {
        debugPrint('database recovery staging cleanup failed: $error');
      }
    }
  }

  Future<bool> backupIfDue(
    String path,
    DatabaseKind kind, {
    DateTime? now,
  }) async {
    final file = File(path);
    if (!await file.exists()) return false;
    final directory = Directory(
      p.join(file.parent.path, 'database-backups', kind.fileName),
    );
    final current = File(p.join(directory.path, 'current.sqlite'));
    if (await current.exists()) {
      final age = (now ?? DateTime.now()).difference(
        await current.lastModified(),
      );
      if (!age.isNegative && age < snapshotInterval) return true;
    }
    return backup(path, kind);
  }

  Future<bool> backup(String path, DatabaseKind kind) async {
    final file = File(path);
    if (!await file.exists() || await _inspect(file, kind) != null) {
      return false;
    }
    final directory = Directory(
      p.join(file.parent.path, 'database-backups', kind.fileName),
    );
    final staging = File(p.join(directory.path, 'candidate.sqlite'));
    Database? source;
    Database? candidate;
    try {
      await directory.create(recursive: true);
      await _deleteGroup(staging);
      source = await openDatabase(path, singleInstance: false);
      await source.transaction((txn) async {
        await file.copy(staging.path);
        final wal = File('$path-wal');
        if (await wal.exists()) await wal.copy('${staging.path}-wal');
      }, exclusive: false);
      candidate = await openDatabase(staging.path, singleInstance: false);
      final checkpoint = await candidate.rawQuery(
        'PRAGMA wal_checkpoint(TRUNCATE)',
      );
      if (checkpoint.isEmpty || checkpoint.first.values.first != 0) {
        return false;
      }
      await candidate.rawQuery('PRAGMA journal_mode = DELETE');
      await candidate.close();
      candidate = null;
      if (await _inspect(staging, kind) != null) return false;
      final current = File(p.join(directory.path, 'current.sqlite'));
      final previous = File(p.join(directory.path, 'previous.sqlite'));
      var rotated = false;
      if (await current.exists() && await _inspect(current, kind) == null) {
        if (await previous.exists()) await previous.delete();
        await current.rename(previous.path);
        rotated = true;
      }
      try {
        await _replace(staging, current);
      } on FileSystemException {
        if (rotated && await previous.exists() && !await current.exists()) {
          await previous.rename(current.path);
        }
        rethrow;
      }
      if (await current.exists() && await previous.exists()) {
        final total = await current.length() + await previous.length();
        if (total > maxBackupBytes) await previous.delete();
      }
      return true;
    } on DatabaseException catch (error) {
      debugPrint('database snapshot failed: $error');
      return false;
    } on FileSystemException catch (error) {
      debugPrint('database snapshot failed: $error');
      return false;
    } finally {
      await candidate?.close();
      await source?.close();
      try {
        await _deleteGroup(staging);
      } on FileSystemException catch (error) {
        debugPrint('database snapshot staging cleanup failed: $error');
      }
    }
  }

  Future<({bool corrupt, String detail})?> _inspect(
    File file,
    DatabaseKind kind,
  ) async {
    Database? db;
    try {
      if (await file.length() < 100) {
        return (corrupt: true, detail: 'short database header');
      }
      final header = await file
          .openRead(0, 16)
          .fold<List<int>>(<int>[], (bytes, chunk) => bytes..addAll(chunk));
      if (String.fromCharCodes(header) != 'SQLite format 3\u0000') {
        return (corrupt: true, detail: 'invalid database header');
      }
      final wal = File('${file.path}-wal');
      if (await wal.exists() && await wal.length() > 0) {
        final bytes = await wal
            .openRead(0, 32)
            .fold<List<int>>(<int>[], (bytes, chunk) => bytes..addAll(chunk));
        if (bytes.length < 32 ||
            bytes[0] != 0x37 ||
            bytes[1] != 0x7f ||
            bytes[2] != 0x06 ||
            !const [0x82, 0x83].contains(bytes[3])) {
          return (corrupt: true, detail: 'invalid WAL header');
        }
      }
      db = await openDatabase(file.path, readOnly: true, singleInstance: false);
      final check = await db.rawQuery('PRAGMA quick_check(1)');
      if ('${check.firstOrNull?.values.firstOrNull}'.toLowerCase() != 'ok') {
        return (corrupt: true, detail: 'quick_check failed');
      }
      final application = await db.rawQuery('PRAGMA application_id');
      final id = (application.firstOrNull?.values.firstOrNull as num?)?.toInt();
      if (id != kind.applicationId) {
        return (corrupt: false, detail: 'application id mismatch');
      }
      if (await db.getVersion() > StorageContract.schemaVersion) {
        return (corrupt: false, detail: 'unsupported schema version');
      }
      return null;
    } on DatabaseException catch (error) {
      return (corrupt: isDatabaseCorruption(error), detail: '$error');
    } on FileSystemException catch (error) {
      return (corrupt: false, detail: '$error');
    } finally {
      await db?.close();
    }
  }

  Future<void> _replace(File source, File target) async {
    await source.rename(target.path);
  }

  Future<void> _copyGroup(File source, File target) async {
    await target.parent.create(recursive: true);
    for (final suffix in _suffixes) {
      final member = File('${source.path}$suffix');
      if (await member.exists()) await member.copy('${target.path}$suffix');
    }
  }

  Future<void> _deleteSidecars(File file) async {
    for (final suffix in _suffixes.skip(1)) {
      final member = File('${file.path}$suffix');
      if (await member.exists()) await member.delete();
    }
  }

  Future<void> _deleteGroup(File file) async {
    for (final suffix in _suffixes.reversed) {
      final member = File('${file.path}$suffix');
      if (await member.exists()) await member.delete();
    }
  }
}
