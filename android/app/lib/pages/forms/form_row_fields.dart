part of 'form_page.dart';

class FormRowTextField extends StatelessWidget {
  static const double _cursorWidth = 2;
  static const double _caretMargin = 1 + _cursorWidth;

  const FormRowTextField({
    super.key,
    required this.title,
    this.titleTrailing,
    this.value,
    this.controller,
    this.initialValue,
    this.focusNode,
    this.hintText,
    this.keyboardType,
    this.textInputAction,
    this.inputFormatters,
    this.obscureText = false,
    this.autofocus = false,
    this.machineText = false,
    this.sensitive = false,
    this.invalid = false,
    this.trailingAction,
    this.onChanged,
    this.onFieldSubmitted,
  });

  final String title;
  final Widget? titleTrailing;
  final String? value;
  final TextEditingController? controller;
  final String? initialValue;
  final FocusNode? focusNode;
  final String? hintText;
  final TextInputType? keyboardType;
  final TextInputAction? textInputAction;
  final List<TextInputFormatter>? inputFormatters;
  final bool obscureText;
  final bool autofocus;

  final bool machineText;

  final bool sensitive;

  final bool invalid;

  final Widget? trailingAction;

  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onFieldSubmitted;

  @override
  Widget build(BuildContext context) {
    final towardEnd = Directionality.of(context) == TextDirection.ltr
        ? 1.0
        : -1.0;
    final action = trailingAction;
    final field = InputDecorationTheme(
      data: InputDecorationTheme.of(context)
          .copyWith(floatingLabelBehavior: FloatingLabelBehavior.never),
      child: Transform.translate(
        offset: Offset(_caretMargin * towardEnd, 0),
        child: _buildField(context),
      ),
    );
    return FormRow(
      title: title,
      titleTrailing: titleTrailing,
      invalid: invalid,
      trailing: action == null
          ? field
          : Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Flexible(child: field),
                action,
              ],
            ),
    );
  }

  Widget _buildField(BuildContext context) {
    final hintText = this.hintText;
    final colorScheme = context.colorScheme;
    final style = machineText
        ? AppTextRole.rowTitle
              .of(context)
              .copyWith(fontFeatures: appTabularFigures)
        : null;
    return AppTextFormField(
      controller: controller,
      initialValue: controller == null ? (initialValue ?? value) : null,
      focusNode: focusNode,
      keyboardType: keyboardType,
      textInputAction: textInputAction,
      inputFormatters: inputFormatters,
      obscureText: obscureText,
      autofocus: autofocus,
      sensitive: machineText || sensitive,
      onChanged: onChanged,
      onFieldSubmitted: onFieldSubmitted,
      textAlign: TextAlign.end,
      cursorWidth: _cursorWidth,
      style: style,
      decoration: InputDecoration.collapsed(
        hintText: null,
        border: const NoInputBorder(),
        hint: hintText == null
            ? null
            : Padding(
                padding: const EdgeInsetsDirectional.only(end: _caretMargin),
                child: Text(
                  hintText,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  textAlign: TextAlign.end,
                  style: AppTextRole.body
                      .of(context)
                      .copyWith(
                        color: colorScheme.onSurfaceVariant,
                        fontFeatures: machineText ? appTabularFigures : null,
                      ),
                ),
              ),
      ),
    );
  }
}

class FormRowSecretTextField extends StatefulWidget {
  const FormRowSecretTextField({
    super.key,
    required this.title,
    required this.controller,
    this.focusNode,
    this.hintText,
    this.textInputAction,
    this.inputFormatters,
    this.invalid = false,
    this.onChanged,
    this.onFieldSubmitted,
  });

  final String title;
  final TextEditingController controller;
  final FocusNode? focusNode;
  final String? hintText;
  final TextInputAction? textInputAction;
  final List<TextInputFormatter>? inputFormatters;
  final bool invalid;
  final ValueChanged<String>? onChanged;
  final ValueChanged<String>? onFieldSubmitted;

  @override
  State<FormRowSecretTextField> createState() => _FormRowSecretTextFieldState();
}

class _FormRowSecretTextFieldState extends State<FormRowSecretTextField> {
  bool _obscure = true;

  @override
  Widget build(BuildContext context) {
    final localizations = UiLocalizations.of(context);
    return FormRowTextField(
      title: widget.title,
      controller: widget.controller,
      focusNode: widget.focusNode,
      hintText: widget.hintText,
      obscureText: _obscure,
      sensitive: true,
      textInputAction: widget.textInputAction,
      inputFormatters: widget.inputFormatters,
      invalid: widget.invalid,
      onChanged: widget.onChanged,
      onFieldSubmitted: widget.onFieldSubmitted,
      trailingAction: CommonMinIconButtonTheme(
        child: IconButton(
          tooltip: _obscure
              ? localizations.showPassword
              : localizations.hidePassword,
          icon: Icon(_obscure ? TablerIcons.eye : TablerIcons.eye_off),
          onPressed: () => setState(() => _obscure = !_obscure),
        ),
      ),
    );
  }
}
