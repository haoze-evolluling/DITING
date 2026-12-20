import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/native/ca_bridge.dart';
import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/network/http_inspection_advanced_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_bypass_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_host_scope_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_page.dart';
import 'package:diting_android/state/ca_inspection_providers.dart';
import 'package:diting_android/state/mitm_inspection_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/reorder_drag_handle.dart';
import 'package:flutter/gestures.dart' show kPressTimeout;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/fake_vpn_controller.dart';

class _FakePowerNotifier extends PowerNotifier {
  _FakePowerNotifier(this._value);

  final PowerState _value;

  @override
  PowerState build() => _value;
}

class _FakeCaService implements CaCertificateService {
  const _FakeCaService({this.installed = false});

  final bool installed;

  @override
  Future<CaCertificateState> inspect({bool regenerate = false}) async =>
      CaCertificateState(available: true, installed: installed);

  @override
  Future<CaSaveResult> saveToDownloads() async =>
      const CaSaveResult(saved: false);
}

class _FakeMitmInspection implements MitmInspectionService {
  _FakeMitmInspection({this.hostResult = const MitmHostListResult()});

  MitmHostListResult hostResult;

  final List<String> scopeCalls = [];

  @override
  Future<MitmHostListResult> setHostScope(String content) async {
    scopeCalls.add(content);
    return hostResult;
  }
}

// The zh l10n strings the page renders, spelled out so the assertions read as
// the copy users actually see.
const _savedOnly = '隧道未运行，规则已保存，将在下次启动时下发';
const _groupStatus = '检查状态';
const _groupSettings = '检查设置';
const _needEnable = '需先启用 HTTPS 检查';
const _advancedOn = '已启用 URL 规则 · HTTP/3 (QUIC) · 加密 DNS (DoT)';
const _bypassTitle = 'HTTPS 绕过规则';

void main() {
  group('主机范围', _hostScope);
  group('概览', _overview);
  group('绕过规则', _bypass);
  group('高级设置', _advanced);
}

Future<_Harness> _pump(
  WidgetTester tester, {
  Map<String, Object?> prefs = const {},
  PowerState power = PowerState.stopped,
  _FakeMitmInspection? service,
  bool caInstalled = false,
  Widget page = const HttpInspectionHostScopePage(),
}) async {
  // The page is one long scroll view; a tall viewport keeps every section
  // built so the assertions can look at host scope and overview rows directly.
  tester.view.physicalSize = const Size(400, 3200);
  tester.view.devicePixelRatio = 1;
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
  });
  final store = MemoryLegacyPrefsStore({
    'diting_settings': {'app_work_mode': 'normal'},
    LegacySettings.uiContainer: prefs,
  });
  final inspection = service ?? _FakeMitmInspection();
  final container = ProviderContainer(
    overrides: [
      legacyPrefsStoreProvider.overrideWithValue(store),
      vpnControllerProvider.overrideWithValue(FakeVpnController()),
      ruleRepositoryProvider.overrideWithValue(null),
      mitmInspectionServiceProvider.overrideWithValue(inspection),
      caCertificateServiceProvider.overrideWithValue(
        _FakeCaService(installed: caInstalled),
      ),
      powerProvider.overrideWith(() => _FakePowerNotifier(power)),
    ],
  );
  addTearDown(container.dispose);
  await tester.pumpWidget(
    UncontrolledProviderScope(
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
            AppScopes(child: child ?? const SizedBox()),
        home: page,
      ),
    ),
  );
  await tester.pumpAndSettle();
  return _Harness(container: container, settings: LegacySettings(store));
}

class _Harness {
  _Harness({required this.container, required this.settings});

  final ProviderContainer container;
  final LegacySettings settings;
}

