library;

import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/theme/colors.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/appearance/color_palette_picker.dart';
import 'package:diting_android/widgets/appearance/theme_preview.dart';
import 'package:diting_android/widgets/confirm_dialog.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ThemeColorPage extends ConsumerWidget {
  const ThemeColorPage({super.key});

  static const _gap = 16.0;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final state = ref.watch(themeColorProvider);
    final systemColor = ref.watch(systemColorProvider);
    final notifier = ref.read(themeColorProvider.notifier);
    final brightness = Theme.of(context).brightness;
    final dynamicAvailable = systemColor != null;

    Future<void> add() async {
      if (state.colors.length >= maxThemeColors) {
        showAppSnack(
          context,
          l10n.appearanceColorLimit(maxThemeColors),
          duration: const Duration(milliseconds: 1800),
        );
        return;
      }
      final color = await showFloatingDialog<int>(
        context: context,
        child: const _AddColorDialog(),
      );
      if (color == null || !context.mounted) {
        return;
      }
      if (!notifier.add(color)) {
        final exists = ref.read(themeColorProvider).colors.contains(color);
        showAppSnack(
          context,
          exists
              ? l10n.appearanceColorExists
              : l10n.appearanceColorLimit(maxThemeColors),
          duration: const Duration(milliseconds: 1800),
        );
      }
    }

    Future<void> remove(int color) async {
      final confirmed = await showDestructiveConfirm(
        context,
        title: l10n.appearanceColorDeleteTitle,
        message: Text(l10n.appearanceColorDeleteMessage),
      );
      if (confirmed) {
        notifier.remove(color);
      }
    }

    return CommonScaffold(
      title: l10n.appearancePaletteTitle,
      body: PageBody(
        children: [
          ListHeader(
            title: l10n.appearancePaletteInfoLabel,
            trailing: dynamicAvailable
                ? _DynamicColorButton(label: l10n.appearanceDynamicColor)
                : null,
            actions: [
              if (!state.isDefault)
                IconButtonData(
                  glyph: TablerIcons.rotate_clockwise,
                  tooltip: l10n.commonReset,
                  onPressed: notifier.reset,
                ),
            ],
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: CommonCard(
              inert: true,
              padding: const EdgeInsets.all(16),
              child: LayoutBuilder(
                builder: (context, constraints) {
                  final columns = math.max(
                    (constraints.maxWidth / 96).ceil(),
                    3,
                  );
                  final width =
                      (constraints.maxWidth - (columns - 1) * _gap) / columns;
                  return Wrap(
                    spacing: _gap,
                    runSpacing: _gap,
                    children: [
                      _PaletteSwatch(
                        width: width,
                        seed: systemColor ?? defaultPrimaryColor,
                        label: dynamicAvailable
                            ? l10n.appearanceDynamicColor
                            : l10n.commonFollowSystem,
                        selected: state.selected == null,
                        dynamic: true,
                        brightness: brightness,
                        onPressed: () => notifier.select(null),
                      ),
                      for (final color in state.colors)
                        _PaletteSwatch(
                          width: width,
                          seed: Color(color),
                          label: themeColorHex(color),
                          selected: state.selected == color,
                          brightness: brightness,
                          onPressed: () => notifier.select(color),
                          onLongPress: () => remove(color),
                        ),
                      _AddSwatch(
                        width: width,
                        label: l10n.appearanceAddColor,
                        onPressed: add,
                      ),
                    ],
                  );
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _DynamicColorButton extends StatelessWidget {
  const _DynamicColorButton({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return TonalButton(
      size: TonalButtonSize.compact,
      label: label,
      onPressed: null,
      backgroundColor: colorScheme.onSurface.withValues(alpha: 0.12),
      foregroundColor: colorScheme.onSurfaceVariant,
      disabledForegroundColor: colorScheme.onSurfaceVariant,
    );
  }
}

class _PaletteSwatch extends StatelessWidget {
  const _PaletteSwatch({
    required this.width,
    required this.seed,
    required this.label,
    required this.selected,
    required this.brightness,
    required this.onPressed,
    this.onLongPress,
    this.dynamic = false,
  });

  final double width;
  final Color seed;
  final String label;
  final bool selected;
  final Brightness brightness;
  final VoidCallback onPressed;
  final VoidCallback? onLongPress;
  final bool dynamic;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final scheme = demoColorScheme(seed: seed, brightness: brightness);
    return Semantics(
      label: label,
      selected: selected,
      button: true,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onLongPress: onLongPress,
        child: SizedBox.square(
          dimension: width,
          child: PressSurface(
            fill: selected
                ? colorScheme.secondaryContainer
                : SurfaceLevel.card.colorOf(colorScheme),
            shape: AppShape.standard,
            side: selected
                ? BorderSide(color: colorScheme.primary, width: 2)
                : BorderSide(color: colorScheme.outlineVariant),
            ringColor: colorScheme.primary,
            padding: const EdgeInsets.all(8),
            minimum: const BoxConstraints(minWidth: 48, minHeight: 48),
            onPressed: onPressed,
            selected: selected,
            childFills: true,
            child: Stack(
              fit: StackFit.expand,
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(36),
                  child: _ColorQuadrants(
                    primary: scheme.primary,
                    secondary: scheme.secondary,
                    tertiary: scheme.tertiary,
                  ),
                ),
                if (selected)
                  Center(child: _SwatchCheck(colorScheme: colorScheme)),
                if (dynamic)
                  Positioned(
                    right: 0,
                    bottom: 0,
                    child: _PickerBadge(colorScheme: colorScheme),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ColorQuadrants extends StatelessWidget {
  const _ColorQuadrants({
    required this.primary,
    required this.secondary,
    required this.tertiary,
  });

  final Color primary;
  final Color secondary;
  final Color tertiary;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(child: ColoredBox(color: primary)),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Expanded(child: ColoredBox(color: secondary)),
              Expanded(child: ColoredBox(color: tertiary)),
            ],
          ),
        ),
      ],
    );
  }
}

class _SwatchCheck extends StatelessWidget {
  const _SwatchCheck({required this.colorScheme});

  final ColorScheme colorScheme;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 30,
      height: 30,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: colorScheme.inversePrimary.withValues(alpha: 0.9),
        shape: BoxShape.circle,
      ),
      child: Icon(
        TablerIcons.check,
        size: 17,
        color: colorScheme.onSurface,
      ),
    );
  }
}

class _PickerBadge extends StatelessWidget {
  const _PickerBadge({required this.colorScheme});

  final ColorScheme colorScheme;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 24,
      height: 24,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: colorScheme.surface.withValues(alpha: 0.85),
        shape: BoxShape.circle,
      ),
      child: Icon(
        TablerIcons.color_picker,
        size: 15,
        color: colorScheme.onSurfaceVariant,
      ),
    );
  }
}

class _AddSwatch extends StatelessWidget {
  const _AddSwatch({
    required this.width,
    required this.label,
    required this.onPressed,
  });

  final double width;
  final String label;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Semantics(
      label: label,
      button: true,
      child: SizedBox.square(
        dimension: width,
        child: PressSurface(
          fill: context.raisedSurfaceLevel.colorOf(colorScheme),
          shape: AppShape.standard,
          ringColor: colorScheme.primary,
          padding: const EdgeInsets.all(4),
          minimum: const BoxConstraints(minWidth: 48, minHeight: 48),
          onPressed: onPressed,
          childFills: true,
          child: Center(
            child: Icon(
              TablerIcons.plus,
              size: 32,
              color: colorScheme.primary,
            ),
          ),
        ),
      ),
    );
  }
}

