library;

import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// The grip affordance shared by reorderable list rows.
class ReorderDragHandle extends StatelessWidget {
  const ReorderDragHandle({
    super.key,
    required this.index,
    this.enabled = true,
  });

  final int index;
  final bool enabled;

  @override
  Widget build(BuildContext context) {
    return ReorderableDragStartListener(
      index: index,
      enabled: enabled,
      child: const MouseRegion(
        cursor: SystemMouseCursors.grab,
        child: SizedBox.square(
          dimension: kMinInteractiveDimension,
          child: Center(child: Icon(TablerIcons.grip_vertical)),
        ),
      ),
    );
  }
}
