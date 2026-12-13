part of 'tools_page.dart';

class DnsLeakPage extends ConsumerWidget {
  const DnsLeakPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(networkDiagnosticsProvider);
    final notifier = ref.read(networkDiagnosticsProvider.notifier);
    final l10n = context.l10n;
    final leak = state.leak;
    return CommonScaffold(
      title: l10n.dnsLeakSection,
      body: PageBody(
        children: [
          FormSectionCard(
            title: l10n.toolCheckResults,
            children: [
              if (leak == null)
                _ToolEmptyBody(
                  glyph: TablerIcons.shield_lock,
                  title: l10n.toolNotRunTitle,
                  body: l10n.dnsLeakEmptyBody,
                )
              else
                _CheckVerdict(
                  icon: leak.status == 'leak'
                      ? TablerIcons.ban
                      : TablerIcons.circle_check,
                  error: leak.status == 'leak',
                  title: _leakLabel(context, leak.status),
                  detail: _leakReason(context, leak.reason),
                ),
            ],
          ),
          _RunButton(
            glyph: TablerIcons.gauge,
            label: l10n.dnsLeakRun,
            runningLabel: l10n.dnsLeakRun,
            running: state.leakBusy,
            onPressed: notifier.runLeakCheck,
          ),
          if (state.error != null)
            SectionNoteCard(
              text: l10n.networkDiagnosticsFailed,
              tone: SectionNoteTone.error,
              glyph: TablerIcons.alert_circle,
            ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
