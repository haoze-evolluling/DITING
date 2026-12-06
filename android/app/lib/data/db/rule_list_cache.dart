library;

import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:path/path.dart' as p;

const _cacheMagic = 0x31435244;
const _pageMagic = 0x45474150;
const _footerMagic = 0x444E4544;
const _cacheFormat = 1;
const _headerLength = 24;
const _recordHeaderLength = 16;
const _maxPayloadLength = 64 << 20;

int _kindCode(RuleKind kind) => switch (kind) {
  RuleKind.block => 0,
  RuleKind.allow => 1,
  RuleKind.rewrite => 2,
};

String _kindName(RuleKind kind) => switch (kind) {
  RuleKind.block => 'block',
  RuleKind.allow => 'allow',
  RuleKind.rewrite => 'rewrite',
};

String _pathKey(String path) {
  final bytes = utf8.encode(path);
  var hash = 0x811c9dc5;
  for (final byte in bytes) {
    hash ^= byte;
    hash = (hash * 0x01000193) & 0xFFFFFFFF;
  }
  return '${hash.toRadixString(16).padLeft(8, '0')}-${bytes.length}';
}

class RuleListCachePage {
  const RuleListCachePage({
    required this.rules,
    required this.lastId,
    required this.more,
  });

  final List<MockRule> rules;
  final int lastId;
  final bool more;
}

class RuleListCache {
  RuleListCache(this.repository);

  final RuleRepository repository;

  bool get enabled => repository.sourceFile != null;

  String get _directory => p.join(
    p.dirname(p.dirname(repository.databasePath)),
    'cache',
    'rule_list_cache',
  );

  String pathFor(RuleKind kind) => p.join(
    _directory,
    '${_pathKey(repository.databasePath)}.${_kindName(kind)}.rulescache',
  );

  Future<RuleListCacheReader?> openReader(
    RuleKind kind, {
    required int instance,
    required int pageSize,
    required Map<int, String> subscriptions,
  }) async {
    if (!enabled) return null;
    final file = File(pathFor(kind));
    if (!await file.exists()) return null;
    RandomAccessFile? handle;
    try {
      handle = await file.open(mode: FileMode.read);
      final header = await handle.read(_headerLength);
      if (header.length != _headerLength) {
        await handle.close();
        return null;
      }
      final data = ByteData.sublistView(header);
      if (data.getUint32(0, Endian.little) != _cacheMagic ||
          data.getUint16(4, Endian.little) != _cacheFormat ||
          data.getUint8(6) != _kindCode(kind) ||
          data.getInt64(8, Endian.little) != instance ||
          data.getUint32(16, Endian.little) != StorageContract.schemaVersion ||
          data.getUint32(20, Endian.little) != pageSize) {
        await handle.close();
        return null;
      }
      return RuleListCacheReader._(kind, handle, subscriptions);
    } catch (_) {
      await handle?.close();
      return null;
    }
  }

  Future<RuleListCacheWriter?> openWriter(
    RuleKind kind, {
    required int instance,
    required int pageSize,
    required int truncateAt,
    required Map<String, int> subscriptionIds,
  }) async {
    if (!enabled) return null;
    final file = File(pathFor(kind));
    RandomAccessFile? handle;
    try {
      await Directory(_directory).create(recursive: true);
      if (truncateAt <= 0) {
        handle = await file.open(mode: FileMode.write);
        await handle.writeFrom(
          _header(kind, instance: instance, pageSize: pageSize),
        );
      } else {
        handle = await file.open(mode: FileMode.append);
        final length = await handle.length();
        if (length < truncateAt) {
          await handle.close();
          handle = await file.open(mode: FileMode.write);
          await handle.writeFrom(
            _header(kind, instance: instance, pageSize: pageSize),
          );
        } else {
          await handle.truncate(truncateAt);
          await handle.setPosition(truncateAt);
        }
      }
      return RuleListCacheWriter._(handle, subscriptionIds);
    } catch (_) {
      await handle?.close();
      return null;
    }
  }

  Future<bool> deleteAll() async {
    var deleted = true;
    for (final kind in RuleKind.values) {
      if (!await _delete(pathFor(kind))) deleted = false;
    }
    return deleted;
  }

  Future<bool> deleteKind(RuleKind kind) => _delete(pathFor(kind));

  static Future<bool> _delete(String path) async {
    try {
      final file = File(path);
      if (await file.exists()) await file.delete();
      return true;
    } catch (_) {
      return false;
    }
  }

