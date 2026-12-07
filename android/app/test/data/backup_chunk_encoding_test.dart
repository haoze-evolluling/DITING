import 'dart:convert';

import 'package:diting_android/data/backup/backup_exporter.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  for (final boundaryOffset in [-1, 0, 1]) {
    test('备份分块在边界 $boundaryOffset 保留完整 Unicode 字符', () async {
      const marker = 'UNIQUE_SENTENCE_MARKER';
      final settings = LegacySettings(MemoryLegacyPrefsStore())
        ..setHomeSentences(running: marker, stopped: '停止');
      final source = BackupExportSource(settings: settings, database: null);
      const exporter = BackupExporter();
      const groups = {BackupGroup.appearance};
      final probe = await exporter.export(source, groups: groups);
      final prefixLength = probe.content.indexOf(marker);
      expect(prefixLength, greaterThanOrEqualTo(0));

      // Put the surrogate pair immediately before, at, or after the first
      // 64 KiB boundary. Encode each chunk separately like MethodChannel and
      // the Android file writer, which cannot join split surrogate pairs.
      final padding = 64 * 1024 + boundaryOffset - prefixLength;
      final sentence = '${'x' * padding}😀𠮷${'汉字🚀' * (32 * 1024)}结束';
      settings.setHomeSentences(running: sentence, stopped: '停止');
      final chunks = <String>[];
      await exporter.exportTo(
        (chunk) async => chunks.add(chunk),
        source,
        groups: groups,
      );
      expect(chunks.length, greaterThan(2));
      final fileText = utf8.decode([
        for (final chunk in chunks) ...utf8.encode(chunk),
      ]);
      final data = (jsonDecode(fileText) as Map)['data'] as Map;
      expect(
        (data['appearance'] as Map)['homeSentenceRunning'] == sentence,
        isTrue,
        reason: '分别编码每个分块后，恢复的配置应完整保留原始 Unicode 字符',
      );
    });
  }
}
