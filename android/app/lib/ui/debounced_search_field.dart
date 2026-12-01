import 'dart:async';

import 'package:diting_android/ui/search_field.dart';
import 'package:material_ui/material_ui.dart';

/// A [SearchField] that reports changes only after the user pauses typing.
class DebouncedSearchField extends StatefulWidget {
  const DebouncedSearchField({
    super.key,
    required this.onChanged,
    this.padding = const EdgeInsets.fromLTRB(16, 12, 16, 0),
    this.duration = const Duration(milliseconds: 250),
  });

  final ValueChanged<String> onChanged;
  final EdgeInsets padding;
  final Duration duration;

  @override
  State<DebouncedSearchField> createState() => _DebouncedSearchFieldState();
}

class _DebouncedSearchFieldState extends State<DebouncedSearchField> {
  Timer? _timer;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  void _handleChanged(String value) {
    _timer?.cancel();
    _timer = Timer(widget.duration, () {
      if (mounted) {
        widget.onChanged(value);
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: widget.padding,
      child: SearchField(onChanged: _handleChanged),
    );
  }
}
