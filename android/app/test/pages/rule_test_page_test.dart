import 'package:diting_android/app/app.dart';
import 'package:diting_android/data/native/rule_test_bridge.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/rule_test_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/test_hooks.dart';

class _RecordingBridge extends RuleTestBridge {
  String? dataset;

  @override
  Future<RuleTestResult> check({
    required String domain,
    required String dataset,
    int qtype = 1,
    String app = '',
  }) async {
    this.dataset = dataset;
    return const RuleTestResult(
      action: RuleTestAction.pass,
      blocked: false,
      reason: '',
    );
  }
}

class _ModeNotifier extends WorkModeNotifier {
  _ModeNotifier(this._mode);

  final AppWorkMode _mode;

  @override
  AppWorkMode build() => _mode;
}

void main() {
  installGlobalTestHooks();

  for (final mode in AppWorkMode.values) {
    testWidgets('规则测试按 ${mode.ruleDataset} 数据集查询', (tester) async {
      tester.view.physicalSize = const Size(824, 1830);
      tester.view.devicePixelRatio = 2;
      addTearDown(tester.view.reset);
      final bridge = _RecordingBridge();

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            ...appTestOverrides(),
            workModeProvider.overrideWith(() => _ModeNotifier(mode)),
            ruleTestBridgeProvider.overrideWithValue(bridge),
          ],
          child: DitingApp(
            initialLocation: '${HubPaths.ruleTest}?domain=ads.example.com',
          ),
        ),
      );
      await tester.pump();
      await tester.pumpAndSettle();

      expect(bridge.dataset, mode.ruleDataset);
    });
  }
}
