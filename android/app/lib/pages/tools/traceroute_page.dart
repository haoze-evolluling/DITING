part of 'tools_page.dart';

class TraceroutePage extends ConsumerStatefulWidget {
  const TraceroutePage({super.key});

  @override
  ConsumerState<TraceroutePage> createState() => _TraceroutePageState();
}

class _TraceroutePageState extends ConsumerState<TraceroutePage> {
  final _target = TextEditingController();
  var _maxHops = 15;
  var _running = false;
  TraceResult? _result;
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
    final result = await ref
        .read(diagnosticsRunnerProvider)
        .traceRoute(resolved.host, maxHops: _maxHops);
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
    final showEmpty = result == null && !_running && _hostError == null;
    var responded = 0;
    double? lastHopMs;
    if (result != null) {
      for (final hop in result.hops) {
        if (hop.responded) {
          responded++;
        }
        if (hop.elapsedMs != null) {
          lastHopMs = hop.elapsedMs;
        }
      }
    }
    return CommonScaffold(
      title: l10n.toolTraceroute,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.toolTraceSettings,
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
                leading: const Icon(TablerIcons.topology_star),
                title: Text(l10n.toolTraceHops),
                value: _maxHops,
                options: const [15, 30],
                textBuilder: (hops) =>
                    hops == 30 ? l10n.toolTraceHops30 : l10n.toolTraceHops15,
                onChanged: (hops) {
                  if (!_running) {
                    setState(() => _maxHops = hops.clamp(1, 30));
                  }
                },
              ),
              _ViaTunnelRow(
                storageKey: tracerouteViaTunnelKey,
                title: l10n.toolViaTunnel,
                value: flags.tracerouteViaTunnel,
                enabled: !_running,
              ),
            ],
          ),
          _RunButton(
            glyph: TablerIcons.arrows_split,
            label: l10n.toolStartTrace,
            runningLabel: l10n.toolTracing,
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
              title: l10n.toolTraceResults,
              children: [
                _ToolEmptyBody(
                  glyph: TablerIcons.arrows_split,
                  title: l10n.toolNotRunTitle,
                  body: l10n.toolTraceEmpty,
                ),
              ],
            ),
          if (result != null) ...[
            FormSectionCard(
              title: l10n.toolTraceResults,
              children: [
                StatStrip(
                  stats: [
                    StatItem(
                      label: l10n.toolHopCount,
                      value: '${result.hops.length} / $_maxHops',
                    ),
                    StatItem(
                      label: l10n.toolResponded,
                      value: '$responded / ${result.hops.length}',
                    ),
                    StatItem(
                      label: l10n.toolLastHopLatency,
                      value: lastHopMs == null
                          ? '—'
                          : lastHopMs.toStringAsFixed(1),
                      unit: lastHopMs == null ? null : 'ms',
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
              ],
            ),
            if (!result.success && !result.cancelled)
              SectionNoteCard(
                text: result.message ?? l10n.toolTraceFailed,
                tone: SectionNoteTone.error,
                glyph: TablerIcons.alert_circle,
              ),
            if (result.cancelled)
              SectionNoteCard(
                text: l10n.toolTraceCancelled,
                tone: SectionNoteTone.info,
                glyph: TablerIcons.info_circle,
              ),
            if (result.hops.isNotEmpty)
              generateSection(
                title: l10n.toolTraceHops,
                items: [
                  for (final hop in result.hops)
                    ListItem(
                      leading: SizedBox(
                        width: 24,
                        child: Text(
                          '${hop.hop}',
                          textAlign: TextAlign.center,
                          style: AppTextRole.caption
                              .of(context)
                              .copyWith(
                                fontFeatures: appTabularFigures,
                                color: colorScheme.onSurfaceVariant,
                              ),
                        ),
                      ),
                      title: Text(
                        hop.address ?? '* * *',
                        style: AppTextRole.body
                            .of(context)
                            .copyWith(
                              fontFeatures: appTabularFigures,
                              color: hop.responded
                                  ? (hop.reachedTarget
                                        ? colorScheme.success
                                        : colorScheme.onSurface)
                                  : colorScheme.onSurfaceVariant,
                            ),
                      ),
                      trailing: Text(
                        hop.responded
                            ? _msText(hop.elapsedMs)
                            : l10n.toolNoResponse,
                        style: AppTextRole.caption
                            .of(context)
                            .copyWith(
                              color: hop.responded
                                  ? colorScheme.onSurfaceVariant
                                  : colorScheme.warning,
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
