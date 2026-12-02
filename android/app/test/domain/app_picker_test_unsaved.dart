part of 'app_picker_test.dart';

void _unsavedChanges() {
  installGlobalTestHooks();

  late MemoryLegacyPrefsStore store;

  Future<void> pumpPicker(WidgetTester tester, String entryTitle) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    store = MemoryLegacyPrefsStore();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          ...appTestOverrides(),
          legacyPrefsStoreProvider.overrideWithValue(store),
          installedAppsSourceProvider.overrideWithValue(_UnsavedAppsSource()),
        ],
        child: DitingApp(initialLocation: Routes.hub),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();
    final appRulesCard = find.text('应用规则');
    await tester.scrollUntilVisible(
      appRulesCard,
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.pumpAndSettle();
    await tester.tap(appRulesCard);
    await tester.pumpAndSettle();

    final entry = find.text(entryTitle);
    await tester.scrollUntilVisible(
      entry,
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.pumpAndSettle();
    await tester.tap(entry);
    await tester.pumpAndSettle();
  }

  Set<String> blocked() => LegacySettings(store).blockedAppPackages;

  Future<void> tapApp(WidgetTester tester, String label) async {
    await tester.tap(find.text(label).last);
    await tester.pumpAndSettle();
  }

  Finder inDialog(String label) =>
      find.descendant(of: find.byType(Dialog), matching: find.text(label));

  Future<void> leaveWith(WidgetTester tester, String button) async {
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.text('保存更改？'), findsOneWidget);
    await tester.tap(inDialog(button));
    await tester.pumpAndSettle();
    // 保存提示横幅会短暂覆盖顶部返回键，等它自动收起后再继续。
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
  }

  testWidgets('勾选后返回会先询问，只给「不保存」「保存」两个动作', (tester) async {
    await pumpPicker(tester, '禁止联网应用');
    await tapApp(tester, '地图');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    expect(find.text('保存更改？'), findsOneWidget);
    expect(inDialog('不保存'), findsOneWidget);
    expect(inDialog('保存'), findsOneWidget);
    expect(inDialog('取消'), findsNothing);
  });

  testWidgets('选择保存则写入后再离开', (tester) async {
    await pumpPicker(tester, '禁止联网应用');
    await tapApp(tester, '地图');
    await leaveWith(tester, '保存');

    expect(blocked(), {'com.example.maps'});
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.byType(BackButton), findsNothing);
  });

  testWidgets('没有改动时返回不弹窗', (tester) async {
    await pumpPicker(tester, '排除应用');
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();

    expect(find.text('保存更改？'), findsNothing);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.byType(BackButton), findsNothing);
  });
}

class _UnsavedAppsSource implements InstalledAppsSource {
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

void _appListErrorState() {
  testWidgets('点「去授权」向系统申请读取应用列表，授权后重新读取', (tester) async {
    final (container, bridge) = await pumpErrorState(tester, granted: true);

    await tester.tap(find.text('去授权'));
    await tester.pumpAndSettle();

    expect(bridge.requests, [AppPermission.appList]);
    expect(bridge.openedSettings, 0);
    expect(container.read(installedAppsRevisionProvider), 1);
  });

  testWidgets('系统没有弹窗时回落到应用设置页，返回后重新读取', (tester) async {
    final (container, bridge) = await pumpErrorState(tester, granted: false);

    await tester.tap(find.text('去授权'));
    await tester.pumpAndSettle();

    expect(bridge.requests, [AppPermission.appList]);
    expect(bridge.openedSettings, 1);
    expect(container.read(installedAppsRevisionProvider), 1);
  });
}

Future<(ProviderContainer, _FakePermissionsBridge)> pumpErrorState(
  WidgetTester tester, {
  required bool granted,
}) async {
  final bridge = _FakePermissionsBridge(granted: granted);
  final container = ProviderContainer(
    overrides: [permissionsBridgeProvider.overrideWithValue(bridge)],
  );
  addTearDown(container.dispose);
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: const AppHost(
        child: Scaffold(
          body: AppListErrorState(error: '未能读取已安装应用列表，请在系统权限中允许“读取应用列表”'),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return (container, bridge);
}

class _FakePermissionsBridge extends PermissionsBridge {
  _FakePermissionsBridge({required this.granted});

  final bool granted;
  final requests = <AppPermission>[];
  int openedSettings = 0;

  @override
  Future<PermissionSnapshot> states() async => const PermissionSnapshot({});

  @override
  Future<PermissionSnapshot> request(AppPermission permission) async {
    requests.add(permission);
    return PermissionSnapshot({permission: granted});
  }

  @override
  Future<bool> openAppSettings() async {
    openedSettings++;
    return true;
  }
}
