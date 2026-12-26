library;

import 'package:diting_android/data/native/appearance_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/appearance/appearance_page.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

final appearanceBridgeProvider = Provider<AppearanceBridge>(
  (ref) => AppearanceBridge(),
);

Future<void> openAppearancePage(
  BuildContext context, {
  String initialScreen = appearanceInitialMain,
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  final payload = await buildAppearancePayload(
    context,
    container,
    initialScreen: initialScreen,
  );
  if (!context.mounted) return;
  final bridge = container.read(appearanceBridgeProvider);
  bridge.listenSnapshot(() async {
    if (!context.mounted) return <String, Object?>{};
    return buildAppearancePayload(
      context,
      container,
      initialScreen: initialScreen,
    );
  });
  await bridge.open(payload);
}

class AppearanceLauncherPage extends ConsumerStatefulWidget {
  const AppearanceLauncherPage({
    super.key,
    this.initialScreen = appearanceInitialMain,
  });

  final String initialScreen;

  @override
  ConsumerState<AppearanceLauncherPage> createState() =>
      _AppearanceLauncherPageState();
}

class _AppearanceLauncherPageState extends ConsumerState<AppearanceLauncherPage> {
  bool _dispatched = false;
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatched || !mounted) return;
    _dispatched = true;
    try {
      _opened = true;
      await openAppearancePage(context, initialScreen: widget.initialScreen);
    } finally {
      _dispatched = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) {
      if (!mounted || !_opened) return;
      _opened = false;
      if (context.canPop()) {
        context.pop();
      } else {
        context.go('/');
      }
    });
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
