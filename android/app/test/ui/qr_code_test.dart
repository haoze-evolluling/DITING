import 'package:diting_android/ui/qr_code.dart';
import 'package:diting_android/ui/qr_matrix.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  const link = 'https://example.com/api/v1/subscribe?token=abcdef123456';

  test('二维码能编码订阅链接', () {
    final matrix = QrMatrix.encode(link);
    expect(matrix, isNotNull);
    expect(matrix!.size, greaterThan(0));
    expect(QrCodeView.fits(link), isTrue);
  });

  testWidgets('订阅链接渲染为二维码', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(body: Center(child: QrCodeView(data: link))),
      ),
    );

    expect(find.byType(CustomPaint), findsWidgets);
    expect(find.text(link), findsNothing);
  });

  testWidgets('超出容量时回退为可选文本', (tester) async {
    final tooLong = 'x' * 8000;
    expect(QrMatrix.encode(tooLong), isNull);

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(body: QrCodeView(data: tooLong)),
      ),
    );

    expect(find.byType(SelectableText), findsOneWidget);
    expect(find.text(tooLong), findsOneWidget);
  });
}
