library;

import 'dart:convert';
import 'dart:io';
import 'dart:isolate';

import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/rules/rule_import_exception.dart';
import 'package:flutter/services.dart';

const _channelName = 'com.haoze.diting/rule_import';

class RuleImportClient {
  const RuleImportClient._();

  static const _instance = RuleImportClient._();

  static RuleImportClient get instance => _instance;

  static const _channel = MethodChannel(_channelName);

  static const _largeDocumentChars = 1 << 16;
  static const _largeResultBytes = 1 << 16;

  Future<Map<String, Object?>> importDocument(
    Map<String, Object?> request,
    String document,
  ) => _import(request, document: document);

  Future<Map<String, Object?>> importDocumentBytes(
    Map<String, Object?> request,
    Uint8List documentBytes,
  ) => _import(request, documentBytes: documentBytes);

  Future<Map<String, Object?>> importDocumentLines(
    Map<String, Object?> request,
    List<String> lines,
  ) => _import(request, lines: lines);

  Future<Map<String, Object?>> _import(
    Map<String, Object?> request, {
    String? document,
    Uint8List? documentBytes,
    List<String>? lines,
  }) async {
    final transfer = await _newTransfer();
    final documentFile = File(transfer.documentPath);
    final resultFile = File(transfer.resultPath);
    try {
      if (lines != null) {
        final sink = documentFile.openWrite();
        try {
          final buffer = StringBuffer();
          var pending = 0;
          for (final line in lines) {
            buffer.write(line);
            buffer.write('\n');
            pending += line.length + 1;
            if (pending >= _largeDocumentChars) {
              sink.write(buffer.toString());
              buffer.clear();
              pending = 0;
            }
          }
          if (buffer.isNotEmpty) sink.write(buffer.toString());
          await sink.flush();
        } finally {
          await sink.close();
        }
      } else if (documentBytes != null) {
        await documentFile.writeAsBytes(documentBytes, flush: true);
      } else {
        final text = document ?? '';
        if (text.length >= _largeDocumentChars) {
          final path = documentFile.path;
          await Isolate.run(
            () => File(path).writeAsStringSync(text, flush: true),
          );
        } else {
          await documentFile.writeAsString(text, flush: true);
        }
      }
      final payload = Map<String, Object?>.of(request)
        ..['documentPath'] = transfer.documentPath
        ..['resultPath'] = transfer.resultPath;
      await _channel.invokeMethod<String>('import', {
        'request': jsonEncode(payload),
        'resultPath': transfer.resultPath,
      });
      final decoded = await _readResult(resultFile);
      if (decoded is! Map) {
        throw const RuleImportException(
          'native rule import returned a non-object result',
        );
      }
      return decoded.cast<String, Object?>();
    } on PlatformException catch (error) {
      throw RuleImportException(
        presentNativeError(error, domain: 'RU', source: 'rule_import'),
      );
    } on FileSystemException catch (error) {
      throw RuleImportException(
        presentNativeError(error, domain: 'RU', source: 'rule_import_file'),
      );
    } on FormatException catch (error) {
      throw RuleImportException('invalid native rule import result: $error');
    } finally {
      await _delete(documentFile);
      await _delete(resultFile);
    }
  }

  Future<Object?> _readResult(File resultFile) async {
    final length = await resultFile.length();
    if (length >= _largeResultBytes) {
      final path = resultFile.path;
      return Isolate.run(() => _decodeResultFile(path));
    }
    return jsonDecode(await resultFile.readAsString());
  }

  static Object? _decodeResultFile(String path) =>
      jsonDecode(File(path).readAsStringSync());

  Future<_Transfer> _newTransfer() async {
    final raw = await _channel.invokeMapMethod<String, Object?>('newTransfer');
    final documentPath = raw?['documentPath'] as String?;
    final resultPath = raw?['resultPath'] as String?;
    if (documentPath == null || resultPath == null) {
      throw const RuleImportException(
        'rule import channel returned no transfer paths',
      );
    }
    return _Transfer(documentPath: documentPath, resultPath: resultPath);
  }

  static Future<void> _delete(File file) async {
    try {
      if (await file.exists()) {
        await file.delete();
      }
    } catch (_) {}
  }
}

class _Transfer {
  const _Transfer({required this.documentPath, required this.resultPath});

  final String documentPath;
  final String resultPath;
}