  static Uint8List _header(
    RuleKind kind, {
    required int instance,
    required int pageSize,
  }) {
    final bytes = Uint8List(_headerLength);
    final data = ByteData.sublistView(bytes);
    data.setUint32(0, _cacheMagic, Endian.little);
    data.setUint16(4, _cacheFormat, Endian.little);
    data.setUint8(6, _kindCode(kind));
    data.setUint8(7, 0);
    data.setInt64(8, instance, Endian.little);
    data.setUint32(16, StorageContract.schemaVersion, Endian.little);
    data.setUint32(20, pageSize, Endian.little);
    return bytes;
  }
}

class RuleListCacheReader {
  RuleListCacheReader._(this._kind, this._handle, this._subscriptions)
    : validEnd = _headerLength;

  final RuleKind _kind;
  final RandomAccessFile _handle;
  final Map<int, String> _subscriptions;

  bool complete = false;

  int validEnd;

  int? lastId;

  bool _closed = false;

  Future<RuleListCachePage?> nextPage() async {
    if (_closed || complete) return null;
    try {
      final header = await _handle.read(_recordHeaderLength);
      if (header.length != _recordHeaderLength) return null;
      final data = ByteData.sublistView(header);
      final magic = data.getUint32(0, Endian.little);
      if (magic == _footerMagic) {
        complete = true;
        return null;
      }
      if (magic != _pageMagic) return null;
      final payloadLength = data.getUint32(4, Endian.little);
      if (payloadLength > _maxPayloadLength) return null;
      final pageLastId = data.getInt64(8, Endian.little);
      final body = await _handle.read(payloadLength + 4);
      if (body.length != payloadLength + 4) return null;
      final view = ByteData.sublistView(body);
      final checksum = view.getUint32(payloadLength, Endian.little);
      final payload = Uint8List.sublistView(body, 0, payloadLength);
      if (_checksum(payload) != checksum) return null;
      final decoded = _decodePage(payload, pageLastId);
      if (decoded == null) return null;
      lastId = pageLastId;
      validEnd = await _handle.position();
      if (!decoded.more) complete = true;
      return decoded;
    } catch (_) {
      return null;
    }
  }

  RuleListCachePage? _decodePage(Uint8List payload, int pageLastId) {
    if (payload.isEmpty) return null;
    final flags = payload[0];
    final more = flags & 1 == 1;
    final reader = _PayloadReader(payload, 1);
    final rules = <MockRule>[];
    try {
      while (reader.hasRemaining) {
        final rule = _readRule(reader);
        if (rule == null) return null;
        rules.add(rule);
      }
    } on FormatException {
      return null;
    } on RangeError {
      return null;
    }
    return RuleListCachePage(rules: rules, lastId: pageLastId, more: more);
  }

  MockRule? _readRule(_PayloadReader reader) {
    final flags = reader.u8();
    final source = switch (flags & 0x03) {
      1 => RuleSource.subscription,
      2 => RuleSource.preset,
      _ => RuleSource.user,
    };
    final id = reader.i64();
    final subscriptionId = source == RuleSource.subscription
        ? reader.i64()
        : -1;
    final pattern = reader.string();
    final group = flags & 0x20 != 0 ? reader.string() : null;
    final target = flags & 0x40 != 0 ? reader.string() : null;
    final appScope = flags & 0x80 != 0 ? reader.string() : null;
    return MockRule(
      id: '$id',
      pattern: pattern,
      kind: _kind,
      source: source,
      enabled: flags & 0x04 != 0,
      important: flags & 0x08 != 0,
      group: group,
      subscriptionName: subscriptionId >= 0
          ? _subscriptions[subscriptionId]
          : null,
      target: target,
      appScope: appScope,
      appInverted: flags & 0x10 != 0,
    );
  }

  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    try {
      await _handle.close();
    } catch (_) {}
  }
}

class RuleListCacheWriter {
  RuleListCacheWriter._(this._handle, this._subscriptionIds);

  final RandomAccessFile _handle;
  final Map<String, int> _subscriptionIds;

  bool _closed = false;

  Future<void> addPage({
    required List<MockRule> rules,
    required int lastId,
    required bool more,
  }) async {
    if (_closed) return;
    final payload = _encodePage(
      rules,
      more: more,
      subscriptionIds: _subscriptionIds,
    );
    final header = Uint8List(_recordHeaderLength);
    final data = ByteData.sublistView(header);
    data.setUint32(0, _pageMagic, Endian.little);
    data.setUint32(4, payload.length, Endian.little);
    data.setInt64(8, lastId, Endian.little);
    final checksum = Uint8List(4);
    ByteData.sublistView(checksum)
        .setUint32(0, _checksum(payload), Endian.little);
    await _handle.writeFrom(header);
    await _handle.writeFrom(payload);
    await _handle.writeFrom(checksum);
  }

