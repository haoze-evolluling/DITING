// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:flutter/widgets.dart';

class ActivateBox extends StatelessWidget {
  final Widget child;
  final bool active;

  const ActivateBox({super.key, required this.child, this.active = false});

  @override
  Widget build(BuildContext context) {
    return IgnorePointer(ignoring: !active, child: child);
  }
}
