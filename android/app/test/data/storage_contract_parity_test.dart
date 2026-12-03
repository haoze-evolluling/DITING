import 'dart:io';

import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/prefs/config_resource_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  final storageKt = _kotlinObjectSource('StorageContract');
  final datasetKt = _kotlinFile('core/rule/RuleDataset.kt').readAsStringSync();
  final prefsBridgeKt = _kotlinFile('platform/LegacyPrefsBridge.kt')
      .readAsStringSync();

  test('库名常量与 Kotlin StorageContract 一致', () {
    final kotlin = _constants(storageKt);
    final expected = {
      'NORMAL_RULES': StorageContract.normalRulesDatabase,
      'NORMAL_LOGS': StorageContract.normalLogsDatabase,
      'EXPRESS_RULES': StorageContract.expressRulesDatabase,
      'EXPRESS_LOGS': StorageContract.expressLogsDatabase,
      'SERVER_RULES': StorageContract.serverRulesDatabase,
      'SERVER_LOGS': StorageContract.serverLogsDatabase,
      'GLOBAL': StorageContract.globalDatabase,
    };
    expect(kotlin, expected);
  });

  test('各模式偏好容器与 Kotlin RuleDataset 一致', () {
    final kotlin = _prefsNames(datasetKt);
    final expected = {
      'NORMAL': LegacySettings.uiContainer,
      'EXPRESS': LegacySettings.expressContainer,
      'SERVER': LegacySettings.serverContainer,
    };
    expect(kotlin, expected);
  });

  test('原生共享偏好白名单覆盖 Dart 侧所有容器', () {
    final allowed = _containerNames(prefsBridgeKt);
    final required = {
      LegacySettings.uiContainer,
      LegacySettings.workModeContainer,
      LegacySettings.expressContainer,
      LegacySettings.expressRunningContainer,
      LegacySettings.serverContainer,
      LegacySettings.notificationContainer,
      ConfigResourceStore.container,
    };
    expect(allowed, containsAll(required));
  });
}

/// 按对象名在所有 Kotlin 源文件中定位，返回该对象的正文。
///
/// `StorageContract` 曾被合并进 `RuleSnapshotStore.kt`，因此不能依赖固定文件路径。
String _kotlinObjectSource(String objectName) {
  var directory = Directory.current;
  for (var depth = 0; depth < 6; depth++) {
    for (final prefix in const [
      'android/app/src',
      'android/app/android/app/src',
    ]) {
      final root = Directory(
        '${directory.path}/$prefix/main/kotlin/com/haoze/diting',
      );
      if (!root.existsSync()) continue;
      for (final file in root.listSync(recursive: true).whereType<File>()) {
        if (!file.path.endsWith('.kt')) continue;
        final source = file.readAsStringSync();
        if (RegExp('(^|\\n)\\s*object $objectName\\b').hasMatch(source)) {
          return _objectBlock(source, objectName);
        }
      }
    }
    directory = directory.parent;
  }
  throw StateError(
    'cannot locate object $objectName from ${Directory.current.path}',
  );
}

String _objectBlock(String source, String objectName) {
  final block = RegExp('object $objectName\\b[^{]*\\{([\\s\\S]*?)\\n\\}')
      .firstMatch(source)
      ?.group(1);
  if (block == null) {
    throw StateError('cannot parse object $objectName');
  }
  return block;
}

File _kotlinFile(String relative) {
  var directory = Directory.current;
  for (var depth = 0; depth < 6; depth++) {
    for (final prefix in const [
      'android/app/src',
      'android/app/android/app/src',
    ]) {
      final candidate = File(
        '${directory.path}/$prefix/main/kotlin/com/haoze/diting/$relative',
      );
      if (candidate.existsSync()) return candidate;
    }
    directory = directory.parent;
  }
  throw StateError('cannot locate $relative from ${Directory.current.path}');
}

Map<String, String> _constants(String source) {
  final pattern = RegExp(r'const val ([A-Z_]+) = "([^"]*)"');
  return {
    for (final match in pattern.allMatches(source))
      match.group(1)!: match.group(2)!,
  };
}

Map<String, String> _prefsNames(String source) {
  final pattern = RegExp(r'(NORMAL|EXPRESS|SERVER) -> "([^"]+)"');
  return {
    for (final match in pattern.allMatches(source))
      match.group(1)!: match.group(2)!,
  };
}

Set<String> _containerNames(String source) {
  final block = RegExp(r'val CONTAINERS = setOf\(([\s\S]*?)\)')
      .firstMatch(source)
      ?.group(1);
  if (block == null) {
    throw StateError('cannot parse CONTAINERS in LegacyPrefsBridge.kt');
  }
  return {
    for (final match in RegExp(r'"([^"]+)"').allMatches(block)) match.group(1)!,
  };
}