  Future<void> finish() async {
    if (_closed) return;
    final footer = Uint8List(_recordHeaderLength);
    ByteData.sublistView(footer).setUint32(0, _footerMagic, Endian.little);
    await _handle.writeFrom(footer);
    await _handle.flush();
  }

  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    try {
      await _handle.flush();
    } catch (_) {}
    try {
      await _handle.close();
    } catch (_) {}
  }
}

Uint8List _encodePage(
  List<MockRule> rules, {
  required bool more,
  required Map<String, int> subscriptionIds,
}) {
  final writer = _PayloadWriter(16 + rules.length * 48);
  writer.u8(more ? 1 : 0);
  for (final rule in rules) {
    var flags = switch (rule.source) {
      RuleSource.user => 0,
      RuleSource.subscription => 1,
      RuleSource.preset => 2,
    };
    if (rule.enabled) flags |= 0x04;
    if (rule.important) flags |= 0x08;
    if (rule.appInverted) flags |= 0x10;
    if (rule.group != null) flags |= 0x20;
    if (rule.target != null) flags |= 0x40;
    if (rule.appScope != null) flags |= 0x80;
    writer.u8(flags);
    writer.i64(int.tryParse(rule.id) ?? 0);
    if (rule.source == RuleSource.subscription) {
      writer.i64(
        rule.subscriptionName == null
            ? -1
            : subscriptionIds[rule.subscriptionName] ?? -1,
      );
    }
    writer.string(rule.pattern);
    if (rule.group != null) writer.string(rule.group!);
    if (rule.target != null) writer.string(rule.target!);
    if (rule.appScope != null) writer.string(rule.appScope!);
  }
  return writer.take();
}

int _checksum(Uint8List bytes) {
  var hash = 0x811c9dc5;
  for (final byte in bytes) {
    hash ^= byte;
    hash = (hash * 0x01000193) & 0xFFFFFFFF;
  }
  return hash;
}

class _PayloadWriter {
  _PayloadWriter(int capacity)
    : _bytes = Uint8List(capacity < 64 ? 64 : capacity);

  Uint8List _bytes;
  int _length = 0;

  void u8(int value) {
    _reserve(1);
    _bytes[_length++] = value & 0xFF;
  }

  void i64(int value) {
    _reserve(8);
    ByteData.sublistView(_bytes).setInt64(_length, value, Endian.little);
    _length += 8;
  }

  void string(String value) {
    final bytes = utf8.encode(value);
    _reserve(4 + bytes.length);
    ByteData.sublistView(_bytes)
        .setUint32(_length, bytes.length, Endian.little);
    _length += 4;
    _bytes.setRange(_length, _length + bytes.length, bytes);
    _length += bytes.length;
  }

  Uint8List take() => Uint8List.sublistView(_bytes, 0, _length);

  void _reserve(int extra) {
    if (_length + extra <= _bytes.length) return;
    var size = _bytes.length * 2;
    while (size < _length + extra) {
      size *= 2;
    }
    _bytes = Uint8List(size)..setRange(0, _length, _bytes);
  }
}

class _PayloadReader {
  _PayloadReader(this._bytes, this._offset);

  final Uint8List _bytes;
  int _offset;

  bool get hasRemaining => _offset < _bytes.length;

  int u8() {
    _require(1);
    return _bytes[_offset++];
  }

  int i64() {
    _require(8);
    final value = ByteData.sublistView(_bytes).getInt64(_offset, Endian.little);
    _offset += 8;
    return value;
  }

  String string() {
    _require(4);
    final length = ByteData.sublistView(_bytes)
        .getUint32(_offset, Endian.little);
    _offset += 4;
    _require(length);
    final value = _decodeString(_bytes, _offset, length);
    _offset += length;
    return value;
  }

  void _require(int length) {
    if (_offset + length > _bytes.length) {
      throw const FormatException('truncated cache payload');
    }
  }
}

String _decodeString(Uint8List bytes, int offset, int length) {
  var ascii = true;
  for (var index = offset; index < offset + length; index++) {
    if (bytes[index] >= 0x80) {
      ascii = false;
      break;
    }
  }
  if (ascii) {
    return String.fromCharCodes(bytes, offset, offset + length);
  }
  return utf8.decode(Uint8List.sublistView(bytes, offset, offset + length));
}
