// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'list.dart';

class _LeadSection extends InheritedWidget {
  _LeadSection({required this.lead, required super.child})
    : super(key: child.key == null ? null : ValueKey(child.key));

  final bool lead;

  static bool? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<_LeadSection>()?.lead;

  @override
  bool updateShouldNotify(_LeadSection oldWidget) => oldWidget.lead != lead;
}

List<Widget> _leading(List<Widget> children, {bool lead = true}) => [
  for (final (index, child) in children.indexed)
    _LeadSection(lead: lead && index == 0, child: child),
];

class SectionsView extends StatelessWidget {
  const SectionsView({
    super.key,
    this.banner,
    required List<Widget> this.children,
    this.bottom = 16,
    this.shrinkWrap = false,
    this.controller,
  }) : itemCount = null,
       itemBuilder = null;

  const SectionsView.builder({
    super.key,
    required int this.itemCount,
    required IndexedWidgetBuilder this.itemBuilder,
    this.bottom = 16,
    this.controller,
  }) : banner = null,
       children = null,
       shrinkWrap = false;

  final Widget? banner;
  final List<Widget>? children;
  final int? itemCount;
  final IndexedWidgetBuilder? itemBuilder;

  final double bottom;
  final bool shrinkWrap;
  final ScrollController? controller;

  @override
  Widget build(BuildContext context) {
    final padding = EdgeInsets.fromLTRB(
      16,
      context.contentTopPadding,
      16,
      bottom + context.bottomInset,
    );
    if (itemBuilder case final itemBuilder?) {
      return PrismListView(
        controller: controller,
        padding: padding,
        itemCount: itemCount!,
        itemBuilder: (context, index) =>
            _LeadSection(lead: index == 0, child: itemBuilder(context, index)),
      );
    }
    return ListView(
      controller: controller,
      shrinkWrap: shrinkWrap,
      padding: padding,
      children: [?banner, ..._leading(children!)],
    );
  }
}

/// [SectionsView] as slivers, with [banner] pinned above them.
class SliverSections extends StatelessWidget {
  const SliverSections({
    super.key,
    this.banner,
    required this.slivers,
    this.header,
    this.padded = true,
    this.bottom,
  });

  final Widget? banner;
  final List<Widget> slivers;
  final Widget? header;
  final bool padded;
  final double? bottom;

  @override
  Widget build(BuildContext context) {
    final top = context.contentTopPadding;
    final banner = this.banner;
    final side = padded ? 16.0 : 0.0;
    final insets = EdgeInsets.symmetric(horizontal: side).copyWith(
      top: banner == null ? top : 0,
      bottom: bottom == null ? 0 : bottom! + context.bottomInset,
    );
    final sections = SliverPadding(
      padding: insets,
      sliver: SliverMainAxisGroup(
        slivers: [
          if (header case final header?) SliverToBoxAdapter(child: header),
          ..._leading(slivers),
        ],
      ),
    );
    if (banner == null) {
      return sections;
    }
    return SliverMainAxisGroup(
      slivers: [
        PinnedHeaderSliver(
          child: Padding(
            padding: EdgeInsets.fromLTRB(16, top, 16, 0),
            child: banner,
          ),
        ),
        sections,
      ],
    );
  }
}

/// Sections one widget lays out together, the first of them maybe a page's.
class SectionColumn extends StatelessWidget {
  const SectionColumn({super.key, required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Column(
    mainAxisSize: MainAxisSize.min,
    children: _leading(children, lead: _LeadSection.maybeOf(context) ?? true),
  );
}

class ListSectionGap extends StatelessWidget {
  const ListSectionGap({super.key});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: _LeadSection.maybeOf(context) == true
          ? 0
          : listHeaderPaddingOf(context).top,
    );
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
  Widget? trailing,
  SectionNote? footer,
  EdgeInsets padding = const EdgeInsets.symmetric(horizontal: 16),
}) {
  return Column(
    children: [
      if (items.isNotEmpty && title != null)
        ListHeader(title: title, actions: actions, trailing: trailing),
      Padding(padding: padding, child: generateGroup(items)),
      if (items.isNotEmpty && footer != null) footer,
    ],
  );
}
