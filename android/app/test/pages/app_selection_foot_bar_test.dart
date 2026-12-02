import 'dart:typed_data';

import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/rules/app_selection_pages.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';
import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  testWidgets('应用选择页用浮动底栏显示已选数量并保存', (tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);

    final store = MemoryLegacyPrefsStore();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          legacyPrefsStoreProvider.overrideWithValue(store),
          installedAppsSourceProvider.overrideWithValue(_TestAppsSource()),
        ],
        child: const AppHost(child: BlockedAppsPage()),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('尚未选择应用'), findsWidgets);
    expect(find.text('保存'), findsOneWidget);

    await tester.tap(find.text('地图'));
    await tester.pumpAndSettle();
    expect(find.text('已选择 1 个应用'), findsWidgets);

    await tester.tap(find.text('保存'));
    await tester.pumpAndSettle();
    expect(
      LegacySettings(store).blockedAppPackages,
      {'com.example.maps'},
    );
  });
}

class _TestAppsSource implements InstalledAppsSource {
  static const _apps = [
    InstalledApp(
      packageName: 'com.example.chat',
      label: 'Chat',
      isSystem: false,
      uid: 10102,
    ),
    InstalledApp(
      packageName: 'com.example.maps',
      label: '地图',
      isSystem: false,
      uid: 10101,
    ),
  ];

  @override
  Future<List<InstalledApp>> list() async => _apps;

  @override
  Future<Map<String, int>> resolveUids(Iterable<String> packages) async => {
    for (final app in _apps)
      if (packages.contains(app.packageName)) app.packageName: app.uid,
  };

  @override
  Future<bool> isSelf(String packageName) async => false;

  @override
  Future<Map<String, Uint8List>> loadIcons(Iterable<String> packages) async =>
      const {};
}
