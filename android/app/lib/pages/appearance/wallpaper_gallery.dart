part of 'wallpaper_page.dart';

Future<void> showWallpaperGallery(BuildContext context) {
  return showSheet<void>(
    context: context,
    builder: (_) => const WallpaperGallerySheet(),
  );
}

class WallpaperGalleryRow extends ConsumerWidget {
  const WallpaperGalleryRow({super.key, required this.onOpen});

  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final props = ref.watch(wallpaperPropsProvider);
    final directory = ref.watch(wallpaperDirectoryProvider).value;
    final files = <String>[
      ?props.file,
      for (final item in props.history) ?item.file,
    ].take(3).toList();
    final aspectRatio = wallpaperAreaOf(MediaQuery.sizeOf(context)).aspectRatio;
    return ListItem(
      leading: const Icon(TablerIcons.wallpaper),
      title: Text(context.l10n.backgroundGallery),
      subtitle: Text(
        context.l10n.backgroundGallerySubtitle(
          props.files.length,
          maxWallpaperImages,
        ),
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 4,
        children: [
          if (directory != null && files.isNotEmpty)
            _WallpaperStack(
              directory: directory,
              files: files,
              aspectRatio: aspectRatio,
            ),
          const Icon(TablerIcons.chevron_right, size: 20),
        ],
      ),
      onTap: onOpen,
    );
  }
}

class _WallpaperStack extends StatelessWidget {
  const _WallpaperStack({
    required this.directory,
    required this.files,
    required this.aspectRatio,
  });

  static const _height = 40.0;
  static const _shift = 12.0;

  final String directory;
  final List<String> files;
  final double aspectRatio;

