// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'list.dart';

class ListSectionGap extends StatelessWidget {
  const ListSectionGap({super.key});

  @override
  Widget build(BuildContext context) {
    return SizedBox(height: listHeaderPaddingOf(context).top);
  }
}

Widget generateGroup(Iterable<Widget> items) {
  return Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      ...items.mapIndexed<Widget>(
        (index, item) => ItemPositionProvider(
          position: ItemPosition.get(index, items.length),
          child: item,
        ),
      ),
    ],
  );
}

Widget generateSection({
  String? title,
  required Iterable<Widget> items,
  List<IconButtonData> actions = const [],
  SectionNoteCard? footer,
  EdgeInsets padding = const EdgeInsets.symmetric(horizontal: 16),
}) {
  return Column(
    children: [
      if (items.isNotEmpty && title != null)
        ListHeader(title: title, actions: actions),
      Padding(padding: padding, child: generateGroup(items)),
      if (items.isNotEmpty && footer != null) footer,
    ],
  );
}
