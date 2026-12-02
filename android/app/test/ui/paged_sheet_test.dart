import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/paged_sheet.dart';
import 'package:diting_android/ui/sheet.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('页内打开的子页压在 Sheet 内部，返回时先退子页', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: SheetProvider(
            type: SheetType.bottomSheet,
            child: NestedPagedSheet(
              builder: (context) => Center(
                child: TextButton(
                  onPressed: () => showNestedSheet<void>(
                    context,
                    builder: (_) => const Scaffold(
                      body: Center(child: Text('子页')),
                    ),
                  ),
                  child: const Text('根页'),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    expect(find.text('根页'), findsOneWidget);
    await tester.tap(find.text('根页'));
    await tester.pumpAndSettle();

    expect(find.text('子页'), findsOneWidget);
    expect(find.text('根页'), findsNothing);

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.text('根页'), findsOneWidget);
    expect(find.text('子页'), findsNothing);
  });
}
