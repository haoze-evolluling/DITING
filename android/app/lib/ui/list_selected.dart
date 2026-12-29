// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
part of 'list.dart';

class DecorationListItem extends StatefulWidget {
  final Widget title;
  final Widget? subtitle;
  final Widget? leading;
  final bool useItemIcon;
  final Widget? trailing;
  final bool? isSelected;
  final double? horizontalTitleGap;
  final EdgeInsetsGeometry? contentPadding;
  final VoidCallback? onPressed;
  final double? minVerticalPadding;
  final double? minHeight;
  final bool invalid;
  final bool flat;

  const DecorationListItem({
    super.key,
    this.contentPadding,
    required this.title,
    this.leading,
    this.useItemIcon = false,
    this.trailing,
    this.subtitle,
    this.isSelected,
    this.onPressed,
    this.horizontalTitleGap,
    this.minVerticalPadding,
    this.minHeight,
    this.invalid = false,
    this.flat = false,
  });

  @override
  State<DecorationListItem> createState() => _DecorationListItemState();
}

class _DecorationListItemState extends State<DecorationListItem> {
  final _states = WidgetStatesController();

  @override
  void dispose() {
    _states.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final proxy = ProxyDecoratorProvider.of(context);
    final proxyDecorator = proxy?.isProxyDecorator ?? false;
    final sortable = SortableItem.maybeOf(context);
    final sorting = sortable?.sorting ?? false;
    final position = ItemPositionProvider.of(context)?.position;
    final isStart =
        !widget.flat &&
        [ItemPosition.start, ItemPosition.startAndEnd].contains(position);
    final isEnd =
        !widget.flat &&
        [ItemPosition.end, ItemPosition.startAndEnd].contains(position);
    final borderRadius = widget.flat
        ? BorderRadius.zero
        : AppRadius.vertical(
            top: isStart ? AppCorner.standard : AppCorner.none,
            bottom: isEnd ? AppCorner.standard : AppCorner.none,
          );
    final rowHeight =
        context
            .dependOnInheritedWidgetOfExactType<MeasureScope>()
            ?.measure
            .listRowHeight(ListTextScope.of(context)) ??
        listRowMinHeight;
    final listRow = ListRow(
      leading: widget.leading,
      useItemIcon: widget.useItemIcon,
      leadingIgnoresPointer: sorting,
      title: _ListRowSeparatorStart(child: widget.title),
      subtitle: widget.subtitle,
      trailing: sortable == null
          ? widget.trailing
          : SortableTrailing(item: sortable, child: widget.trailing),
      padding:
          widget.contentPadding ?? const EdgeInsets.only(right: 16, left: 16),
      minVerticalPadding: widget.minVerticalPadding,
      minHeight: widget.minHeight ?? rowHeight,
      horizontalTitleGap: widget.horizontalTitleGap,
    );
    final row = _ListRowSeparator(
      separated: !proxyDecorator && !isEnd && !widget.flat,
      emphasized: widget.invalid,
      states: _states,
      endIndent: 14,
      child: widget.flat
          ? PressSurface(
              fill: Colors.transparent,
              shape: AppShape.of(borderRadius),
              onPressed: proxyDecorator ? null : widget.onPressed,
              statesController: _states,
              inert: sorting,
              clipsChild: true,
              child: listRow,
            )
          : CommonCard(
              shape: AppShape.of(borderRadius),
              isError: widget.invalid,
              isSelected: widget.isSelected,
              padding: EdgeInsets.zero,
              statesController: _states,
              inert: sorting,
              onPressed: proxyDecorator ? null : widget.onPressed,
              child: listRow,
            ),
    );
    if (!proxyDecorator) {
      return row;
    }
    return ClipRSuperellipse(
      borderRadius: AppRadius.all(AppCorner.standard * proxy!.lift),
      child: row,
    );
  }
}
