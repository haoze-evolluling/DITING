part of 'tools_page.dart';

class DnsLookupPage extends ConsumerStatefulWidget {
  const DnsLookupPage({super.key});

  @override
  ConsumerState<DnsLookupPage> createState() => _DnsLookupPageState();
}

enum _DnsServerMode {
  system,
  custom;

  String label(AppL10n l10n) => switch (this) {
    system => l10n.toolDnsSystem,
    custom => l10n.toolDnsCustom,
  };
}

class _DnsLookupPageState extends ConsumerState<DnsLookupPage> {
  static const _ipv4Label = 'A (IPv4)';
  static const _ipv6Label = 'AAAA (IPv6)';

  final _domain = TextEditingController();
  final _server = TextEditingController();
  var _running = false;
  var _ipv4 = true;
  var _serverMode = _DnsServerMode.system;
  DnsLookupResult? _result;
  String? _hostError;

  String get _recordTypeLabel => _ipv4 ? _ipv4Label : _ipv6Label;

  @override
  void dispose() {
    _domain.dispose();
    _server.dispose();
    super.dispose();
  }

  Future<void> _run() async {
    if (_running) {
      return;
    }
    final resolved = resolveProbeHost(_domain.text);
    if (resolved.error != null) {
      setState(() => _hostError = resolved.error);
      return;
    }
    final viaTunnel = ref.read(networkToolFlagsProvider).dnsLookupViaTunnel;
    final server = !viaTunnel && _serverMode == _DnsServerMode.custom
        ? _server.text.trim()
        : null;
    if (server != null && server.isEmpty) {
      setState(() => _hostError = context.l10n.toolCustomDnsError);
      return;
    }
    setState(() {
      _hostError = null;
      _running = true;
      _result = null;
    });
    final result = await ref
        .read(diagnosticsRunnerProvider)
        .lookupDns(
          resolved.host,
          viaTunnel: viaTunnel,
          ipv4: _ipv4,
          server: server,
        );
    if (!mounted) {
      return;
    }
    setState(() {
      _running = false;
      _result = result;
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final flags = ref.watch(networkToolFlagsProvider);
    final result = _result;
    final showServerMode = !flags.dnsLookupViaTunnel;
    final showEmpty = result == null && !_running && _hostError == null;
    final sourceFailed =
        result != null && (result.error != null || result.source == 'blocked');
    return CommonScaffold(
      title: l10n.toolDnsLookup,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.toolDnsSettings,
            items: [
              _ToolInputRow(
                child: _ToolField(
                  controller: _domain,
                  hintText: l10n.toolInputDomain,
                  glyph: TablerIcons.language,
                  enabled: !_running,
                  onSubmitted: (_) => _run(),
                ),
              ),
              ListItem<bool>.options(
                leading: const Icon(TablerIcons.server_2),
                title: Text(l10n.toolRecordType),
                value: _ipv4,
                options: const [true, false],
                textBuilder: (ipv4) => ipv4 ? _ipv4Label : _ipv6Label,
                onChanged: (value) {
                  if (!_running) {
                    setState(() => _ipv4 = value);
                  }
                },
              ),
              if (showServerMode) ...[
                ListItem<_DnsServerMode>.options(
                  leading: const Icon(TablerIcons.server_2),
                  title: Text(l10n.toolDnsServers),
                  value: _serverMode,
                  options: _DnsServerMode.values,
                  textBuilder: (mode) => mode.label(l10n),
                  onChanged: (mode) {
                    if (!_running) {
                      setState(() => _serverMode = mode);
                    }
                  },
                ),
                if (_serverMode == _DnsServerMode.custom)
                  _ToolInputRow(
                    child: _ToolField(
                      controller: _server,
                      hintText: l10n.toolCustomDnsHint,
                      glyph: TablerIcons.server_2,
                      enabled: !_running,
                      onSubmitted: (_) => _run(),
                    ),
                  ),
              ],
              _ViaTunnelRow(
                storageKey: dnsLookupViaTunnelKey,
                title: l10n.toolViaTunnel,
                value: flags.dnsLookupViaTunnel,
                enabled: !_running,
              ),
            ],
          ),
          _RunButton(
            glyph: TablerIcons.search,
            label: l10n.toolStartQuery,
            runningLabel: l10n.toolQuerying,
            running: _running,
            onPressed: _run,
          ),
          if (_hostError case final error?)
            SectionNoteCard(
              text: error,
              tone: SectionNoteTone.error,
              glyph: TablerIcons.alert_circle,
            ),
          if (showEmpty)
            FormSectionCard(
              title: l10n.toolDnsResults,
              children: [
                _ToolEmptyBody(
                  glyph: TablerIcons.server_2,
                  title: l10n.toolNotRunTitle,
                  body: l10n.toolDnsEmpty,
                ),
              ],
            ),
          if (result != null) ...[
            FormSectionCard(
              title: l10n.toolDnsResults,
              children: [
                StatStrip(
                  stats: [
                    StatItem(
                      label: l10n.toolElapsed,
                      value: result.elapsedMs.toStringAsFixed(1),
                      unit: 'ms',
                    ),
                    StatItem(
                      label: l10n.toolAnswerCount,
                      value: '${result.answers.length}',
                    ),
                    StatItem(
                      label: l10n.toolAnswerSource,
                      value: dnsSourceLabel(result.source),
                      color: sourceFailed ? colorScheme.error : null,
                    ),
                  ],
                ),
                KeyValueRow(
                  label: l10n.toolQueryDomain,
                  value: result.domain,
                  tabular: true,
                ),
                KeyValueRow(
                  label: l10n.toolRecordType,
                  value: _recordTypeLabel,
                ),
                KeyValueRow(
                  label: l10n.toolDnsServers,
                  value: _serverLabel(flags.dnsLookupViaTunnel),
                  tabular: true,
                ),
              ],
            ),
            if (result.error case final error?)
              SectionNoteCard(
                text: error,
                tone: SectionNoteTone.error,
                glyph: TablerIcons.alert_circle,
              ),
            if (result.answers.isNotEmpty)
              generateSection(
                title: l10n.toolDnsAnswers,
                items: [
                  for (final answer in result.answers)
                    ListItem(
                      leading: const Icon(TablerIcons.server_2, size: 20),
                      title: Text(
                        answer.value,
                        style: AppTextRole.body
                            .of(context)
                            .copyWith(
                              fontFeatures: appTabularFigures,
                              color: colorScheme.onSurface,
                            ),
                      ),
                      subtitle: Text(
                        '${answer.recordType} · TTL ${answer.ttl}s',
                      ),
                    ),
                ],
              )
            else if (result.error == null)
              SectionNoteCard(
                text: l10n.toolDnsNoAnswers,
                tone: SectionNoteTone.warning,
                glyph: TablerIcons.alert_triangle,
              ),
          ],
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  String _serverLabel(bool viaTunnel) {
    if (viaTunnel) return context.l10n.toolTunnelEngine;
    if (_serverMode == _DnsServerMode.custom) return _server.text.trim();
    return context.l10n.toolDnsSystem;
  }
}
