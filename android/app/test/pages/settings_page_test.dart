import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/other_settings_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/settings/settings_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Widget home, Brightness bright = Brightness.light}) {
  final store = MemoryLegacyPrefsStore();
  final container = ProviderContainer(
    overrides: [legacyPrefsStoreProvider.overrideWithValue(store)],
  );
  addTearDown(container.dispose);
  return UncontrolledProviderScope(
    container: container,
    child: MaterialApp(
      theme: buildAppTheme(
        AppThemeSpec(
          seedColor: const Color(0xFF007AFF),
          brightness: bright,
        ),
      ),
      localizationsDelegates: const [
        AppUiLocalizations.delegate,
        AppL10n.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: AppL10n.supportedLocales,
      locale: const Locale('zh'),
      builder: (context, child) => AppScopes(
        textScale: 1,
        child: child ?? const SizedBox(),
      ),
      home: home,
    ),
  );
}

Future<void> _pumpPage(
  WidgetTester tester, {
  required Widget home,
  Brightness bright = Brightness.light,
}) async {
  tester.view.physicalSize = const Size(400, 900);
  tester.view.devicePixelRatio = 1;
  tester.view.padding = const FakeViewPadding(top: 24);
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
  });
  await tester.pumpWidget(_app(home: home, bright: bright));
  await tester.pumpAndSettle();
}

/// 拦截 `open` 调用，取出下发给原生 Activity 的界面快照。
List<MethodCall> _mockChannel(WidgetTester tester) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    const MethodChannel(otherSettingsChannelName),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel(otherSettingsChannelName),
      null,
    );
  });
  return calls;
}

Future<Map<String, Object?>> _openAndCapture(
  WidgetTester tester, {
  Brightness bright = Brightness.light,
}) async {
  final calls = _mockChannel(tester);
  await _pumpPage(
    tester,
    bright: bright,
    home: Builder(
      builder: (context) => TextButton(
        onPressed: () => openOtherSettings(context),
        child: const Text('open'),
      ),
    ),
  );
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
  expect(calls, hasLength(1));
  expect(calls.single.method, equals('open'));
  return (calls.single.arguments as Map).cast<String, Object?>();
}

void main() {
  testWidgets('opening other settings sends the localised strings', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester);
    expect(payload['title'], equals('其他设置'));
    expect(payload['devOptions'], equals('开发者选项'));
    expect(payload['runSection'], equals('运行设置'));
    expect(payload['workMode'], equals('运行模式'));
    expect(payload['guide'], equals('使用向导'));
    expect(payload['systemSection'], equals('应用与系统'));
    expect(payload['language'], equals('语言设置'));
    expect(payload['textScale'], equals(1.0));
    expect(payload['fontFamily'], isNull);
    expect(payload['fontPath'], isNull);
  });

  testWidgets('opening other settings sends the live color scheme', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester);
    final scheme = buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ).colorScheme;
    expect(
      payload['pageColor'],
      equals(SurfaceLevel.page.colorOf(scheme).toARGB32()),
    );
    expect(
      payload['cardColor'],
      equals(SurfaceLevel.card.colorOf(scheme).toARGB32()),
    );
    expect(
      payload['insetColor'],
      equals(SurfaceLevel.inset.colorOf(scheme).toARGB32()),
    );
    expect(payload['onSurface'], equals(scheme.onSurface.toARGB32()));
    expect(
      payload['onSurfaceVariant'],
      equals(scheme.onSurfaceVariant.toARGB32()),
    );
  });

  testWidgets('opening other settings sends the window insets', (tester) async {
    final payload = await _openAndCapture(tester);
    expect(payload['topInset'], equals(24.0));
    expect(payload['listTopPadding'], equals(96.0));
    expect(payload['bottomInset'], equals(DockInsetScope.pageBottomGap));
    expect(payload['showBack'], equals(false));
  });

  testWidgets('payload keys match the Compose contract', (tester) async {
    final payload = await _openAndCapture(tester);
    expect(
      payload.keys.toSet(),
      equals({
        'title',
        'devOptions',
        'runSection',
        'workMode',
        'guide',
        'systemSection',
        'language',
        'pageColor',
        'cardColor',
        'insetColor',
        'onSurface',
        'onSurfaceVariant',
        'textScale',
        'topInset',
        'listTopPadding',
        'bottomInset',
        'showBack',
        'fontFamily',
        'fontPath',
      }),
    );
  });

  test('bridge forwards routes coming from the native activity', () async {
    const channel = MethodChannel(otherSettingsChannelName);
    final received = <String>[];
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(channel, (call) async {
      if (call.method == 'consumeInitialRoute') {
        return '/mode/select';
      }
      return null;
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    final bridge = OtherSettingsBridge();
    bridge.listen(received.add);
    expect(await bridge.consumeInitialRoute(), equals('/mode/select'));

    // 模拟原生侧下发路由。
    await messenger.handlePlatformMessage(
      otherSettingsChannelName,
      const StandardMethodCodec().encodeMethodCall(
        const MethodCall('onRoute', '/settings/language'),
      ),
      (_) {},
    );
    expect(received, equals(['/settings/language']));
  });
}
