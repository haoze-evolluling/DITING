import 'package:diting_android/app/app.dart';
import 'package:diting_android/data/native/deep_link_bridge.dart';
import 'package:diting_android/pages/subscriptions/subscription_edit_page.dart';
import 'package:diting_android/pages/subscriptions/subscriptions_page.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  Future<void> pumpApp(WidgetTester tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(overrides: appTestOverrides(), child: const DitingApp()),
    );
    await tester.pump();
    await tester.pumpAndSettle();
  }

  Future<void> sendLink(WidgetTester tester, String link) async {
    await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
      deepLinkChannelName,
      const StandardMethodCodec().encodeMethodCall(MethodCall('onLink', link)),
      (_) {},
    );
    await tester.pump();
    await tester.pumpAndSettle();
  }

  testWidgets('热启动订阅深链跳转到订阅页并打开预填表单', (tester) async {
    await pumpApp(tester);
    expect(find.byType(SubscriptionsPage), findsNothing);

    await sendLink(
      tester,
      'diting://install-sub?url=https%3A%2F%2Fexample.com%2Frules.txt',
    );

    expect(find.byType(SubscriptionsPage, skipOffstage: false), findsOneWidget);
    expect(find.byType(SubscriptionEditPage), findsOneWidget);
    expect(find.text('https://example.com/rules.txt'), findsWidgets);
  });
}
