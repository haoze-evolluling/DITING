import 'dart:convert';

import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/network_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/network/connection_monitor_page.dart';
import 'package:diting_android/pages/network/connection_rate_limit_page.dart';
import 'package:diting_android/pages/network/privacy_suite_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Widget home, MemoryLegacyPrefsStore? store}) {
  final container = ProviderContainer(
    overrides: [
      legacyPrefsStoreProvider.overrideWithValue(store ?? MemoryLegacyPrefsStore()),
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
  MemoryLegacyPrefsStore? store,
}) async {
  tester.view.physicalSize = const Size(400, 900);
  tester.view.devicePixelRatio = 1;
  tester.view.padding = const FakeViewPadding(top: 24);
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
  });
  await tester.pumpWidget(_app(home: home, store: store));
  await tester.pumpAndSettle();
}

List<MethodCall> _mockChannel(WidgetTester tester) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    const MethodChannel(NetworkPagesBridge.channelName),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel(NetworkPagesBridge.channelName),
      null,
    );
  });
  return calls;
}

Future<Map<String, Object?>> _openAndCapture(
  WidgetTester tester,
  Future<void> Function(BuildContext) open, {
  MemoryLegacyPrefsStore? store,
}) async {
  final calls = _mockChannel(tester);
  await _pumpPage(
    tester,
    store: store,
    home: Builder(
      builder: (context) => TextButton(
        onPressed: () => open(context),
        child: const Text('open'),
      ),
    ),
  );
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
  expect(calls, hasLength(1));
  return (calls.single.arguments as Map).cast<String, Object?>();
}

void main() {
  testWidgets('opening privacy suite sends localised strings and method', (
    tester,
  ) async {
    final calls = _mockChannel(tester);
    await _pumpPage(
      tester,
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () => openPrivacySuite(context),
          child: const Text('open'),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    expect(calls.single.method, equals('openPrivacy'));
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], equals('隐私保护'));
    expect(payload['section'], equals('DNS 隐私'));
    expect(payload['blockHttpsSvcb'], equals('阻断 HTTPS / SVCB 记录'));
    expect(payload['rebinding'], equals('DNS 重绑定保护'));
    expect(payload['textScale'], equals(1.0));
    expect(payload['showBack'], equals(true));
    expect(payload['locale'], equals('zh'));
  });

  testWidgets('opening rate limit sends localised strings and presets', (
    tester,
  ) async {
    final calls = _mockChannel(tester);
    await _pumpPage(
      tester,
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () => openConnectionRateLimit(context),
          child: const Text('open'),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    expect(calls.single.method, equals('openRateLimit'));
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], equals('连接限速'));
    expect(payload['sectionSwitch'], equals('限速开关'));
    expect(payload['sectionParameters'], equals('速率与突发'));
    expect(payload['enable'], equals('启用连接限速'));
    expect(payload['rate'], equals('每秒请求数'));
    expect(payload['burst'], equals('突发上限'));
    expect(payload['notifModeSingle'], equals('单一服务'));
    expect(payload['notifModeSmart'], equals('智能选择'));
    expect(payload['notifModeParallel'], equals('最快响应'));
    expect(payload['notifModeBackup'], equals('依次尝试'));
    expect(payload['notifRunningModeTemplate'], equals('运行中 · [{mode}] {count} 个服务商'));
    expect(payload['notifRunningProviderTemplate'], equals('运行中 · {name}'));
    expect(payload['stateRunning'], equals('运行中'));
    expect(payload['noticeError'], equals('错误'));
    expect(payload['gotIt'], equals('知道了'));
    final providers = jsonDecode(payload['presetProviders'] as String) as List;
    expect(providers.first['id'], equals('preset_alidns_dns'));
    expect(providers.first['name'], equals('阿里云'));
    expect(providers.any((item) => item['id'] == 'preset_cloudflare_doh'), isTrue);
    final bootstrap = jsonDecode(payload['presetBootstrap'] as String) as List;
    expect(bootstrap.first['id'], equals('preset_alidns'));
    expect(bootstrap.first['ip'], equals('223.5.5.5'));
  });

  testWidgets('opening connection monitor sends localised strings and template', (
    tester,
  ) async {
    final calls = _mockChannel(tester);
    await _pumpPage(
      tester,
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () => openConnectionMonitor(context),
          child: const Text('open'),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    expect(calls.single.method, equals('openConnectionMonitor'));
    final payload = (calls.single.arguments as Map).cast<String, Object?>();
    expect(payload['title'], equals('连接监控'));
    expect(payload['liveTab'], equals('实时连接'));
    expect(payload['insightsTab'], equals('应用洞察'));
    expect(payload['refresh'], equals('刷新'));
    expect(payload['appsSection'], equals('应用'));
    expect(payload['reports'], equals('应用报告卡'));
    expect(payload['noDomains'], equals('暂无域名'));
    expect(payload['statTemplate'], equals('{connections} 连接 · {blocked} 拦截 · {bytes}'));
    expect(payload['statusActive'], equals('活跃'));
    expect(payload['statusFailed'], equals('已拦截'));
    expect(payload['statusClosed'], equals('已结束'));
  });

  testWidgets('all three pages forward the live color scheme', (tester) async {
    final scheme = buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ).colorScheme;
    final payloads = [
      await _openAndCapture(tester, openPrivacySuite),
      await _openAndCapture(tester, openConnectionRateLimit),
      await _openAndCapture(tester, openConnectionMonitor),
    ];
    for (final payload in payloads) {
      expect(payload['pageColor'], equals(SurfaceLevel.page.colorOf(scheme).toARGB32()));
      expect(payload['cardColor'], equals(SurfaceLevel.card.colorOf(scheme).toARGB32()));
      expect(payload['insetColor'], equals(SurfaceLevel.inset.colorOf(scheme).toARGB32()));
      expect(payload['onSurface'], equals(scheme.onSurface.toARGB32()));
      expect(payload['onSurfaceVariant'], equals(scheme.onSurfaceVariant.toARGB32()));
      expect(payload['primary'], equals(scheme.primary.toARGB32()));
      expect(payload['topInset'], equals(24.0));
      expect(payload['listTopPadding'], equals(96.0));
    }
  });
}
