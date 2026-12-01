import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/dashboard/dashboard_card.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:material_ui/material_ui.dart';

/// 仪表盘编辑态：拖动排序、移除卡片、添加卡片。
///
/// 首页与日志页只提供标题提示、卡片构建和排序回调；[labelOf] 非空时在拖动条
/// 中显示卡片名称。
class DashboardEditList<T> extends StatelessWidget {
  const DashboardEditList({
    super.key,
    required this.items,
    required this.hint,
    required this.onReorder,
    required this.onRemove,
    required this.itemBuilder,
    required this.onAdd,
    this.labelOf,
  });

  final List<T> items;
  final Widget hint;
  final void Function(int oldIndex, int newIndex) onReorder;
  final ValueChanged<T> onRemove;
  final Widget Function(BuildContext context, T item) itemBuilder;
  final VoidCallback onAdd;
  final String Function(BuildContext context, T item)? labelOf;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: dashboardCardGap,
      children: [
        hint,
        if (items.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 32),
            child: NullStatus(
              illustration: NullStatusIllustration.data,
              label: context.l10n.dashboardAllRemovedLabel,
              description: context.l10n.dashboardAllRemovedDescription,
            ),
          )
        else
          ReorderableListView.builder(
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            buildDefaultDragHandles: false,
            itemCount: items.length,
            onReorderItem: onReorder,
            proxyDecorator: (child, index, animation) => Material(
              color: Colors.transparent,
              child: ScaleTransition(
                scale: Tween(begin: 1.0, end: 1.02).animate(animation),
                child: child,
              ),
            ),
            itemBuilder: (context, index) {
              final item = items[index];
              return Padding(
                key: ValueKey(item),
                padding: const EdgeInsets.only(bottom: 12),
                child: DashboardEditBar(
                  bar: Row(
                    children: [
                      ReorderableDragStartListener(
                        index: index,
                        child: const DashboardDragBadge(),
                      ),
                      ..._labelPart(context, item),
                      DashboardRemoveBadge(onPressed: () => onRemove(item)),
                    ],
                  ),
                  child: itemBuilder(context, item),
                ),
              );
            },
          ),
        OutlinedButton.icon(
          onPressed: onAdd,
          icon: Icon(TablerIcons.plus, size: 18, color: colorScheme.primary),
          label: Text(context.l10n.dashboardAddCard),
          style: OutlinedButton.styleFrom(
            minimumSize: const Size.fromHeight(48),
          ),
        ),
      ],
    );
  }

  List<Widget> _labelPart(BuildContext context, T item) {
    final labelOf = this.labelOf;
    if (labelOf == null) return const [Spacer()];
    return [
      const SizedBox(width: 10),
      Expanded(
        child: Text(
          labelOf(context, item),
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: DashboardText.label(context),
        ),
      ),
    ];
  }
}

class DashboardRemoveBadge extends StatelessWidget {
  const DashboardRemoveBadge({super.key, required this.onPressed});

  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Material(
      color: colorScheme.errorContainer,
      shape: AppShape.standard,
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onPressed,
        child: SizedBox(
          width: 28,
          height: 28,
          child: Icon(
            TablerIcons.x,
            size: 16,
            color: colorScheme.onErrorContainer,
          ),
        ),
      ),
    );
  }
}

class DashboardDragBadge extends StatelessWidget {
  const DashboardDragBadge({super.key});

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Material(
      color: colorScheme.surfaceContainerHighest,
      shape: AppShape.standard,
      clipBehavior: Clip.antiAlias,
      child: SizedBox(
        width: 28,
        height: 28,
        child: Icon(
          TablerIcons.grip_vertical,
          size: 16,
          color: colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }
}
