import 'dart:async';

import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/search_field.dart';
import 'package:material_ui/material_ui.dart';

class DebouncedSearchField extends StatefulWidget {
  const DebouncedSearchField({
    super.key,
    required this.onChanged,
    this.padding = const EdgeInsets.fromLTRB(16, 12, 16, 0),
    this.duration = const Duration(milliseconds: 250),
    this.hintText,
    this.autofocus = false,
    this.glyph = TablerIcons.search,
  });

  final ValueChanged<String> onChanged;
  final EdgeInsets padding;
  final Duration duration;
  final String? hintText;
  final bool autofocus;
  final IconData glyph;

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
      child: SearchField(
        onChanged: _handleChanged,
        hintText: widget.hintText,
        autofocus: widget.autofocus,
        glyph: widget.glyph,
      ),
    );
  }
}
