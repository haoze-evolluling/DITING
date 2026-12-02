import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('顶部横幅显示后按时退出，且不阻塞页面', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: BannerHost(
          stacked: false,
          topInset: 0,
          child: Builder(
            builder: (context) => Scaffold(
              body: Center(
                child: TextButton(
                  onPressed: () => showAppBanner(context, '已复制'),
                  child: const Text('触发'),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('触发'));
    await tester.pump();
    expect(find.text('已复制'), findsOneWidget);

    // The banner sits above the page and the page still answers taps.
    await tester.tap(find.text('触发'));
    await tester.pump();
    expect(find.text('已复制'), findsOneWidget);

    await tester.pump(const Duration(seconds: 4));
    await tester.pumpAndSettle();
    expect(find.text('已复制'), findsNothing);
  });

  testWidgets('没有 BannerHost 时回退到 SnackBar', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: Center(
              child: TextButton(
                onPressed: () => showAppSnack(context, '已复制'),
                child: const Text('触发'),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('触发'));
    await tester.pump();
    expect(find.text('已复制'), findsOneWidget);
    expect(find.byType(SnackBar), findsOneWidget);
  });
}