  @override
  Widget build(BuildContext context) {
    final size = Size(_height * aspectRatio, _height);
    final colorScheme = context.colorScheme;
    final radius = BorderRadius.circular(6);
    return SizedBox(
      width: size.width + (files.length - 1) * _shift,
      height: size.height,
      child: Stack(
        children: [
          for (final (index, file) in files.indexed.toList().reversed)
            Positioned(
              left: index * _shift,
              width: size.width,
              height: size.height,
              child: Container(
                clipBehavior: Clip.antiAlias,
                decoration: ShapeDecoration(
                  color: SurfaceLevel.page.colorOf(colorScheme),
                  shape: AppShape.of(radius),
                ),
                foregroundDecoration: ShapeDecoration(
                  shape: AppShape.of(radius).copyWith(
                    side: BorderSide(
                      color: colorScheme.surfaceContainerLowest,
                      width: 1.5,
                    ),
                  ),
                ),
                child: WallpaperThumb(
                  directory: directory,
                  file: file,
                  cacheWidth: (size.width * 2).round(),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class WallpaperGallerySheet extends ConsumerStatefulWidget {
  const WallpaperGallerySheet({super.key});

  @override
  ConsumerState<WallpaperGallerySheet> createState() =>
      _WallpaperGallerySheetState();
}

class _WallpaperGallerySheetState extends ConsumerState<WallpaperGallerySheet> {
  Set<String>? _selected;
  List<String> _order = const [];

  List<String> _arrange(List<String> files) => [
    for (final name in files)
      if (!_order.contains(name)) name,
    for (final name in _order)
      if (files.contains(name)) name,
  ];

  Future<void> _add() async {
    final props = ref.read(wallpaperPropsProvider);
    if (props.files.length >= maxWallpaperImages) {
      showAppSnack(
        context,
        context.l10n.backgroundGalleryLimit(maxWallpaperImages),
        duration: const Duration(milliseconds: 2200),
      );
      return;
    }
    final result = await ref.read(wallpaperPropsProvider.notifier).pickAndAdd();
    if (!mounted) return;
    if (result.status == WallpaperImportStatus.failed) {
      showAppSnack(
        context,
        context.l10n.backgroundImportFailed,
        duration: const Duration(milliseconds: 2200),
      );
    }
  }

  void _handleTap(String file, String? current) {
    final selected = _selected;
    if (selected != null) {
      setState(
        () => _selected = selected.contains(file)
            ? selected.difference({file})
            : {...selected, file},
      );
      return;
    }
    if (file != current) {
      ref.read(wallpaperPropsProvider.notifier).select(file);
    }
  }

  void _handleLongPress(String file) {
    setState(() => _selected = {file});
  }

  Future<void> _deleteSelected(Set<String> files) async {
    if (files.isEmpty) return;
    final confirmed = await showDestructiveConfirm(
      context,
      title: context.l10n.backgroundDeleteTitle,
      message: Text(context.l10n.backgroundDeleteConfirm),
      confirmLabel: context.l10n.backgroundGalleryDelete,
    );
    if (!confirmed || !mounted) return;
    await ref.read(wallpaperPropsProvider.notifier).removeAll(files);
    if (!mounted) return;
    setState(() => _selected = null);
  }

  @override
  Widget build(BuildContext context) {
    final props = ref.watch(wallpaperPropsProvider);
    final directory = ref.watch(wallpaperDirectoryProvider).value;
    final files = _order = _arrange([
      ?props.file,
      for (final item in props.history) ?item.file,
    ]);
    final selected = _selected;
    final l10n = context.l10n;
    final actions = selected == null
        ? [
            if (files.isNotEmpty)
              IconButton(
                onPressed: () => setState(() => _selected = {}),
                tooltip: l10n.backgroundGalleryEdit,
                icon: const Icon(TablerIcons.select_all),
              ),
            IconButton(
              onPressed: _add,
              tooltip: l10n.backgroundAddImage,
              icon: const Icon(TablerIcons.photo_plus),
            ),
          ]
        : [
            IconButton(
              onPressed: () => setState(
                () => _selected = selected.length == files.length
                    ? {}
                    : files.toSet(),
              ),
              tooltip: l10n.commonSelectAll,
              icon: const Icon(TablerIcons.select_all),
            ),
            IconButton(
              onPressed: () => setState(() => _selected = null),
              tooltip: l10n.commonCancel,
              icon: const Icon(TablerIcons.x),
            ),
          ];
    final grid = GridView(
      padding: EdgeInsets.fromLTRB(
        16,
        context.contentTopPadding,
        16,
        16 + MediaQuery.paddingOf(context).bottom,
      ),
      gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
        maxCrossAxisExtent: 120,
        childAspectRatio: 9 / 16,
        mainAxisSpacing: 10,
        crossAxisSpacing: 10,
      ),
      children: [
        if (selected == null) _WallpaperAddTile(onTap: _add),
        if (directory != null)
          for (final file in files)
            _WallpaperTile(
              key: ValueKey(file),
              thumb: WallpaperThumb(
                directory: directory,
                file: file,
                cacheWidth: (120 * MediaQuery.devicePixelRatioOf(context))
                    .round(),
              ),
              isCurrent: file == props.file,
              isChecked: selected?.contains(file),
              onTap: () => _handleTap(file, props.file),
              onLongPress: selected == null
                  ? () => _handleLongPress(file)
                  : null,
            ),
      ],
    );
    return CommonScaffold(
      title: selected == null
          ? l10n.backgroundGallery
          : l10n.backgroundGallerySelected(selected.length),
      actions: actions,
      body: selected == null
          ? grid
          : Column(
              children: [
                Expanded(child: grid),
                Padding(
                  padding: EdgeInsets.fromLTRB(
                    16,
                    8,
                    16,
                    16 + MediaQuery.paddingOf(context).bottom,
                  ),
                  child: SizedBox(
                    width: double.infinity,
                    child: FilledButton.tonalIcon(
                      style: FilledButton.styleFrom(
                        backgroundColor: context.colorScheme.error.withValues(
                          alpha: 0.12,
                        ),
                        foregroundColor: context.colorScheme.error,
                      ),
                      onPressed: selected.isEmpty
                          ? null
                          : () => _deleteSelected(selected),
                      icon: const Icon(TablerIcons.trash, size: 18),
                      label: Text(l10n.backgroundGalleryDelete),
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}

class WallpaperThumb extends StatelessWidget {
  const WallpaperThumb({
    super.key,
    required this.directory,
    required this.file,
    this.cacheWidth,
  });

  final String directory;
  final String file;
  final int? cacheWidth;

  @override
  Widget build(BuildContext context) {
    return Image.file(
      File(p.join(directory, file)),
      fit: BoxFit.cover,
      cacheWidth: cacheWidth,
      errorBuilder: (_, _, _) => ColoredBox(
        color: context.raisedSurfaceLevel.colorOf(context.colorScheme),
        child: Icon(
          TablerIcons.photo_off,
          color: context.colorScheme.onSurfaceVariant,
        ),
      ),
    );
  }
}

class _WallpaperAddTile extends StatelessWidget {
  const _WallpaperAddTile({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Tooltip(
      message: context.l10n.backgroundAddImage,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onTap,
        child: Container(
          decoration: ShapeDecoration(
            color: colorScheme.primary.withValues(alpha: 0.06),
            shape: AppShape.standard.copyWith(
              side: BorderSide(
                color: colorScheme.primary.withValues(alpha: 0.3),
              ),
            ),
          ),
          child: Center(
            child: Icon(TablerIcons.photo_plus, color: colorScheme.primary),
          ),
        ),
      ),
    );
  }
}

class _WallpaperTile extends StatelessWidget {
  const _WallpaperTile({
    super.key,
    required this.thumb,
    required this.isCurrent,
    required this.isChecked,
    required this.onTap,
    this.onLongPress,
  });

  final Widget thumb;
  final bool isCurrent;
  final bool? isChecked;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final checked = isChecked;
    final marked = checked ?? isCurrent;
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: onTap,
      onLongPress: onLongPress,
      child: Container(
        clipBehavior: Clip.antiAlias,
        decoration: ShapeDecoration(
          color: SurfaceLevel.page.colorOf(colorScheme),
          shape: AppShape.standard,
        ),
        foregroundDecoration: ShapeDecoration(
          shape: AppShape.standard.copyWith(
            side: marked
                ? BorderSide(color: colorScheme.primary, width: 2)
                : BorderSide(color: colorScheme.outlineVariant),
          ),
        ),
        child: Stack(
          fit: StackFit.expand,
          children: [
            thumb,
            if (isCurrent)
              Positioned(
                left: 0,
                right: 0,
                bottom: 8,
                child: Center(
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 3,
                    ),
                    decoration: ShapeDecoration(
                      color: colorScheme.surfaceContainerLowest.withValues(
                        alpha: 0.9,
                      ),
                      shape: const StadiumBorder(),
                    ),
                    child: Text(
                      context.l10n.backgroundImageInUse,
                      style: AppTextRole.supportingText
                          .of(context)
                          .copyWith(color: colorScheme.primary),
                    ),
                  ),
                ),
              ),
            if (checked != null)
              Positioned(
                top: 8,
                right: 8,
                child: Container(
                  width: 22,
                  height: 22,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: checked
                        ? colorScheme.primary
                        : colorScheme.scrim.withValues(alpha: 0.2),
                    border: Border.all(
                      color: checked ? colorScheme.primary : Colors.white,
                      width: 1.5,
                    ),
                  ),
                  child: checked
                      ? Icon(
                          TablerIcons.check,
                          size: 14,
                          color: colorScheme.onPrimary,
                        )
                      : null,
                ),
              ),
          ],
        ),
      ),
    );
  }
}
