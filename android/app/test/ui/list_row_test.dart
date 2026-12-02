import 'package:diting_android/ui/ui.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

void main() {
  testWidgets('ListRow 默认使用常规字号，正文与副标题各就各位', (tester) async {
    await tester.pumpWidget(
      const AppHost(
        child: ListRow(
          leading: Icon(TablerIcons.circle),
          title: Text('标题'),
          subtitle: Text('副标题'),
          trailing: Text('值'),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('标题'), findsOneWidget);
    expect(find.text('副标题'), findsOneWidget);
    expect(find.text('值'), findsOneWidget);
    expect(
      tester
          .renderObject<RenderParagraph>(find.text('标题'))
          .text
          .style
          ?.fontSize,
      AppTextRole.rowTitle.size,
    );
    expect(
      tester
          .renderObject<RenderParagraph>(find.text('副标题'))
          .text
          .style
          ?.fontSize,
      AppTextRole.supportingText.size,
    );
  });

  testWidgets('ListTextScope.compact 缩小行内标题与副标题', (tester) async {
    await tester.pumpWidget(
      const AppHost(
        child: ListTextScope(
          scale: ListTextScale.compact,
          child: ListRow(title: Text('标题'), subtitle: Text('副标题')),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      tester
          .renderObject<RenderParagraph>(find.text('标题'))
          .text
          .style
          ?.fontSize,
      AppTextRole.body.size,
    );
    expect(
      tester
          .renderObject<RenderParagraph>(find.text('副标题'))
          .text
          .style
          ?.fontSize,
      AppTextRole.caption.size,
    );
  });

  testWidgets('ListTextScope 暴露标题、值、副标题与表头角色', (tester) async {
    late BuildContext context;
    await tester.pumpWidget(
      AppHost(
        child: ListTextScope(
          scale: ListTextScale.compact,
          child: Builder(
            builder: (value) {
              context = value;
              return const SizedBox.shrink();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(context.listRowTitleStyle.fontSize, AppTextRole.body.size);
    expect(context.listRowValueStyle.fontSize, AppTextRole.body.size);
    expect(context.listRowSubtitleStyle.fontSize, AppTextRole.caption.size);
    expect(context.listRowHeaderStyle.fontSize, AppTextRole.caption.size);
  });

  testWidgets('长尾值让出宽度时仍保留标题与尾值，不溢出', (tester) async {
    await tester.pumpWidget(
      const AppHost(
        child: SizedBox(
          width: 260,
          child: ListRow(
            title: Text('一个很长很长很长很长很长的标题'),
            trailing: Text('1234.56 MB'),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.text('一个很长很长很长很长很长的标题'), findsOneWidget);
    expect(find.text('1234.56 MB'), findsOneWidget);
  });
}
