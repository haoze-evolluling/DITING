// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/card.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';

class SettingTextCard extends StatelessWidget {
  final String text;
  final bool? isSelected;
  final VoidCallback onPressed;

  const SettingTextCard(
    this.text, {
    super.key,
    this.isSelected,
    required this.onPressed,
  });

  @override
  Widget build(BuildContext context) {
    return CommonCard(
      onPressed: onPressed,
      isSelected: isSelected,
      fillsSelection: true,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Text(
          text,
          style: AppTextRole.body.of(context).copyWith(
            color: isSelected == true ? context.colorScheme.onPrimary : null,
          ),
        ),
      ),
    );
  }
}
