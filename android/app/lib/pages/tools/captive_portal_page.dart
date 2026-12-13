part of 'tools_page.dart';

class CaptivePortalPage extends ConsumerWidget {
  const CaptivePortalPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(networkDiagnosticsProvider);
    final notifier = ref.read(networkDiagnosticsProvider.notifier);
    final l10n = context.l10n;
    final captive = state.captive;
    final portalUrl = captive?.portalUrl;
    return CommonScaffold(
      title: l10n.captiveSection,
      body: PageBody(
        children: [
          FormSectionCard(
            title: l10n.toolCheckResults,
            children: [
              if (captive == null)
                _ToolEmptyBody(
                  glyph: TablerIcons.wifi,
                  title: l10n.toolNotRunTitle,
                  body: l10n.captiveEmptyBody,
                )
              else
                _CheckVerdict(
                  icon: captive.state == 'portal'
                      ? TablerIcons.wifi_off
                      : TablerIcons.circle_check,
                  error: captive.state == 'portal',
                  title: _captiveLabel(context, captive.state),
                  detail: captive.portalUrl ?? '',
                ),
            ],
          ),
          _RunButton(
            glyph: TablerIcons.wifi,
            label: l10n.captiveRun,
            runningLabel: l10n.captiveRun,
            running: state.captiveBusy,
            onPressed: notifier.runCaptiveCheck,
          ),
          if (portalUrl != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: TonalButton(
                glyph: TablerIcons.external_link,
                label: l10n.captiveOpenPortal,
                size: TonalButtonSize.section,
                onPressed: () => launchUrl(
                  Uri.parse(portalUrl),
                  mode: LaunchMode.externalApplication,
                ),
              ),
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