/// Drags one rule row onto another, then settles the drop animation. The rows
/// are reorderable only through their trailing handle, so the gesture starts
/// there rather than on the row text.
///
/// The framework indexes the drop by where the *proxy's top edge* falls, and
/// the proxy keeps the pointer's offset inside the dragged row. So the pointer
/// has to move by that offset past the edge we want the row to land on: just
/// below the target's midpoint to drop after it, just above its top to drop
/// before it. Moving only as far as the target's centre is one row short.
Future<void> _dragRule(
  WidgetTester tester, {
  required String from,
  required String to,
}) async {
  final handle = find.descendant(
    of: find.ancestor(of: find.text(from), matching: find.byType(ListItem)),
    matching: find.byType(ReorderDragHandle),
  );
  final fromRow = find.ancestor(
    of: find.text(from),
    matching: find.byType(ListItem),
  );
  final toRow = find.ancestor(
    of: find.text(to),
    matching: find.byType(ListItem),
  );
  final fromRect = tester.getRect(fromRow);
  final toRect = tester.getRect(toRow);
  final pointer = tester.getCenter(handle);
  final pointerOffset = pointer.dy - fromRect.top;
  final rowHeight = fromRect.height;
  final downward = toRect.center.dy > fromRect.center.dy;
  // Dropping after the target needs the proxy top at the target's bottom;
  // dropping before it needs the proxy top at the target's top. Both edges are
  // then converted back to a pointer position through [pointerOffset].
  final proxyTop = downward ? toRect.bottom + 1 : toRect.top - rowHeight;
  final gesture = await tester.startGesture(pointer);
  await tester.pump(kPressTimeout);
  final dropPoint = Offset(pointer.dx, proxyTop + pointerOffset);
  // Move in row-sized steps so the framework sees each intermediate gap and
  // closes it, exactly as a real drag does. One large jump would let the gap
  // maths skip over a row.
  final steps = ((dropPoint.dy - pointer.dy).abs() / rowHeight).ceil().clamp(
    1,
    20,
  );
  for (var step = 1; step <= steps; step++) {
    await gesture.moveTo(
      Offset(
        pointer.dx,
        pointer.dy + (dropPoint.dy - pointer.dy) * step / steps,
      ),
    );
    await tester.pump();
  }
  await gesture.up();
  await tester.pumpAndSettle();
}

