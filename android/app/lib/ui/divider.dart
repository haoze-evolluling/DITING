// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/context.dart';
import 'package:material_ui/material_ui.dart';

class CommonDivider extends StatelessWidget {
  const CommonDivider({super.key, this.height = 16, this.thickness = 0});

  final double height;
  final double thickness;

  static Color colorOf(BuildContext context) =>
      context.colorScheme.onSurface.withValues(alpha: 0.14);

  static Color subtleColorOf(BuildContext context) =>
      context.colorScheme.onSurface.withValues(alpha: 0.08);

  static BorderSide createBorderSide(BuildContext context) =>
      BorderSide(color: colorOf(context), width: 0);

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: height,
      child: Center(
        child: Container(
          height: thickness,
          decoration: BoxDecoration(
            border: Border(
              bottom: BorderSide(color: colorOf(context), width: thickness),
            ),
          ),
        ),
      ),
    );
  }
}