class _AddColorDialog extends StatefulWidget {
  const _AddColorDialog();

  @override
  State<_AddColorDialog> createState() => _AddColorDialogState();
}

class _AddColorDialogState extends State<_AddColorDialog> {
  final _color = ValueNotifier<Color>(const Color(0xFF1E293B));

  @override
  void dispose() {
    _color.dispose();
    super.dispose();
  }

  Future<void> _editHex() async {
    final l10n = context.l10n;
    final raw = await showFloatingDialog<String>(
      context: context,
      child: InputDialog(
        title: l10n.appearanceColor,
        value: themeColorHex(_color.value.toARGB32()),
        hintText: '#000000 / rgb(0,0,0)',
        validator: (value) => _parseColor(value ?? '') == null
            ? l10n.appearanceColorFormatError
            : null,
      ),
    );
    final parsed = raw == null ? null : _parseColor(raw);
    if (parsed != null) {
      _color.value = parsed;
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return CommonDialog(
      title: l10n.appearanceAddColor,
      actions: [
        TextButton(
          onPressed: () => popFloatingDialog(context),
          child: Text(l10n.uiCancel),
        ),
        TextButton(
          onPressed: () =>
              popFloatingDialog(context, _color.value.toARGB32()),
          child: Text(l10n.commonSave),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          SizedBox(
            width: 250,
            height: 250,
            child: ColorPalettePicker(controller: _color),
          ),
          const SizedBox(height: 16),
          ValueListenableBuilder(
            valueListenable: _color,
            builder: (context, color, _) {
              return TonalButton(
                size: TonalButtonSize.section,
                label: themeColorHex(color.toARGB32()),
                backgroundColor: color,
                foregroundColor: color.computeLuminance() > 0.5
                    ? Colors.black
                    : Colors.white,
                onPressed: _editHex,
              );
            },
          ),
        ],
      ),
    );
  }
}

final _hex6RegExp = RegExp(r'^#?[0-9a-f]{6}$');

final _hex8RegExp = RegExp(r'^#?[0-9a-f]{8}$');

final _rgbRegExp = RegExp(
  r'^rgba?\((\d+),(\d+),(\d+)(?:,([\d.]+))?\)$',
);

Color? _parseColor(String input) {
  final clean = input.trim().replaceAll(' ', '').toLowerCase();
  if (_hex6RegExp.hasMatch(clean)) {
    final hex = clean.startsWith('#') ? clean.substring(1) : clean;
    final parsed = int.tryParse('FF$hex', radix: 16);
    return parsed == null ? null : Color(parsed);
  }
  if (_hex8RegExp.hasMatch(clean)) {
    final hex = clean.startsWith('#') ? clean.substring(1) : clean;
    final parsed = int.tryParse(hex, radix: 16);
    return parsed == null ? null : Color(parsed);
  }
  final match = _rgbRegExp.firstMatch(clean);
  if (match != null) {
    final r = int.tryParse(match.group(1)!);
    final g = int.tryParse(match.group(2)!);
    final b = int.tryParse(match.group(3)!);
    if (r == null || g == null || b == null) {
      return null;
    }
    final alphaText = match.group(4);
    final alpha = alphaText == null ? 1.0 : (double.tryParse(alphaText) ?? 1);
    final alphaValue = (alpha * 255).round().clamp(0, 255);
    return Color.fromARGB(
      alphaValue,
      r.clamp(0, 255),
      g.clamp(0, 255),
      b.clamp(0, 255),
    );
  }
  return null;
}
