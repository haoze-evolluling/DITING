import 'dart:convert';

import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/hidden_features_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/feature_hub/hidden_features_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Widget home, MemoryLegacyPrefsStore? store}) {
  final container = ProviderContainer(
    overrides: [
      legacyPrefsStoreProvider.overrideWithValue(
        store ?? MemoryLegacyPrefsStore(),
      ),
    ],
  );
  addTearDown(container.dispose);
  return UncontrolledProviderScope(
    container: container,
    child: MaterialApp(
      theme: buildAppTheme(
        const AppThemeSpec(
          seedColor: Color(0xFF007AFF),
          brightness: Brightness.light,
        ),
      ),
      localizationsDelegates: const [
        AppUiLocalizations.delegate,
        AppL10n.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: AppL10n.supportedLocales,
      locale: const Locale('zh'),
      builder: (context, child) =>
          AppScopes(textScale: 1, child: child ?? const SizedBox()),
      home: home,
    ),
  );
}

List<MethodCall> _mockChannel(WidgetTester tester) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    const MethodChannel(HiddenFeaturesBridge.channelName),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel(HiddenFeaturesBridge.channelName),
      null,
    );
  });
  return calls;
}

Future<Map<String, Object?>> _openAndCapture(
  WidgetTester tester, {
  String? workMode,
}) async {
  tester.view.physicalSize = const Size(400, 900);
  tester.view.devicePixelRatio = 1;
  tester.view.padding = const FakeViewPadding(top: 24);
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
  });
  final store = MemoryLegacyPrefsStore(
    workMode == null
        ? null
        : {
            'diting_settings': {'app_work_mode': workMode},
          },
  );
  final calls = _mockChannel(tester);
  await tester.pumpWidget(
    _app(
      store: store,
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () => openHiddenFeatures(context),
          child: const Text('open'),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
  expect(calls, hasLength(1));
  expect(calls.single.method, equals('open'));
  return (calls.single.arguments as Map).cast<String, Object?>();
}

List<Map<String, Object?>> _sections(Map<String, Object?> payload) {
  final raw = payload['sections'] as String;
  return (jsonDecode(raw) as List).cast<Map<String, Object?>>();
}

List<String> _sectionTitles(Map<String, Object?> payload) => [
  for (final section in _sections(payload)) section['title'] as String,
];

Set<String> _featureKeys(Map<String, Object?> payload) => {
  for (final section in _sections(payload))
    for (final item in (section['items'] as List).cast<Map<String, Object?>>())
      item['key'] as String,
};

void main() {
  testWidgets('opening hidden features sends localised snapshot and method', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester);
    expect(payload['title'], equals('隐藏功能'));
    expect(payload['reset'], equals('恢复全部显示'));
    expect(payload['showBack'], equals(true));
    expect(payload['topInset'], equals(24));
    expect(payload['listTopPadding'], equals(96));
    expect(payload['pageColor'], isA<int>());

    expect(_sectionTitles(payload), [
      'DNS 解析',
      '规则与控制',
      '应用与网络',
      '高级网络',
      '数据与维护',
      '界面与数据',
    ]);
    final keys = _featureKeys(payload);
    expect(keys, contains('provider_management'));
    expect(keys, contains('privacy_suite'));
    expect(keys, contains('flow_view'));
    expect(keys, contains('outbound_proxy'));
    expect(keys, contains('app_info'));
    expect(keys, isNot(contains('server_settings')));

    final first = _sections(payload).first;
    final firstItem = (first['items'] as List)
        .cast<Map<String, Object?>>()
        .first;
    expect(firstItem['key'], equals('provider_management'));
    expect(firstItem['title'], equals('解析服务商'));
    expect(firstItem['glyph'], equals('upstream'));

    final seedKeys = (jsonDecode(payload['simpleSeedKeys'] as String) as List)
        .cast<String>()
        .toSet();
    expect(seedKeys, hasLength(12));
    expect(seedKeys, contains('flow_view'));
    expect(seedKeys, contains('foreground_behavior'));
    expect(seedKeys, isNot(contains('provider_management')));
  });

  testWidgets('express mode excludes tunnel-only and server cards', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester, workMode: 'express');
    final keys = _featureKeys(payload);
    expect(keys, isNot(contains('app_rules')));
    expect(keys, isNot(contains('flow_view')));
    expect(keys, isNot(contains('https_inspection')));
    expect(keys, isNot(contains('outbound_proxy')));
    expect(keys, isNot(contains('server_settings')));
    expect(keys, contains('network_tools'));
    expect(keys, contains('appearance'));
    expect(_sectionTitles(payload), isNot(contains('高级网络')));
  });

  testWidgets('server mode includes server settings card', (tester) async {
    final payload = await _openAndCapture(tester, workMode: 'server');
    final keys = _featureKeys(payload);
    expect(keys, contains('server_settings'));
    expect(keys, isNot(contains('flow_view')));
    expect(keys, isNot(contains('outbound_proxy')));
  });
}
