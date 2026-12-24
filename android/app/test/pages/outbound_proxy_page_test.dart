import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/outbound_proxy_bridge.dart';
import 'package:diting_android/data/native/outbound_proxy_page_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/network/outbound_proxy_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({
  required Widget home,
  Brightness bright = Brightness.light,
  MemoryLegacyPrefsStore? store,
}) {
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
  await tester.pumpWidget(_app(home: home, bright: bright, store: store));
  await tester.pumpAndSettle();
}

List<MethodCall> _mockChannel(WidgetTester tester) {
  final calls = <MethodCall>[];
  tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
    const MethodChannel(MethodChannelOutboundProxyStore.channelName),
    (call) async {
      calls.add(call);
      return null;
    },
  );
  addTearDown(() {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      const MethodChannel(MethodChannelOutboundProxyStore.channelName),
      null,
    );
  });
  return calls;
}

Future<Map<String, Object?>> _openAndCapture(
  WidgetTester tester, {
  Brightness bright = Brightness.light,
  MemoryLegacyPrefsStore? store,
}) async {
  final calls = _mockChannel(tester);
  await _pumpPage(
    tester,
    bright: bright,
    store: store,
    home: Builder(
      builder: (context) => TextButton(
        onPressed: () => openOutboundProxy(context),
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
  testWidgets('opening outbound proxy sends the localised strings', (
    tester,
  ) async {
    final payload = await _openAndCapture(tester);
    expect(payload['title'], equals('出站代理'));
    expect(payload['resetMenu'], equals('重置出站代理'));
    expect(payload['sectionProxy'], equals('代理'));
    expect(payload['enable'], equals('启用出站代理功能'));
    expect(payload['app'], equals('代理应用'));
    expect(payload['noApp'], equals('未选择'));
    expect(payload['scopeTitle'], equals('代理范围'));
    expect(payload['scopeAll'], equals('全部应用'));
    expect(payload['scopeApps'], equals('仅选中应用'));
    expect(payload['targets'], equals('走代理的应用'));
    expect(payload['targetsTitle'], equals('选择走代理的应用'));
    expect(payload['targetsEmpty'], equals('尚未选择应用'));
    expect(payload['targetsCount'], equals('已选择 {count} 个应用'));
    expect(payload['proxyServerSection'], equals('代理服务器'));
    expect(payload['protocol'], equals('协议'));
    expect(payload['hostLabel'], equals('地址'));
    expect(payload['hostHelper'], equals('仅支持 127.0.0.1 或 ::1'));
    expect(payload['port'], equals('端口'));
    expect(payload['username'], equals('账号（可选）'));
    expect(payload['password'], equals('密码（可选）'));
    expect(payload['save'], equals('保存'));
    expect(payload['resetTitle'], equals('重置出站代理？'));
    expect(payload['resetBody'], contains('出站代理'));
    expect(payload['cancel'], equals('取消'));
    expect(payload['reset'], equals('重置'));
    expect(payload['saved'], equals('出站代理设置已保存，启动隧道后生效'));
    expect(payload['resetDone'], equals('已重置出站代理'));
    expect(payload['statusOff'], equals('未运行'));
    expect(payload['statusConnecting'], equals('正在连接'));
    expect(payload['statusReady'], equals('代理可用'));
    expect(payload['statusFailed'], equals('连接失败'));
    expect(payload['errorHost'], equals('代理地址仅支持 127.0.0.1 或 ::1'));
    expect(payload['errorPort'], equals('代理端口必须在 1 到 65535 之间'));
    expect(payload['errorAppRequired'], equals('请选择提供本地代理端口的应用'));
    expect(payload['errorAppSelf'], equals('不能选择 DITING 自身作为代理应用'));
    expect(payload['errorAppMissing'], equals('所选代理应用未安装'));
    expect(payload['errorCredentials'], equals('代理账号或密码过长'));
    expect(payload['errorTargets'], contains('至少选择一个'));
    expect(payload['showPassword'], equals('显示密码'));
    expect(payload['hidePassword'], equals('隐藏密码'));
    expect(payload['appsTitle'], equals('选择代理应用'));
    expect(payload['appsCount'], equals('已安装应用（{count}）'));
    expect(payload['appsEmpty'], equals('设备上没有可选的代理应用'));
    expect(payload['noAppsAvailable'], equals('设备上没有可选的应用'));
    expect(payload['noMatch'], equals('未找到匹配应用'));
    expect(payload['filter'], equals('过滤'));
    expect(payload['sort'], equals('排序'));
    expect(payload['filterAll'], equals('全部应用'));
    expect(payload['filterSystem'], equals('系统应用'));
    expect(payload['filterUser'], equals('用户应用'));
    expect(payload['filterSelected'], equals('已勾选应用'));
    expect(payload['sortLabelAsc'], equals('应用名称 A-Z'));
    expect(payload['sortLabelDesc'], equals('应用名称 Z-A'));
    expect(payload['sortPackageAsc'], equals('包名 A-Z'));
    expect(payload['sortPackageDesc'], equals('包名 Z-A'));
    expect(payload['selectAll'], equals('全选'));
    expect(payload['clear'], equals('清除'));
    expect(payload['invert'], equals('反选'));
    expect(payload['search'], equals('搜索'));
    expect(payload['clearSearch'], equals('清除搜索'));
    expect(payload['noticeInfo'], equals('提示'));
    expect(payload['noticeError'], equals('错误'));
    expect(payload['gotIt'], equals('知道了'));
    expect(payload['textScale'], equals(1.0));
    expect(payload['fontFamily'], isNull);
    expect(payload['fontPath'], isNull);
  });

  testWidgets('opening outbound proxy sends the live color scheme', (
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
      payload['blockColor'],
      equals(SurfaceLevel.block.colorOf(scheme).toARGB32()),
    );
    expect(
      payload['insetColor'],
      equals(SurfaceLevel.inset.colorOf(scheme).toARGB32()),
    );
    expect(
      payload['floatingColor'],
      equals(SurfaceLevel.floatingOf(scheme).colorOf(scheme).toARGB32()),
    );
    expect(payload['onSurface'], equals(scheme.onSurface.toARGB32()));
    expect(
      payload['onSurfaceVariant'],
      equals(scheme.onSurfaceVariant.toARGB32()),
    );
    expect(payload['primary'], equals(scheme.primary.toARGB32()));
    expect(
      payload['primaryContainer'],
      equals(scheme.primaryContainer.toARGB32()),
    );
    expect(
      payload['onPrimaryContainer'],
      equals(scheme.onPrimaryContainer.toARGB32()),
    );
    expect(payload['tertiary'], equals(scheme.tertiary.toARGB32()));
    expect(
      payload['tertiaryContainer'],
      equals(scheme.tertiaryContainer.toARGB32()),
    );
    expect(payload['success'], equals(scheme.success.toARGB32()));
    expect(payload['destructive'], equals(scheme.destructive.toARGB32()));
    expect(payload['brightnessDark'], equals(false));
  });

  testWidgets('opening outbound proxy sends the window insets', (tester) async {
    final payload = await _openAndCapture(tester);
    expect(payload['topInset'], equals(24.0));
    expect(payload['listTopPadding'], equals(96.0));
    expect(payload['bottomInset'], equals(DockInsetScope.pageBottomGap));
    expect(payload['showBack'], equals(true));
    expect(payload['excludedPackages'], equals(''));
  });

  testWidgets('excluded packages are forwarded to the native page', (
    tester,
  ) async {
    final store = MemoryLegacyPrefsStore({
      'dns_vpn_prefs': {
        'excluded_app_packages': ['com.a', 'com.b'],
      },
    });
    final payload = await _openAndCapture(tester, store: store);
    expect(payload['excludedPackages'], equals('com.a\ncom.b'));
  });

  testWidgets('payload keys match the Compose contract', (tester) async {
    final payload = await _openAndCapture(tester);
    expect(
      payload.keys.toSet(),
      equals({
        'title',
        'resetMenu',
        'sectionProxy',
        'enable',
        'app',
        'noApp',
        'scopeTitle',
        'scopeAll',
        'scopeApps',
        'targets',
        'targetsTitle',
        'targetsEmpty',
        'targetsCount',
        'proxyServerSection',
        'protocol',
        'hostLabel',
        'hostHelper',
        'port',
        'username',
        'password',
        'save',
        'resetTitle',
        'resetBody',
        'cancel',
        'reset',
        'saved',
        'resetDone',
        'statusOff',
        'statusConnecting',
        'statusReady',
        'statusFailed',
        'footerError',
        'footerReady',
        'footerConnecting',
        'errorHost',
        'errorPort',
        'errorAppRequired',
        'errorAppSelf',
        'errorAppMissing',
        'errorCredentials',
        'errorTargets',
        'showPassword',
        'hidePassword',
        'appsTitle',
        'appsCount',
        'appsEmpty',
        'noAppsAvailable',
        'noMatch',
        'filter',
        'sort',
        'filterAll',
        'filterSystem',
        'filterUser',
        'filterSelected',
        'sortLabelAsc',
        'sortLabelDesc',
        'sortPackageAsc',
        'sortPackageDesc',
        'selectAll',
        'clear',
        'invert',
        'search',
        'clearSearch',
        'noticeInfo',
        'noticeSuccess',
        'noticeWarning',
        'noticeError',
        'gotIt',
        'pageColor',
        'cardColor',
        'blockColor',
        'insetColor',
        'floatingColor',
        'onSurface',
        'onSurfaceVariant',
        'primary',
        'onPrimary',
        'primaryContainer',
        'onPrimaryContainer',
        'tertiary',
        'tertiaryContainer',
        'error',
        'onError',
        'errorContainer',
        'onErrorContainer',
        'success',
        'successContainer',
        'onSuccessContainer',
        'warning',
        'warningContainer',
        'onWarningContainer',
        'destructive',
        'outline',
        'surface',
        'surfaceContainerHighest',
        'shadow',
        'scrim',
        'brightnessDark',
        'textScale',
        'topInset',
        'listTopPadding',
        'bottomInset',
        'showBack',
        'fontFamily',
        'fontPath',
        'excludedPackages',
      }),
    );
  });

  test('page bridge invokes open on the shared channel', () async {
    const channel = MethodChannel(MethodChannelOutboundProxyStore.channelName);
    final calls = <MethodCall>[];
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(channel, (call) async {
      calls.add(call);
      return null;
    });
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));

    const bridge = OutboundProxyPageBridge();
    await bridge.open({'title': '出站代理'});
    expect(calls, hasLength(1));
    expect(calls.single.method, equals('open'));
    expect((calls.single.arguments as Map)['title'], equals('出站代理'));
  });
}
