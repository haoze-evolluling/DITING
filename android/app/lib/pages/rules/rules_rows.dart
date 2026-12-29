part of 'rules_page.dart';

class _RuleRow extends StatelessWidget {
  const _RuleRow({
    required this.rule,
    required this.kind,
    required this.protected,
    required this.onToggle,
    required this.onEdit,
    required this.onDelete,
    required this.onProtected,
  });

  final MockRule rule;
  final RuleKind kind;

  final bool protected;
  final ValueChanged<bool> onToggle;
  final VoidCallback onEdit;
  final VoidCallback onDelete;
  final VoidCallback onProtected;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final double dim;
    if (protected) {
      dim = 0.75;
    } else if (rule.enabled) {
      dim = 1.0;
    } else {
      dim = 0.5;
    }
    Color fade(Color color) =>
        dim >= 1 ? color : color.withValues(alpha: color.a * dim);
    final pattern = rule.target == null
        ? rule.pattern
        : '${rule.pattern} → ${rule.target}';
    final titleStyle = AppTextRole.rowTitle.of(context);
    final sourceStyle = AppTextRole.supportingText.of(context);
    return ListItem(
      leading: Icon(
        glyphByName(kind.glyphName),
        size: 20,
        color: fade(
          protected ? colorScheme.onSurfaceVariant : colorScheme.primary,
        ),
      ),
      title: Text(
        pattern,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: titleStyle.copyWith(
          color: fade(titleStyle.color ?? colorScheme.onSurface),
          fontFeatures: appTabularFigures,
        ),
      ),
      subtitle: Wrap(
        spacing: 6,
        runSpacing: 4,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          if (rule.important)
            TonalChip(
              label: context.l10n.ruleImportant,
              color: fade(colorScheme.warningContainer),
              foregroundColor: fade(colorScheme.onWarningContainer),
            ),
          if (rule.group case final group?)
            MetaChip(label: group, opacity: dim),
          if (rule.subscriptionName case final name?)
            MetaChip(label: name, opacity: dim),
          if (protected)
            MetaChip(label: context.l10n.ruleReadOnly, opacity: dim),
          Text(
            rule.source.label(context.l10n),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: sourceStyle.copyWith(
              color: fade(sourceStyle.color ?? colorScheme.onSurfaceVariant),
            ),
          ),
        ],
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 2,
        children: [
          CommonSwitch(
            value: rule.enabled,
            onChanged: protected ? null : onToggle,
            opacity: dim,
          ),
          CommonPopupBox(
            targetBuilder: (open) => IconButton(
              tooltip: UiLocalizations.of(context).more,
              onPressed: protected ? onProtected : open,
              icon: Icon(
                TablerIcons.dots,
                color: fade(colorScheme.onSurfaceVariant),
              ),
            ),
            popupBuilder: (_) => CommonPopupMenu(
              items: [
                CommonPopupMenuItem(
                  label: context.l10n.ruleEdit,
                  glyph: TablerIcons.pencil,
                  onPressed: onEdit,
                ),
                CommonPopupMenuItem(
                  label: context.l10n.ruleDelete,
                  glyph: TablerIcons.trash,
                  danger: true,
                  onPressed: onDelete,
                ),
              ],
            ),
          ),
        ],
      ),
      onTap: protected ? onProtected : null,
    );
  }
}