void _hostScope() {
  testWidgets('规则按存储顺序展示，排除项有独立说明', (tester) async {
    await _pump(
      tester,
      prefs: {'https_host_scope': '!bank.example\nexample.com'},
    );

    expect(find.text('检查域名范围（2）'), findsOneWidget);
    expect(find.text('!bank.example'), findsOneWidget);
    expect(find.text('example.com'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('!bank.example')).dy,
      lessThan(tester.getTopLeft(find.text('example.com')).dy),
      reason: '排除项必须排在更宽的包含项之前',
    );
    expect(find.text('排除项 · 命中后不再解密，直接透传'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('@@ 前缀的规则按排除项展示', (tester) async {
    await _pump(
      tester,
      prefs: {'https_host_scope': '@@bank.example\nexample.com'},
    );

    expect(find.text('@@bank.example'), findsOneWidget);
    expect(find.text('排除项 · 命中后不再解密，直接透传'), findsOneWidget);
    expect(find.text('命中此条目的主机才会被解密'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('空范围沿用旧默认行为说明', (tester) async {
    await _pump(tester);

    expect(find.text('检查域名范围（0）'), findsOneWidget);
    expect(find.text('未配置域名范围'), findsOneWidget);
    expect(find.text('沿用默认：检查白名单应用访问的公共 80/443 主机'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('新增规则写入设置，隧道未运行时只保存', (tester) async {
    final service = _FakeMitmInspection();
    final harness = await _pump(tester, service: service);

    await tester.tap(find.byTooltip('添加域名范围规则'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(EditableText), '*.android.com');
    await tester.pump();
    await tester.tap(find.text('添加'));
    await tester.pumpAndSettle();

    expect(harness.settings.httpsHostScopeRules, ['*.android.com']);
    expect(find.text('*.android.com'), findsOneWidget);
    expect(service.scopeCalls, isEmpty, reason: '未运行隧道时不应热更新');
    expect(find.text(_savedOnly), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('重复规则在对话框内拒绝', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {'https_host_scope': 'example.com'},
    );

    await tester.tap(find.byTooltip('添加域名范围规则'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(EditableText), 'example.com');
    await tester.pump();
    await tester.tap(find.text('添加'));
    await tester.pumpAndSettle();

    expect(find.text('该规则已存在'), findsOneWidget);
    expect(harness.settings.httpsHostScopeRules, ['example.com']);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('删除规则立即持久化', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {'https_host_scope': '!bank.example\nexample.com'},
    );

    await tester.tap(find.byTooltip('删除').first);
    await tester.pumpAndSettle();

    expect(harness.settings.httpsHostScopeRules, ['example.com']);
    expect(find.text('!bank.example'), findsNothing);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('把首条规则拖到最下方会改写出新的顺序', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {'https_host_scope': 'a.example\nb.example\nc.example\nd.example'},
    );

    await _dragRule(tester, from: 'a.example', to: 'd.example');

    expect(harness.settings.httpsHostScopeRules, [
      'b.example',
      'c.example',
      'd.example',
      'a.example',
    ], reason: '向下拖拽必须真正重排，而不是被去重逻辑吞掉');
    expect(
      tester.getTopLeft(find.text('a.example')).dy,
      greaterThan(tester.getTopLeft(find.text('d.example')).dy),
    );

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('把末条规则拖到最上方会改写出新的顺序', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {'https_host_scope': 'a.example\nb.example\nc.example\nd.example'},
    );

    await _dragRule(tester, from: 'd.example', to: 'a.example');

    expect(harness.settings.httpsHostScopeRules, [
      'd.example',
      'a.example',
      'b.example',
      'c.example',
    ]);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('运行中下发成功显示接受条数', (tester) async {
    final service = _FakeMitmInspection(
      hostResult: const MitmHostListResult(accepted: 2),
    );
    await _pump(tester, power: PowerState.running, service: service);

    await tester.tap(find.byTooltip('添加域名范围规则'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(EditableText), 'example.com');
    await tester.pump();
    await tester.tap(find.text('添加'));
    await tester.pumpAndSettle();

    expect(service.scopeCalls, ['example.com']);
    expect(find.text('引擎已接受 2 条规则'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('运行中解析失败显示被拒条数与详情', (tester) async {
    final service = _FakeMitmInspection(
      hostResult: const MitmHostListResult(accepted: 1, errors: ['bad rule']),
    );
    await _pump(
      tester,
      prefs: {'https_host_scope': 'example.com'},
      power: PowerState.running,
      service: service,
    );

    await tester.tap(find.byTooltip('添加域名范围规则'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(EditableText), 'bad rule');
    await tester.pump();
    await tester.tap(find.text('添加'));
    await tester.pumpAndSettle();

    expect(find.text('1 条规则无法解析：bad rule'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('运行中下发失败显示原因', (tester) async {
    final service = _FakeMitmInspection(
      hostResult: MitmHostListResult.failure('引擎未就绪'),
    );
    await _pump(tester, power: PowerState.running, service: service);

    await tester.tap(find.byTooltip('添加域名范围规则'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(EditableText), 'example.com');
    await tester.pump();
    await tester.tap(find.text('添加'));
    await tester.pumpAndSettle();

    expect(find.textContaining('主机范围未能下发：'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });
}

void _overview() {
  testWidgets('按两张卡片组织，证书状态与总开关分开说明', (tester) async {
    await _pump(tester, page: const HttpInspectionPage());

    expect(find.text(_groupStatus), findsOneWidget);
    expect(find.text(_groupSettings), findsOneWidget);
    expect(find.text('拦截诊断'), findsNothing);
    expect(find.text('已生成，但未装进系统信任存储'), findsOneWidget);
    expect(find.text(_needEnable), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('高级设置摘要列出已启用的开关', (tester) async {
    await _pump(
      tester,
      prefs: {
        'http_inspection_enabled': true,
        'http_inspection_app_packages': ['com.example.app'],
        'address_rules_enabled': true,
        'http3_inspection_enabled': true,
        'encrypted_dns_blocking_enabled': true,
      },
      caInstalled: true,
      page: const HttpInspectionPage(),
    );

    expect(find.text(_advancedOn), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });
}

void _bypass() {
  testWidgets('按字母序展示规则并可删除', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {
        'https_bypass_rules': ['b.example', 'a.example'],
      },
      page: const HttpInspectionBypassPage(),
    );

    expect(find.text('$_bypassTitle（2）'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('a.example')).dy,
      lessThan(tester.getTopLeft(find.text('b.example')).dy),
    );

    await tester.tap(find.byTooltip('删除').first);
    await tester.pumpAndSettle();

    expect(harness.settings.httpsBypassRules, {'b.example'});

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('空列表提示未配置自定义绕过规则', (tester) async {
    await _pump(tester, page: const HttpInspectionBypassPage());

    expect(find.text('$_bypassTitle（0）'), findsOneWidget);
    expect(find.text('未配置自定义绕过规则'), findsOneWidget);

    await tester.pumpWidget(const SizedBox.shrink());
  });
}

void _advanced() {
  testWidgets('未启用检查时开关禁用并说明原因', (tester) async {
    await _pump(
      tester,
      caInstalled: true,
      page: const HttpInspectionAdvancedPage(),
    );

    final switches = tester.widgetList<CommonSwitch>(find.byType(CommonSwitch));
    expect(switches, hasLength(2));
    expect(switches.every((item) => item.onChanged == null), isTrue);
    expect(find.text(_needEnable), findsNWidgets(2));

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('启用后开关可操作并写回设置', (tester) async {
    final harness = await _pump(
      tester,
      prefs: {
        'http_inspection_enabled': true,
        'http_inspection_app_packages': ['com.example.app'],
        'http3_inspection_enabled': false,
      },
      caInstalled: true,
      page: const HttpInspectionAdvancedPage(),
    );

    expect(
      tester.widget<CommonSwitch>(find.byType(CommonSwitch).first).value,
      isFalse,
    );
    await tester.tap(find.text('拦截 HTTP/3 (QUIC)'));
    await tester.pumpAndSettle();

    expect(harness.settings.http3InspectionEnabled, isTrue);

    await tester.pumpWidget(const SizedBox.shrink());
  });
}
