library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/support/input_limits.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

/// Adds a single host-scope rule. Order matters, so the caller appends the
/// answer and lets the user drag it into place afterwards.
class HttpInspectionHostScopeDialog extends StatefulWidget {
  const HttpInspectionHostScopeDialog({super.key, required this.existing});

  final List<String> existing;

  @override
  State<HttpInspectionHostScopeDialog> createState() =>
      _HttpInspectionHostScopeDialogState();
}

class _HttpInspectionHostScopeDialogState
    extends State<HttpInspectionHostScopeDialog> {
  final _controller = TextEditingController();
  bool _duplicate = false;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  String get _text => _controller.text.trim();

  void _submit() {
    final text = _text;
    if (text.isEmpty) {
      return;
    }
    if (widget.existing.contains(text)) {
      setState(() => _duplicate = true);
      return;
    }
    Navigator.of(context).pop(text);
  }

  @override
  Widget build(BuildContext context) {
    final errorStyle = AppTextRole.supportingText
        .of(context)
        .copyWith(color: context.colorScheme.error);
    return CommonDialog(
      title: context.l10n.httpInspHostScopeAddTitle,
      hasFields: true,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(context.l10n.configCancel),
        ),
        TextButton(
          onPressed: _submit,
          child: Text(context.l10n.httpInspHostScopeAdd),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 10,
        children: [
          AppTextField(
            controller: _controller,
            sensitive: true,
            autofocus: true,
            inputFormatters: TextInputLimits.limit(TextInputLimits.rule),
            onChanged: (_) => setState(() => _duplicate = false),
            onSubmitted: (_) => _submit(),
            decoration: InputDecoration(
              labelText: context.l10n.httpInspHostScopeField,
              hintText: '*.example.com',
              helperText: context.l10n.httpInspHostScopeHelper,
              helperMaxLines: 3,
            ),
          ),
          if (_duplicate)
            Text(context.l10n.httpInspHostScopeDuplicate, style: errorStyle),
          Text(
            context.l10n.httpInspHostScopeOrderHint,
            style: AppTextRole.supportingText.of(context),
          ),
        ],
      ),
    );
  }
}
