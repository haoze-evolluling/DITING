import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/pages/hub/subscription/subscription_version_page.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('规则版本页加载态使用 CommonCircleLoading', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final entries = Completer<List<SubscriptionEntry>>();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          subscriptionEntriesProvider.overrideWith((ref) => entries.future),
        ],
        child: MaterialApp(
          theme: buildAppTheme(
            const AppThemeSpec(
              seedColor: Color(0xFF007AFF),
              brightness: Brightness.light,
            ),
          ),
          locale: const Locale('zh'),
          supportedLocales: AppL10n.supportedLocales,
          localizationsDelegates: const [
            AppUiLocalizations.delegate,
            AppL10n.delegate,
            ...GlobalMaterialLocalizations.delegates,
          ],
          home: const ViewScope(
            size: Size(400, 800),
            isMobile: true,
            child: SubscriptionVersionPage(),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    expect(find.byType(CommonCircleLoading), findsOneWidget);
    expect(find.byType(CircularProgressIndicator), findsNothing);
  });
}
