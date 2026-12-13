part of 'tools_page.dart';

class PingTestPage extends ConsumerStatefulWidget {
  const PingTestPage({super.key});

  @override
  ConsumerState<PingTestPage> createState() => _PingTestPageState();
}

class _PingTestPageState extends ConsumerState<PingTestPage> {
  final _target = TextEditingController();
  var _count = 4;
  var _running = false;
  PingSummary? _result;
  String? _hostError;

  @override
  void dispose() {
    _target.dispose();
    super.dispose();
  }

  Future<void> _run() async {
    if (_running) {
      return;
    }
    final resolved = resolveProbeHost(_target.text);
    if (resolved.error != null) {
      setState(() => _hostError = resolved.error);
      return;
    }
    setState(() {
      _hostError = null;
      _running = true;
      _result = null;
    });
    final summary = await ref
        .read(diagnosticsRunnerProvider)
        .ping(resolved.host, count: _count);
    if (!mounted) {
      return;
    }
    setState(() {
      _running = false;
      _result = summary;
    });
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final flags = ref.watch(networkToolFlagsProvider);
    final result = _result;
    final showEmpty = result == null && !_running && _hostError == null;
    final avgMs = result?.avgMs;
    final jitterMs = result?.jitterMs;
    return CommonScaffold(
      title: l10n.toolPing,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.toolPingSettings,
            items: [
              _ToolInputRow(
                child: _ToolField(
                  controller: _target,
                  hintText: l10n.toolInputHostOrIp,
                  glyph: TablerIcons.target,
                  enabled: !_running,
                  onSubmitted: (_) => _run(),
                ),
              ),
              ListItem<int>.options(
                leading: const Icon(TablerIcons.send),
                title: Text(l10n.toolPingCount),
                value: _count,
                options: const [4, 10],
                textBuilder: (count) =>
                    count == 10 ? l10n.toolPingCount10 : l10n.toolPingCount4,
                onChanged: (count) {
                  if (!_running) {
                    setState(() => _count = count.clamp(1, 20));
                  }
                },
              ),
              _ViaTunnelRow(
                storageKey: pingViaTunnelKey,
                title: l10n.toolViaTunnel,
                value: flags.pingViaTunnel,
                enabled: !_running,
              ),
            ],
          ),
          _RunButton(
            glyph: TablerIcons.send,
            label: l10n.toolStartPing,
            runningLabel: l10n.toolPinging,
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
              title: l10n.toolPingResults,
              children: [
                _ToolEmptyBody(
                  glyph: TablerIcons.topology_star,
                  title: l10n.toolNotRunTitle,
                  body: l10n.toolPingEmpty,
                ),
              ],
            ),
          if (result != null) ...[
            FormSectionCard(
              title: l10n.toolPingResults,
              children: [
                StatStrip(
                  stats: [
                    StatItem(
                      label: l10n.toolPacketLoss,
                      value: result.lossPercent.toStringAsFixed(1),
                      unit: '%',
                      color: result.lossPercent == 0
                          ? colorScheme.success
                          : colorScheme.warning,
                    ),
                    StatItem(
                      label: l10n.toolAvgLatency,
                      value: avgMs == null ? '—' : avgMs.toStringAsFixed(1),
                      unit: avgMs == null ? null : 'ms',
                    ),
                    StatItem(
                      label: l10n.toolJitter,
                      value: jitterMs == null
                          ? '—'
                          : jitterMs.toStringAsFixed(1),
                      unit: jitterMs == null ? null : 'ms',
                    ),
                  ],
                ),
                KeyValueRow(
                  label: l10n.toolTarget,
                  value: result.target,
                  tabular: true,
                ),
                KeyValueRow(
                  label: l10n.toolResolvedAddress,
                  value: result.resolvedAddress ?? '—',
                  tabular: true,
                ),
                KeyValueRow(
                  label: l10n.toolAddressFamily,
                  value: result.addressFamily ?? '—',
                ),
                KeyValueRow(
                  label: l10n.toolSentReceived,
                  value: '${result.transmitted} / ${result.received}',
                  tabular: true,
                ),
                KeyValueRow(
                  label: l10n.toolMinAvgMax,
                  value:
                      '${_msText(result.minMs)} / ${_msText(result.avgMs)} / '
                      '${_msText(result.maxMs)}',
                  tabular: true,
                ),
              ],
            ),
            if (!result.success)
              SectionNoteCard(
                text: result.message ?? l10n.toolPingFailed,
                tone: SectionNoteTone.error,
                glyph: TablerIcons.alert_circle,
              ),
            if (result.measuredWithFallback)
              SectionNoteCard(
                text: l10n.toolTcpFallback,
                tone: SectionNoteTone.warning,
                glyph: TablerIcons.alert_triangle,
              ),
            if (result.replies.isNotEmpty)
              generateSection(
                title: l10n.toolPingReplies,
                items: [
                  for (final reply in result.replies)
                    ListItem(
                      leading: Icon(
                        reply.ok
                            ? TablerIcons.circle_check
                            : TablerIcons.alert_circle,
                        size: 20,
                        color: reply.ok
                            ? colorScheme.success
                            : colorScheme.error,
                      ),
                      title: Text(l10n.toolPacketN('${reply.sequence}')),
                      trailing: Text(
                        reply.ok
                            ? _msText(reply.elapsedMs)
                            : (reply.error ?? l10n.toolTimeout),
                        style: AppTextRole.body
                            .of(context)
                            .copyWith(
                              fontFeatures: appTabularFigures,
                              color: reply.ok
                                  ? colorScheme.onSurface
                                  : colorScheme.error,
                            ),
                      ),
                    ),
                ],
              ),
          ],
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
