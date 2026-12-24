import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/https_inspection_page_bridge.dart';
import 'package:diting_android/pages/hub/network/http_inspection_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Widget home}) {
  final container = ProviderContainer();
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

Future<void> _pumpPage(WidgetTester tester, {required Widget home}) async {
  tester.view.physicalSize = const Size(400, 900);
  tester.view.devicePixelRatio = 1;
  tester.view.padding = const FakeViewPadding(top: 24);
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
    tester.view.resetPadding();
  });
  await tester.pumpWidget(_app(home: home));
  await tester.pumpAndSettle();
}

List<MethodCall> _mockChannel(WidgetTester tester) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    const MethodChannel(HttpsInspectionPageBridge.channelName),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel(HttpsInspectionPageBridge.channelName),
      null,
    );
  });
  return calls;
}

Future<Map<String, Object?>> _openAndCapture(
  WidgetTester tester, {
  String initialScreen = 'main',
}) async {
  final calls = _mockChannel(tester);
  await _pumpPage(
    tester,
    home: Builder(
      builder: (context) => TextButton(
        onPressed: () =>
            openHttpsInspection(context, initialScreen: initialScreen),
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
  testWidgets('opening https inspection sends the localised strings', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester);
    expect(payload['initialScreen'], equals('main'));
    expect(payload['title'], equals('HTTPS 检查'));
    expect(payload['groupStatus'], equals('检查状态'));
    expect(payload['groupSettings'], equals('检查设置'));
    expect(payload['enable'], equals('启用 HTTPS 检查'));
    expect(payload['caCert'], equals('CA 证书'));
    expect(payload['targetApps'], equals('目标应用'));
    expect(payload['selectedApps'], equals('已选择 {count} 个应用'));
    expect(payload['selectedHint'], equals('已选 {count} 个应用，其余直接转发'));
    expect(payload['hostScopePageTitle'], equals('域名范围'));
    expect(payload['bypassPageTitle'], equals('绕过规则'));
    expect(payload['advancedTitle'], equals('高级设置'));
    expect(payload['ruleCount'], equals('{count} 条规则'));
    expect(payload['bypassTitle'], equals('HTTPS 绕过规则（{count}）'));
    expect(payload['hostScopeTitle'], equals('检查域名范围（{count}）'));
    expect(payload['hostScopeAddTitle'], equals('添加域名范围规则'));
    expect(payload['hostScopeDuplicate'], equals('该规则已存在'));
    expect(payload['caTitle'], equals('CA 证书设置'));
    expect(payload['caRootStatus'], equals('根证书状态'));
    expect(payload['caRegenerateTitle'], equals('重新生成根证书？'));
    expect(payload['caGuideTitle'], equals('CA 证书指南'));
    expect(payload['caWhichAppsTitle'], equals('哪些应用能被检查'));
    expect(payload['caRiskTitle'], equals('卸载与风险'));
    expect(payload['blockHttp3'], equals('拦截 HTTP/3 (QUIC)'));
    expect(payload['blockDot'], equals('阻断加密 DNS (DoT)'));
    expect(payload['protocolSection'], equals('协议与兼容性'));
    expect(payload['bypassAddTitle'], equals('添加绕过域名'));
    expect(payload['bypassSuffix'], equals('域名后缀'));
    expect(payload['appsTitle'], equals('选择检查应用'));
    expect(payload['selectVisible'], equals('全选当前结果'));
    expect(payload['deselectVisible'], equals('取消当前结果'));
    expect(payload['appsCount'], equals('已选择 {selected} 个应用（可见 {visible}）'));
    expect(payload['noAppsAvailable'], equals('设备上没有可选的应用'));
    expect(payload['noMatch'], equals('未找到匹配应用'));
    expect(payload['search'], equals('搜索'));
    expect(payload['filterAll'], equals('全部应用'));
    expect(payload['sortLabelAsc'], equals('应用名称 A-Z'));
    expect(payload['cancel'], equals('取消'));
    expect(payload['later'], equals('稍后'));
    expect(payload['gotIt'], equals('知道了'));
    expect(payload['copy'], equals('复制'));
    expect(payload['close'], equals('关闭'));
    expect(payload['noticeInfo'], equals('提示'));
    expect(payload['noticeSuccess'], equals('成功'));
    expect(payload['noticeWarning'], equals('警告'));
    expect(payload['noticeError'], equals('错误'));
    expect(payload['caOperationError'], contains('SY99'));
    expect(payload['hostScopeMalformed'], contains('CF01'));
    expect(payload['hostScopeTransport'], contains('SY99'));
  });

  testWidgets('opening a subpage forwards the initial screen', (tester) async {
    final payload = await _openAndCapture(tester, initialScreen: 'caGuide');
    expect(payload['initialScreen'], equals('caGuide'));
  });

  testWidgets('payload carries the live chrome snapshot', (tester) async {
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
      payload['floatingColor'],
      equals(SurfaceLevel.floatingOf(scheme).colorOf(scheme).toARGB32()),
    );
    expect(payload['primary'], equals(scheme.primary.toARGB32()));
    expect(payload['brightnessDark'], equals(false));
    expect(payload['textScale'], equals(1.0));
    expect(payload['topInset'], equals(24.0));
    expect(payload['listTopPadding'], equals(96.0));
    expect(payload['showBack'], equals(true));
    expect(payload['fontFamily'], isNull);
    expect(payload['fontPath'], isNull);
  });

  test('page bridge invokes open on its own channel', () async {
    const channel = MethodChannel(HttpsInspectionPageBridge.channelName);
    final calls = <MethodCall>[];
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(channel, (call) async {
      calls.add(call);
      return null;
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    const bridge = HttpsInspectionPageBridge();
    await bridge.open({'title': 'HTTPS 检查'});
    expect(calls, hasLength(1));
    expect(calls.single.method, equals('open'));
    expect((calls.single.arguments as Map)['title'], equals('HTTPS 检查'));
  });
}
