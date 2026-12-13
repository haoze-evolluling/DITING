part of 'tools_page.dart';

class _ToolField extends StatelessWidget {
  const _ToolField({
    required this.controller,
    required this.hintText,
    required this.glyph,
    this.onSubmitted,
    this.onChanged,
    this.enabled = true,
  });

  final TextEditingController controller;
  final String hintText;
  final IconData glyph;
  final ValueChanged<String>? onSubmitted;

  final ValueChanged<String>? onChanged;
  final bool enabled;

  @override
  Widget build(BuildContext context) {
    return FilledInputTheme(
      child: AppTextField(
        controller: controller,
        enabled: enabled,
        sensitive: true,
        textInputAction: TextInputAction.go,
        onSubmitted: onSubmitted,
        onChanged: onChanged,
        decoration: InputDecoration(
          hintText: hintText,
          prefixIcon: Icon(glyph),
        ),
      ),
    );
  }
}

class _ToolInputRow extends StatelessWidget {
  const _ToolInputRow({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      padding: EdgeInsets.zero,
      minTileHeight: 0,
      minVerticalPadding: 0,
      title: Padding(
        padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
        child: child,
      ),
    );
  }
}

class _ViaTunnelRow extends ConsumerWidget {
  const _ViaTunnelRow({
    required this.storageKey,
    required this.title,
    required this.value,
    this.enabled = true,
  });

  final String storageKey;
  final String title;
  final bool value;
  final bool enabled;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return ListItem.toggle(
      leading: const Icon(TablerIcons.link, size: 20),
      title: Text(title),
      value: value,
      onChanged: enabled
          ? (next) => setNetworkToolFlag(ref, storageKey, next)
          : null,
    );
  }
}

class _RunButton extends StatelessWidget {
  const _RunButton({
    required this.glyph,
    required this.label,
    required this.runningLabel,
    required this.running,
    required this.onPressed,
  });

  final IconData glyph;
  final String label;
  final String runningLabel;
  final bool running;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
      child: TonalButton(
        glyph: glyph,
        label: running ? runningLabel : label,
        size: TonalButtonSize.section,
        onPressed: running ? null : onPressed,
      ),
    );
  }
}

class _ToolEmptyBody extends StatelessWidget {
  const _ToolEmptyBody({
    required this.glyph,
    required this.title,
    required this.body,
  });

  final IconData glyph;
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 24),
      child: Column(
        children: [
          Icon(glyph, size: 28, color: colorScheme.primary),
          const SizedBox(height: 10),
          Text(
            title,
            textAlign: TextAlign.center,
            style: AppTextRole.bodyStrong
                .of(context)
                .copyWith(color: colorScheme.onSurface),
          ),
          const SizedBox(height: 4),
          Text(
            body,
            textAlign: TextAlign.center,
            style: AppTextRole.supportingText.of(context),
          ),
        ],
      ),
    );
  }
}

class _CheckVerdict extends StatelessWidget {
  const _CheckVerdict({
    required this.icon,
    required this.error,
    required this.title,
    required this.detail,
  });

  final IconData icon;
  final bool error;
  final String title;
  final String detail;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final color = error ? colorScheme.error : colorScheme.success;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 12,
        children: [
          Icon(icon, size: 22, color: color),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: 4,
              children: [
                Text(title, style: AppTextRole.rowTitle.of(context)),
                if (detail.isNotEmpty)
                  Text(detail, style: AppTextRole.supportingText.of(context)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

String _leakLabel(BuildContext context, String status) => switch (status) {
  'pass' => context.l10n.dnsLeakPass,
  'leak' => context.l10n.dnsLeakLeak,
  _ => context.l10n.dnsLeakUnknown,
};

String _leakReason(BuildContext context, String reason) => switch (reason) {
  'bypass_upstream' => context.l10n.dnsLeakReasonBypass,
  'proxied_without_identity' => context.l10n.dnsLeakReasonProxied,
  'exit_mismatch' => context.l10n.dnsLeakReasonMismatch,
  'plaintext_dns_egress' => context.l10n.dnsLeakReasonPlaintext,
  _ => context.l10n.dnsLeakReasonInsufficient,
};

String _captiveLabel(BuildContext context, String state) => switch (state) {
  'open' => context.l10n.captiveOpen,
  'portal' => context.l10n.captivePortal,
  _ => context.l10n.captiveUnknown,
};

String _msText(double? value) =>
    value == null ? '—' : '${value.toStringAsFixed(1)} ms';
