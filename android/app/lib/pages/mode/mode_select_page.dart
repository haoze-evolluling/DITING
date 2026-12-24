library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/mode_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/mode/mode_onboarding_page.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「运行模式」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/modepages/`。
Map<String, Object?> modeSelectPayload(
  BuildContext context,
  ProviderContainer container, {
  bool? showBack,
}) {
  final l10n = context.l10n;
  final modes = <Map<String, Object?>>[
    for (final mode in AppWorkMode.values)
      <String, Object?>{
        'key': mode.storageValue,
        'title': mode.title(l10n),
        'badge': mode.badge(l10n),
        'summary': mode.summary(l10n),
        'glyph': switch (mode) {
          AppWorkMode.normal => 'stack2',
          AppWorkMode.express => 'bolt',
          AppWorkMode.server => 'server2',
        },
        'features': [
          for (final (glyph, title, detail) in _modeFeatures(mode, l10n))
            <String, Object?>{
              'glyph': glyph,
              'title': title,
              'detail': detail,
            },
        ],
      },
  ];
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'showBack': ?showBack,
    'title': l10n.modeSelectTitle,
    'continueLabel': l10n.modeContinue,
    'modes': jsonEncode(modes),
    'onboardingPayload': jsonEncode(
      modeOnboardingPayload(context, container, showBack: showBack),
    ),
  };
}

List<(String, String, String)> _modeFeatures(AppWorkMode mode, AppL10n l10n) =>
    switch (mode) {
      AppWorkMode.normal => [
        ('shieldLock', l10n.modeNormalFeature1, l10n.modeNormalFeature1Body),
        ('listDetails', l10n.modeNormalFeature2, l10n.modeNormalFeature2Body),
        (
          'rosetteDiscountCheck',
          l10n.modeNormalFeature3,
          l10n.modeNormalFeature3Body,
        ),
        ('chartPie', l10n.modeNormalFeature4, l10n.modeNormalFeature4Body),
      ],
      AppWorkMode.express => [
        ('bolt', l10n.modeExpressFeature1, l10n.modeExpressFeature1Body),
        ('arrowsSplit', l10n.modeExpressFeature2, l10n.modeExpressFeature2Body),
        ('cpu2', l10n.modeExpressFeature3, l10n.modeExpressFeature3Body),
      ],
      AppWorkMode.server => [
        ('server2', l10n.modeServerFeature1, l10n.modeServerFeature1Body),
        ('wifi', l10n.modeServerFeature2, l10n.modeServerFeature2Body),
        ('listDetails', l10n.modeServerFeature3, l10n.modeServerFeature3Body),
        ('logs', l10n.modeServerFeature4, l10n.modeServerFeature4Body),
      ],
    };

/// 启动「运行模式」Activity。
Future<void> openModeSelect(BuildContext context, {bool? showBack}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(modePagesBridgeProvider)
      .openModeSelect(modeSelectPayload(context, container, showBack: showBack));
}

/// 启动重定向到「运行模式」时的宿主页：立即打开原生 Activity，
/// 原生侧完成或返回后依据偏好同步结果重新分发。
class ModeSelectLauncherPage extends ConsumerStatefulWidget {
  const ModeSelectLauncherPage({super.key});

  @override
  ConsumerState<ModeSelectLauncherPage> createState() =>
      _ModeSelectLauncherPageState();
}

class _ModeSelectLauncherPageState
    extends ConsumerState<ModeSelectLauncherPage> {
  bool _dispatching = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _dispatch());
  }

  Future<void> _dispatch() async {
    if (_dispatching || !mounted) return;
    _dispatching = true;
    try {
      final selected = ref.read(workModeSelectedProvider);
      final onboarding = ref.read(onboardingProvider);
      if (!selected) {
        await openModeSelect(context, showBack: false);
      } else if (!onboarding) {
        if (mounted) context.go('/mode/onboarding');
      } else {
        if (mounted) context.go('/');
      }
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) => _dispatch());
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
