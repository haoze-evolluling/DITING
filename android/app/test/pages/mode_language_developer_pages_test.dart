import 'dart:convert';

import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/developer_settings_bridge.dart';
import 'package:diting_android/data/native/language_settings_bridge.dart';
import 'package:diting_android/data/native/mode_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/mode/mode_onboarding_page.dart';
import 'package:diting_android/pages/mode/mode_select_page.dart';
import 'package:diting_android/pages/system/developer_page.dart';
import 'package:diting_android/pages/system/language_settings_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Widget home}) {
  final container = ProviderContainer(
    overrides: [
      legacyPrefsStoreProvider.overrideWithValue(MemoryLegacyPrefsStore()),
    ],
  );
  addTearDown(container.dispose);
  return UncontrolledProviderScope(
    container: container,
    child: MaterialApp(
      theme: buildAppTheme(
        const AppThemeSpec(seedColor: Color(0xFF007AFF), brightness: Brightness.light),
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

List<MethodCall> _mockChannel(WidgetTester tester, String name) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    MethodChannel(name),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      MethodChannel(name),
      null,
    );
  });
  return calls;
}

Future<List<MethodCall>> _invokeOpen(
  WidgetTester tester, {
  required String channel,
  required Future<void> Function(BuildContext context) open,
}) async {
  tester.view.physicalSize = const Size(400, 900);
  tester.view.devicePixelRatio = 1;
  tester.view.padding = const FakeViewPadding(top: 24);
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
  });
  final calls = _mockChannel(tester, channel);
  await tester.pumpWidget(
    _app(
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () => open(context),
          child: const Text('open'),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
  return calls;
}

void main() {
  testWidgets('mode select snapshot carries modes and onboarding payload', (tester) async {
    final calls = await _invokeOpen(
      tester,
      channel: ModePagesBridge.channelName,
      open: (context) => openModeSelect(context, showBack: true),
    );
    expect(calls, hasLength(1));
    expect(calls.single.method, 'openModeSelect');
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], '选择工作模式');
    expect(payload['continueLabel'], '继续');
    expect(payload['showBack'], true);
    expect(payload['textScale'], 1.0);
    final modes = (jsonDecode(payload['modes']! as String) as List).cast<Map>();
    expect(modes.map((m) => m['key']), ['normal', 'express', 'server']);
    expect(modes.first['title'], '普通模式');
    expect((modes.first['features'] as List).length, 4);
    final onboarding = jsonDecode(payload['onboardingPayload']! as String) as Map;
    expect(onboarding['title'], '引导');
    expect((jsonDecode(onboarding['modes'] as String) as List).length, 3);
  });

  testWidgets('mode onboarding snapshot carries localised strings', (tester) async {
    final calls = await _invokeOpen(
      tester,
      channel: ModePagesBridge.channelName,
      open: (context) => openModeOnboarding(context),
    );
    expect(calls, hasLength(1));
    expect(calls.single.method, 'openModeOnboarding');
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], '引导');
    expect(payload['next'], '下一步');
    expect(payload['permGrantedCountTemplate'], contains('{granted}'));
    expect(payload['permGrantedCountTemplate'], contains('{total}'));
    expect(payload['tipIndexTemplate'], contains('{index}'));
    final modes = (jsonDecode(payload['modes']! as String) as List).cast<Map>();
    expect(modes.map((m) => m['key']), ['normal', 'express', 'server']);
    expect(modes[2]['hasVpn'], false);
    expect((modes[0]['tips'] as List).length, 3);
  });

  testWidgets('language settings snapshot carries zh and en strings', (tester) async {
    final calls = await _invokeOpen(
      tester,
      channel: LanguageSettingsBridge.channelName,
      open: openLanguageSettings,
    );
    expect(calls, hasLength(1));
    expect(calls.single.method, 'open');
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['showBack'], true);
    final zh = jsonDecode(payload['stringsZh']! as String) as Map;
    final en = jsonDecode(payload['stringsEn']! as String) as Map;
    expect(zh['title'], '语言设置');
    expect(zh['optionSystem'], '跟随系统');
    expect(en['title'], 'Language');
    expect(en['optionEnglish'], 'English');
  });

  testWidgets('developer snapshot carries strings and action list', (tester) async {
    final calls = await _invokeOpen(
      tester,
      channel: DeveloperSettingsBridge.channelName,
      open: openDeveloperSettings,
    );
    expect(calls, hasLength(1));
    expect(calls.single.method, 'open');
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], '开发者选项');
    expect(payload['storageFilesTemplate'], contains('7 个数据库'));
    expect(payload['storageFilesTemplate'], contains('{kb}'));
    expect(payload['confirmBodyTemplate'], contains('{action}'));
    final actions = (jsonDecode(payload['actions']! as String) as List).cast<Map>();
    expect(actions.map((a) => a['key']), [
      'stressLogs',
      'reportError',
      'clearAllData',
      'vacuum',
    ]);
    expect(actions[2]['destructive'], true);
    expect(actions[1]['destructive'], false);
  });

  testWidgets('developer bridge handles perform calls from native', (tester) async {
    const channel = MethodChannel(DeveloperSettingsBridge.channelName);
    final bridge = DeveloperSettingsBridge(channel: channel);
    String? requested;
    bridge.listenActions((action) async {
      requested = action;
      return 'done:$action';
    });
    final messenger = tester.binding.defaultBinaryMessenger;
    Object? reply;
    await messenger.handlePlatformMessage(
      DeveloperSettingsBridge.channelName,
      const StandardMethodCodec()
          .encodeMethodCall(const MethodCall('perform', {'action': 'vacuum'})),
      (data) {
        reply = const StandardMethodCodec().decodeEnvelope(data!);
      },
    );
    await tester.pump();
    expect(requested, 'vacuum');
    expect(reply, 'done:vacuum');
  });
}
