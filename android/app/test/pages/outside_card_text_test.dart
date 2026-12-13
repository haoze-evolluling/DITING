import 'dart:io';

import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

final _footerArgument = RegExp(r'\bfooter\s*:');

/// 页面说明文字必须使用卡片内的 [SectionNoteCard]。
/// 旧的卡片外 [ListFooter] 已移除，此测试防止它被重新引入。
void main() {
  test('页面的 footer 必须是卡片内说明', () {
    final pages = _pagesDirectory();
    final violations = <String>[];
    for (final entity in pages.listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) continue;
      final relative = entity.path
          .substring(pages.path.length + 1)
          .replaceAll(Platform.pathSeparator, '/');
      final lines = entity.readAsLinesSync();
      for (var index = 0; index < lines.length; index++) {
        final text = lines[index].trim();
        if (text.isEmpty ||
            text.startsWith('//') ||
            !_footerArgument.hasMatch(text)) {
          continue;
        }
        if (RegExp(r'footer:\s*null\b').hasMatch(text)) continue;
        final sameLine =
            text.contains('SectionNoteCard(') || text.contains('_statusNote(');
        final next = _nextCodeLine(lines, index + 1);
        final conditionalNote =
            next != null &&
            next.startsWith('?') &&
            (next.contains('SectionNoteCard(') ||
                next.contains('_statusNote('));
        if (!sameLine && !conditionalNote) {
          violations.add('$relative:${index + 1}: $text');
        }
      }
    }
    expect(
      violations,
      isEmpty,
      reason:
          '发现未使用卡片内 SectionNoteCard 的页面 footer。'
          '页面 footer 只能是 SectionNoteCard 或返回 SectionNoteCard 的局部方法。\n'
          '${violations.join('\n')}',
    );
  });

  test('页面不再使用卡片外 ListFooter', () {
    final lib = _libDirectory();
    final hits = <String>[];
    for (final entity in lib.listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) continue;
      final relative = entity.path
          .substring(lib.path.length + 1)
          .replaceAll(Platform.pathSeparator, '/');
      for (final (index, line) in entity.readAsLinesSync().indexed) {
        if (line.contains('ListFooter')) {
          hits.add('$relative:${index + 1}');
        }
      }
    }
    expect(
      hits,
      isEmpty,
      reason:
          '发现卡片外的 ListFooter。说明文字请使用 SectionNoteCard，'
          '它会渲染在 CommonCard 内部。\n${hits.join('\n')}',
    );
  });

  test('不再使用卡片外的 PageIntroText', () {
    final lib = _libDirectory();
    final hits = <String>[];
    for (final entity in lib.listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) continue;
      final relative = entity.path
          .substring(lib.path.length + 1)
          .replaceAll(Platform.pathSeparator, '/');
      for (final (index, line) in entity.readAsLinesSync().indexed) {
        if (line.contains('PageIntroText') ||
            line.contains('page_intro.dart')) {
          hits.add('$relative:${index + 1}');
        }
      }
    }
    expect(
      hits,
      isEmpty,
      reason:
          '发现卡片外的 PageIntroText。页面说明文字请使用 SectionNoteCard，'
          '它会渲染在 CommonCard 内部。\n${hits.join('\n')}',
    );
  });

  testWidgets('SectionNoteCard 的文本位于卡片内部', (tester) async {
    await tester.pumpWidget(_testApp(const SectionNoteCard(text: '卡片内说明文字')));
    expect(find.text('卡片内说明文字'), findsOneWidget);
    expect(
      find.ancestor(
        of: find.text('卡片内说明文字'),
        matching: find.byType(CommonCard),
      ),
      findsOneWidget,
    );
    expect(
      tester.getSize(find.byType(CommonCard)).width,
      greaterThan(tester.getSize(find.text('卡片内说明文字')).width),
    );
  });

  testWidgets('compact 说明卡不保留 48dp 点击目标', (tester) async {
    await tester.pumpWidget(
      _testApp(const SectionNoteCard(text: '共 3 条', compact: true)),
    );
    expect(tester.getSize(find.byType(CommonCard)).height, lessThan(48));

    await tester.pumpWidget(_testApp(const SectionNoteCard(text: '普通说明文字')));
    expect(
      tester.getSize(find.byType(CommonCard)).height,
      greaterThanOrEqualTo(48),
    );
  });
}

Widget _testApp(Widget child) {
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

String? _nextCodeLine(List<String> lines, int start) {
  for (var index = start; index < lines.length; index++) {
    final text = lines[index].trim();
    if (text.isEmpty || text.startsWith('//')) continue;
    return text;
  }
  return null;
}

Directory _libDirectory() {
  final direct = Directory('lib');
  if (direct.existsSync()) return direct;
  final root = _repoRoot();
  return Directory('${root.path}/android/app/lib');
}

Directory _pagesDirectory() {
  final direct = Directory('lib/pages');
  if (direct.existsSync()) return direct;
  final root = _repoRoot();
  return Directory('${root.path}/android/app/lib/pages');
}

Directory _repoRoot() {
  var directory = Directory.current;
  while (!Directory('${directory.path}/.git').existsSync()) {
    final parent = directory.parent;
    if (parent.path == directory.path) {
      throw StateError('Repository root not found from ${Directory.current}');
    }
    directory = parent;
  }
  return directory;
}
