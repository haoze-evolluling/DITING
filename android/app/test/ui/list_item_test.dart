import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app(Widget child) {
  return MaterialApp(
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: Scaffold(body: Center(child: child)),
  );
}

void main() {
  testWidgets('独立 ListItem 使用 DecorationListItem 而非 Material ListTile', (
    tester,
  ) async {
    await tester.pumpWidget(_app(ListItem(title: Text('行'))));
    await tester.pumpAndSettle();

    expect(find.byType(ListTile), findsNothing);
    expect(find.byType(DecorationListItem), findsOneWidget);
    expect(find.byType(CommonCard), findsOneWidget);
  });

  testWidgets('卡片内的 ListItem 使用扁平行，不嵌套卡片', (tester) async {
    await tester.pumpWidget(
      _app(CommonCard(child: ListItem(title: Text('行')))),
    );
    await tester.pumpAndSettle();

    expect(find.byType(ListTile), findsNothing);
    expect(find.byType(DecorationListItem), findsOneWidget);
    expect(find.byType(CommonCard), findsOneWidget);
  });
}
