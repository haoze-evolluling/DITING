import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/dialog.dart';
import 'package:diting_android/ui/font.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';

const double _timeItemExtent = 44;
const double _timeWheelHeight = _timeItemExtent * 5;

Future<int?> showCommonTimePicker({
  required BuildContext context,
  required int initialMinutes,
  required String title,
  required String confirmLabel,
  required String cancelLabel,
}) {
  return showFloatingDialog<int>(
    context: context,
    child: CommonTimePickerDialog(
      initialMinutes: initialMinutes,
      title: title,
      confirmLabel: confirmLabel,
      cancelLabel: cancelLabel,
    ),
  );
}

class CommonTimePickerDialog extends StatefulWidget {
  const CommonTimePickerDialog({
    super.key,
    required this.initialMinutes,
    required this.title,
    required this.confirmLabel,
    required this.cancelLabel,
  });

  final int initialMinutes;
  final String title;
  final String confirmLabel;
  final String cancelLabel;

  @override
  State<CommonTimePickerDialog> createState() => _CommonTimePickerDialogState();
}

class _CommonTimePickerDialogState extends State<CommonTimePickerDialog> {
  late int _hour;
  late int _minute;
  late final FixedExtentScrollController _hourController;
  late final FixedExtentScrollController _minuteController;

  @override
  void initState() {
    super.initState();
    final minutes = widget.initialMinutes.clamp(0, 24 * 60 - 1);
    _hour = minutes ~/ 60;
    _minute = minutes % 60;
    _hourController = FixedExtentScrollController(initialItem: _hour);
    _minuteController = FixedExtentScrollController(initialItem: _minute);
  }

  @override
  void dispose() {
    _hourController.dispose();
    _minuteController.dispose();
    super.dispose();
  }

  void _submit() {
    popFloatingDialog(context, _hour * 60 + _minute);
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final highlight = context.raisedSurfaceLevel.colorOf(colorScheme);
    return CommonDialog(
      title: widget.title,
      actions: [
        TextButton(
          onPressed: () => popFloatingDialog(context),
          child: Text(widget.cancelLabel),
        ),
        TextButton(onPressed: _submit, child: Text(widget.confirmLabel)),
      ],
      child: SizedBox(
        height: _timeWheelHeight,
        child: Stack(
          alignment: Alignment.center,
          children: [
            Positioned.fill(
              child: Center(
                child: Container(
                  width: 184,
                  height: _timeItemExtent,
                  decoration: ShapeDecoration(
                    color: highlight,
                    shape: AppShape.standard,
                  ),
                ),
              ),
            ),
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                _TimeWheel(
                  count: 24,
                  controller: _hourController,
                  selected: _hour,
                  onChanged: (value) => setState(() => _hour = value),
                ),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 6),
                  child: Text(
                    ':',
                    style: AppTextRole.cardTitle
                        .of(context)
                        .copyWith(color: colorScheme.onSurfaceVariant),
                  ),
                ),
                _TimeWheel(
                  count: 60,
                  controller: _minuteController,
                  selected: _minute,
                  onChanged: (value) => setState(() => _minute = value),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _TimeWheel extends StatelessWidget {
  const _TimeWheel({
    required this.count,
    required this.controller,
    required this.selected,
    required this.onChanged,
  });

  final int count;
  final FixedExtentScrollController controller;
  final int selected;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final selectedStyle = AppTextRole.cardTitle
        .of(context)
        .toTabular
        .copyWith(color: colorScheme.onSurface);
    final style = AppTextRole.body
        .of(context)
        .toTabular
        .copyWith(color: colorScheme.onSurfaceVariant);
    return SizedBox(
      width: 72,
      height: _timeWheelHeight,
      child: ListWheelScrollView.useDelegate(
        controller: controller,
        physics: const FixedExtentScrollPhysics(),
        itemExtent: _timeItemExtent,
        diameterRatio: 1.6,
        perspective: 0.003,
        squeeze: 1,
        overAndUnderCenterOpacity: 0.45,
        onSelectedItemChanged: onChanged,
        childDelegate: ListWheelChildBuilderDelegate(
          childCount: count,
          builder: (context, index) {
            final isSelected = index == selected;
            return Center(
              child: Text(
                index.toString().padLeft(2, '0'),
                style: isSelected ? selectedStyle : style,
              ),
            );
          },
        ),
      ),
    );
  }
}
