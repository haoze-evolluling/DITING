// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'list.dart';

class ListItem<T> extends StatelessWidget {
  final Widget? leading;
  final bool useItemIcon;
  final Widget title;
  final Widget? subtitle;
  final EdgeInsets padding;
  final ListTileTitleAlignment tileTitleAlignment;
  final Widget? trailing;
  final _ListItemAction _action;
  final double? horizontalTitleGap;
  final double minVerticalPadding;
  final Color? color;
  final double? minTileHeight;
  final void Function()? onTap;

  const ListItem({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.symmetric(horizontal: 16),
    this.trailing,
    this.horizontalTitleGap,
    this.onTap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = const _DefaultAction();

  ListItem.next({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.symmetric(horizontal: 16),
    this.trailing,
    required Widget widget,
    this.horizontalTitleGap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = _NextAction(widget: widget),
       onTap = null;

  ListItem.options({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.only(left: 16, right: 8),
    required List<T> options,
    required T value,
    required String Function(T value) textBuilder,
    required ValueChanged<T> onChanged,
    this.horizontalTitleGap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = _OptionsAction<T>(
         options: options,
         value: value,
         textBuilder: textBuilder,
         onChanged: onChanged,
       ),
       trailing = null,
       onTap = null;

  ListItem.input({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.symmetric(horizontal: 16),
    this.trailing,
    required String dialogTitle,
    required String value,
    String? suffixText,
    required ValueChanged<String?> onChanged,
    FormFieldValidator<String>? validator,
    int? maxLength,
    TextInputType? keyboardType,
    String? resetValue,
    this.horizontalTitleGap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = _InputAction(
         title: dialogTitle,
         value: value,
         suffixText: suffixText,
         onChanged: onChanged,
         validator: validator,
         maxLength: maxLength,
         keyboardType: keyboardType,
         resetValue: resetValue,
       ),
       onTap = null;

  ListItem.checkbox({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.only(left: 16, right: 8),
    bool value = false,
    ValueChanged<bool?>? onChanged,
    this.horizontalTitleGap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = _CheckboxAction(value: value, onChanged: onChanged),
       trailing = null,
       onTap = null;

  ListItem.toggle({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.useItemIcon = false,
    this.padding = const EdgeInsets.only(left: 16, right: 8),
    required bool value,
    ValueChanged<bool>? onChanged,
    this.horizontalTitleGap,
    this.color,
    this.minTileHeight,
    this.minVerticalPadding = listRowVerticalPadding,
    this.tileTitleAlignment = ListTileTitleAlignment.center,
  }) : _action = _ToggleAction(value: value, onChanged: onChanged),
       trailing = null,
       onTap = null;

  Widget _buildListTile(
    BuildContext context, {
    required ItemPosition? position,
    void Function()? onTap,
    Widget? trailing,
    Widget? leading,
  }) {
    if (position != null) {
      return ItemPositionProvider(
        position: position,
        child: DecorationListItem(
          leading: leading ?? this.leading,
          useItemIcon: useItemIcon,
          title: title,
          subtitle: subtitle,
          trailing: trailing ?? this.trailing,
          contentPadding: padding,
          horizontalTitleGap: horizontalTitleGap,
          onPressed: onTap,
        ),
      );
    }
    return ListTile(
      key: key,
      tileColor: color,
      titleTextStyle: context.listRowTitleStyle,
      subtitleTextStyle: context.listRowSubtitleStyle,
      leading: leading ?? this.leading,
      horizontalTitleGap: horizontalTitleGap,
      title: title,
      minTileHeight: minTileHeight ?? listRowMinHeight,
      minVerticalPadding: minVerticalPadding,
      subtitle: subtitle,
      titleAlignment: tileTitleAlignment,
      onTap: onTap,
      trailing: trailing ?? this.trailing,
      contentPadding: padding,
    );
  }

  Widget get _pageTrailing => trailing ?? const Icon(TablerIcons.chevron_right);

  @override
  Widget build(BuildContext context) {
    final position = ItemPositionProvider.of(context)?.position;
    switch (_action) {
      case final _NextAction nextDelegate:
        final child = nextDelegate.widget;
        if (context.isMobileView && !isSheetPage(context)) {
          return CommonOpenContainer(
            closedRadius: _rowRadiusOf(position),
            closedColor: position == null
                ? Colors.transparent
                : SurfaceLevel.card.colorOf(context.colorScheme),
            closedBuilder: (context, open) => _buildListTile(
              context,
              position: position,
              trailing: _pageTrailing,
              onTap: open,
            ),
            openBuilder: (context, _) => child,
          );
        }
        return _buildListTile(
          context,
          position: position,
          trailing: _pageTrailing,
          onTap: () {
            showNestedExtend(context, builder: (_) => child);
          },
        );
      case final _OptionsAction options:
        final optionsDelegate = options as _OptionsAction<T>;
        PopupOpen? openMenu;
        return _buildListTile(
          context,
          position: position,
          onTap: () => openMenu?.call(),
          trailing: CommonPopupBox(
            bare: true,
            targetBuilder: (open) {
              openMenu = open;
              return _OptionsValueButton(
                label: optionsDelegate.textBuilder(optionsDelegate.value),
                onPressed: open,
              );
            },
            popupBuilder: (_) => CommonPopupMenu(
              items: [
                for (final option in optionsDelegate.options)
                  CommonPopupMenuItem(
                    label: optionsDelegate.textBuilder(option),
                    checked: option == optionsDelegate.value,
                    onPressed: () => optionsDelegate.onChanged(option),
                  ),
              ],
            ),
          ),
        );
      case final _InputAction inputDelegate:
        return _buildListTile(
          context,
          position: position,
          onTap: () async {
            final value = await showFloatingDialog<String>(
              context: Navigator.of(context, rootNavigator: true).context,
              child: InputDialog(
                title: inputDelegate.title,
                value: inputDelegate.value,
                suffixText: inputDelegate.suffixText,
                resetValue: inputDelegate.resetValue,
                inputFormatters: inputDelegate.maxLength == null
                    ? null
                    : TextInputLimits.limit(inputDelegate.maxLength!),
                keyboardType: inputDelegate.keyboardType,
                validator: inputDelegate.validator,
              ),
            );
            inputDelegate.onChanged(value);
          },
        );
      case final _CheckboxAction checkboxDelegate:
        return _buildListTile(
          context,
          position: position,
          onTap: checkboxDelegate.onChanged == null
              ? null
              : () {
                  checkboxDelegate.onChanged!(!checkboxDelegate.value);
                },
          trailing: CommonCheckBox(
            value: checkboxDelegate.value,
            onChanged: checkboxDelegate.onChanged,
          ),
        );
      case final _ToggleAction toggleAction:
        return _buildListTile(
          context,
          position: position,
          onTap: toggleAction.onChanged == null
              ? null
              : () {
                  toggleAction.onChanged!(!toggleAction.value);
                },
          trailing: CommonSwitch(
            value: toggleAction.value,
            onChanged: toggleAction.onChanged,
          ),
        );
      case _DefaultAction():
        return _buildListTile(context, position: position, onTap: onTap);
    }
  }
}

BorderRadius _rowRadiusOf(ItemPosition? position) {
  if (position == null) {
    return BorderRadius.zero;
  }
  final isStart = [
    ItemPosition.start,
    ItemPosition.startAndEnd,
  ].contains(position);
  final isEnd = [ItemPosition.end, ItemPosition.startAndEnd].contains(position);
  return AppRadius.vertical(
    top: isStart ? AppCorner.standard : AppCorner.none,
    bottom: isEnd ? AppCorner.standard : AppCorner.none,
  );
}

const _optionsValueMaxWidth = 160.0;

class _OptionsValueButton extends StatelessWidget {
  const _OptionsValueButton({required this.label, required this.onPressed});

  final String label;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    return TextButton(
      onPressed: onPressed,
      style: TextButton.styleFrom(
        foregroundColor: context.colorScheme.onSurfaceVariant,
        textStyle: AppTextRole.rowTitle.of(context),
        padding: const EdgeInsets.symmetric(horizontal: 8),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: _optionsValueMaxWidth),
            child: PopupValueText(
              label,
              alignment: AlignmentDirectional.centerEnd,
            ),
          ),
          const Icon(TablerIcons.selector),
        ],
      ),
    );
  }
}

({Color fill, BorderSide side}) _headerPillSurface(BuildContext context) {
  final colorScheme = context.colorScheme;
  final translucent = PageBackgroundScope.isActiveOf(context);
  final opacity = PageBackgroundScope.opacityOf(context);
  final fill = SurfaceLevel.inset.colorOf(colorScheme);
  return (
    fill: opacity == null ? fill : fill.withValues(alpha: opacity),
    side: translucent
        ? PageBackgroundScope.borderSideOf(colorScheme)
        : BorderSide.none,
  );
}

class ListHeader extends StatelessWidget {
  static const _trailingHeight = 36.0;
  static const _labelPadding = EdgeInsets.symmetric(
    horizontal: 10,
    vertical: 4,
  );

  final String title;
  final String? caption;
  final List<IconButtonData> actions;
  final Widget? trailing;
  final EdgeInsets? padding;

  const ListHeader({
    super.key,
    required this.title,
    this.caption,
    this.padding,
    this.actions = const [],
    this.trailing,
  });

  Widget _buildTitle(BuildContext context, TextStyle style) {
    final colorScheme = context.colorScheme;
    final label = Padding(
      padding: _labelPadding * 1.mAp(context),
      child: Text(
        title,
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
        style: style,
      ),
    );
    if (LiquidGlassScope.of(context)) {
      return LiquidGlass(
        style: LiquidGlassStyle.regular(colorScheme),
        child: label,
      );
    }
    final surface = _headerPillSurface(context);
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: surface.fill,
        shape: AppShape.standard.copyWith(side: surface.side),
      ),
      child: label,
    );
  }

  @override
  Widget build(BuildContext context) {
    final padding = this.padding ?? listHeaderPaddingOf(context);
    final header = ListTextScope.of(context).header;
    final lineHeight = MeasureScope.of(context).textHeight(header);
    final caption = this.caption;
    final grows = trailing != null;
    final overhang = caption == null && grows
        ? (_trailingHeight - lineHeight) / 2
        : 0.0;
    final titleText = _buildTitle(context, header.of(context));
    return HeaderWithActions(
      padding: EdgeInsets.fromLTRB(
        padding.left,
        _LeadSection.maybeOf(context) == true
            ? 0
            : math.max(0, padding.top - overhang),
        padding.right,
        grows
            ? math.max(listHeaderGap, padding.bottom - overhang)
            : padding.bottom,
      ),
      actions: actions,
      gap: 12,
      child: ConstrainedBox(
        constraints: BoxConstraints(minHeight: grows ? _trailingHeight : 0),
        child: Row(
          spacing: 12,
          children: [
            Expanded(
              child: Align(
                alignment: AlignmentDirectional.centerStart,
                child: caption == null
                    ? titleText
                    : Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        spacing: 2,
                        children: [
                          titleText,
                          Text(caption, style: context.listRowSubtitleStyle),
                        ],
                      ),
              ),
            ),
            ?trailing,
          ],
        ),
      ),
    );
  }
}

/// A header's [child] with its actions as pills at the end, the last pill's
/// edge on the end inset and the pills centered on the title line, so the
/// child sits where it does without them.
class HeaderWithActions extends StatelessWidget {
  static const _glyphSize = 22.0;
  static const _actionSize = 36.0;
  static const _actionGap = 6.0;
  static const _reach = (_actionSize - _glyphSize) / 2;

  final EdgeInsetsGeometry padding;
  final List<IconButtonData> actions;
  final double gap;
  final Widget child;

  const HeaderWithActions({
    super.key,
    required this.padding,
    required this.actions,
    required this.gap,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    if (actions.isEmpty) {
      return Padding(padding: this.padding, child: child);
    }
    final direction = Directionality.of(context);
    final padding = this.padding.resolve(direction);
    final actionsWidth =
        _actionSize * actions.length + _actionGap * (actions.length - 1);
    final row = Padding(
      padding: padding,
      child: Row(
        spacing: gap,
        children: [
          Expanded(child: child),
          SizedBox(width: actionsWidth),
        ],
      ),
    );
    final reachTop = math.max(0.0, padding.top - _reach);
    final glyphShift = padding.top - padding.bottom - reachTop;
    final end = direction == TextDirection.rtl ? padding.left : padding.right;
    return Stack(
      clipBehavior: Clip.none,
      children: [
        row,
        PositionedDirectional(
          top: reachTop,
          bottom: 0,
          end: end,
          child: _HeaderActions(actions: actions, shift: glyphShift / 2),
        ),
      ],
    );
  }
}

class _HeaderActions extends StatelessWidget {
  const _HeaderActions({required this.actions, required this.shift});

  final List<IconButtonData> actions;
  final double shift;

  ButtonStyle _buttonStyle(BuildContext context) {
    final colorScheme = context.colorScheme;
    final base = IconButton.styleFrom(
      foregroundColor: colorScheme.primary,
      disabledForegroundColor: colorScheme.primary.withValues(alpha: 0.38),
      minimumSize: const Size.square(HeaderWithActions._actionSize),
      fixedSize: const Size.square(HeaderWithActions._actionSize),
      padding: EdgeInsets.zero,
      iconSize: HeaderWithActions._glyphSize,
      visualDensity: VisualDensity.standard,
      tapTargetSize: MaterialTapTargetSize.shrinkWrap,
      shape: AppShape.standard,
    );
    if (LiquidGlassScope.of(context)) {
      return base
          .merge(
            LiquidGlass.buttonStyle(
              (_) => LiquidGlassStyle.regular(colorScheme),
            ),
          )
          .merge(
            const ButtonStyle(
              splashFactory: NoSplash.splashFactory,
              overlayColor: WidgetStatePropertyAll(Colors.transparent),
            ),
          );
    }
    final surface = _headerPillSurface(context);
    return base
        .merge(
          IconButton.styleFrom(
            backgroundColor: surface.fill,
            disabledBackgroundColor: surface.fill,
          ),
        )
        .merge(
          ButtonStyle(
            side: WidgetStateProperty.resolveWith(
              (states) => states.contains(WidgetState.focused)
                  ? focusRingSide(colorScheme, fill: surface.fill)
                  : surface.side,
            ),
          ),
        );
  }

  Widget _button(
    BuildContext context,
    IconButtonData data,
    VoidCallback? onPressed,
  ) {
    final Widget icon;
    if (data.isLoading) {
      icon = const CommonCircleLoading(size: HeaderWithActions._glyphSize);
    } else {
      icon = Icon(
        data.resolveGlyph(selectedFallback: TablerIcons.check),
        size: HeaderWithActions._glyphSize,
        fill: 0,
      );
    }
    return IconButton(
      tooltip: data.tooltip,
      isSelected: data.isSelected,
      style: _buttonStyle(context),
      onPressed: data.isLoading ? null : onPressed,
      icon: icon,
    );
  }

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        for (final (index, data) in actions.indexed) ...[
          if (index > 0) const SizedBox(width: HeaderWithActions._actionGap),
          Transform.translate(
            offset: Offset(0, shift),
            child: SizedBox.square(
              dimension: HeaderWithActions._actionSize,
              child: switch (data.menuItems) {
                null => _button(context, data, data.onPressed),
                final menuItems => CommonPopupBox(
                  targetBuilder: (open) => _button(context, data, open),
                  popupBuilder: (_) => CommonPopupMenu(items: menuItems()),
                ),
              },
            ),
          ),
        ],
      ],
    );
  }
}
