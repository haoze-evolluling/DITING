import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/errors/diagnostic_report.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/native/app_version.dart';
import 'package:diting_android/data/native/runtime_log_bridge.dart';
import 'package:diting_android/pages/hub/troubleshooting/error_report_sheet.dart';
import 'package:diting_android/state/error_code_providers.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

class _FakeReportService extends DiagnosticReportService {
  _FakeReportService(this.result) : super(bridge: RuntimeLogBridge());

  final Completer<bool> result;

  @override
  Future<bool> export({
    required AppL10n l10n,
    required AppVersion version,
    String? selectedCode,
    String description = '',
    bool includeEvents = false,
    Iterable<AppErrorRecord>? records,
  }) => result.future;
}

void main() {
  testWidgets('错误报告 Sheet 使用设计系统容器与按钮', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final exportResult = Completer<bool>();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          errorReportServiceProvider.overrideWithValue(
            _FakeReportService(exportResult),
          ),
          errorRecordsProvider.overrideWithValue(const []),
          appVersionProvider.overrideWithValue(AppVersion.unknown),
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
          home: Builder(
            builder: (context) => Scaffold(
              body: Center(
                child: TextButton(
                  onPressed: () => Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => const ErrorReportSheet(),
                    ),
                  ),
                  child: const Text('open'),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    final sheet = find.byType(ErrorReportSheet);
    expect(sheet, findsOneWidget);
    expect(
      find.descendant(of: sheet, matching: find.byType(Scaffold)),
      findsNothing,
    );
    expect(
      find.descendant(of: sheet, matching: find.byType(SingleChildScrollView)),
      findsOneWidget,
    );
    expect(
      find.descendant(of: sheet, matching: find.byType(TonalButton)),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: sheet,
        matching: find.byType(CircularProgressIndicator),
      ),
      findsNothing,
    );

    await tester.tap(find.byType(TonalButton));
    await tester.pump();
    expect(
      find.descendant(of: sheet, matching: find.byType(CommonCircleLoading)),
      findsOneWidget,
    );

    exportResult.complete(true);
    await tester.pumpAndSettle();
    expect(find.byType(ErrorReportSheet), findsNothing);
  });
}
