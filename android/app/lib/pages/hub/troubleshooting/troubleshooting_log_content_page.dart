library;

import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart';
import 'package:diting_android/state/troubleshooting_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

const logContentChunkChars = 6000;
const logContentChunkLines = 160;

@visibleForTesting
List<String> splitLogContentChunks(
  String text, {
  int maxChars = logContentChunkChars,
  int maxLines = logContentChunkLines,
}) {
  if (text.length <= maxChars) return [text];
  final chunks = <String>[];
  final current = <String>[];
  var chars = 0;

  void flush() {
    if (current.isEmpty) return;
    chunks.add(current.join('\n'));
    current.clear();
    chars = 0;
  }

  for (final line in text.split('\n')) {
    if (line.length > maxChars) {
      flush();
      for (var start = 0; start < line.length; start += maxChars) {
        chunks.add(
          line.substring(start, math.min(start + maxChars, line.length)),
        );
      }
      continue;
    }
    final extra = current.isEmpty ? line.length : line.length + 1;
    if (current.isNotEmpty &&
        (chars + extra > maxChars || current.length >= maxLines)) {
      flush();
    }
    if (current.isNotEmpty) chars += 1;
    current.add(line);
    chars += line.length;
  }
  flush();
  return chunks.isEmpty ? [text] : chunks;
}

class TroubleshootingLogContentPage extends ConsumerStatefulWidget {
  const TroubleshootingLogContentPage({
    super.key,
    required this.kind,
    required this.name,
  });

  final TroubleshootLogKind kind;
  final String name;

  @override
  ConsumerState<TroubleshootingLogContentPage> createState() =>
      _TroubleshootingLogContentPageState();
}

class _TroubleshootingLogContentPageState
    extends ConsumerState<TroubleshootingLogContentPage> {
  late final Future<TroubleshootLogRead> _read;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _read = ref
        .read(troubleshootingLogBridgeProvider)
        .readByName(kind: widget.kind, name: widget.name);
  }

  Future<void> _share() async {
    if (_busy) return;
    setState(() => _busy = true);
    final shared = await ref
        .read(troubleshootingLogBridgeProvider)
        .shareByName(kind: widget.kind, name: widget.name);
    if (!mounted) return;
    setState(() => _busy = false);
    showAppSnack(
      context,
      shared
          ? context.l10n.troubleshootLogsShared
          : context.l10n.troubleshootLogsShareFailed,
    );
  }

  Future<void> _copyAll() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final result = await _read;
      final content = result.content;
      if (!mounted) return;
      if (content == null || content.isEmpty) {
        showAppSnack(context, context.l10n.troubleshootLogsEmptyContent);
        return;
      }
      await Clipboard.setData(ClipboardData(text: content));
      if (!mounted) return;
      showAppSnack(context, context.l10n.commonCopied(widget.name));
    } catch (_) {
      if (!mounted) return;
      showAppSnack(context, context.l10n.troubleshootLogsEmptyContent);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _kindLabel() => widget.kind == TroubleshootLogKind.runtime
      ? context.l10n.troubleshootLogKindRuntime
      : context.l10n.troubleshootLogKindCrash;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;
    final codeStyle = AppTextRole.code
        .of(context)
        .copyWith(color: colorScheme.onSurface);
    final metaStyle = AppTextRole.supportingText
        .of(context)
        .copyWith(color: colorScheme.onSurfaceVariant);
    final noteStyle = AppTextRole.micro
        .of(context)
        .copyWith(color: colorScheme.onSurfaceVariant);
    final surface = context.raisedSurfaceLevel.colorOf(colorScheme);
    final pageOpacity = PageBackgroundScope.opacityOf(context);
    final fill = pageOpacity == null
        ? surface
        : surface.withValues(alpha: pageOpacity);
    final translucent = PageBackgroundScope.isActiveOf(context);
    final shape = AppShape.standard.copyWith(
      side: translucent
          ? PageBackgroundScope.borderSideOf(colorScheme)
          : BorderSide.none,
    );
    return CommonScaffold(
      title: widget.name,
      menuItems: [
        CommonPopupMenuItem(
          label: l10n.troubleshootLogsCopyAll,
          glyph: TablerIcons.copy,
          onPressed: _busy ? null : _copyAll,
        ),
        CommonPopupMenuItem(
          label: l10n.troubleshootLogsShare,
          glyph: TablerIcons.send,
          onPressed: _busy ? null : _share,
        ),
      ],
      body: SliverPageBody(
        slivers: [
          SliverToBoxAdapter(
            child: ListHeader(title: l10n.troubleshootLogsLogContent),
          ),
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
            sliver: DecoratedSliver(
              decoration: ShapeDecoration(color: fill, shape: shape),
              sliver: SliverPadding(
                padding: const EdgeInsets.all(14),
                sliver: SurfaceScope(
                  level: context.raisedSurfaceLevel,
                  child: SliverMainAxisGroup(
                    slivers: [
                      SliverToBoxAdapter(
                        child: Text(
                          '${_kindLabel()} · ${widget.name}',
                          style: metaStyle,
                        ),
                      ),
                      FutureBuilder<TroubleshootLogRead>(
                        future: _read,
                        builder: (context, snapshot) {
                          if (snapshot.connectionState !=
                              ConnectionState.done) {
                            return const SliverToBoxAdapter(
                              child: Padding(
                                padding: EdgeInsets.fromLTRB(16, 24, 16, 16),
                                child: Center(child: CommonCircleLoading()),
                              ),
                            );
                          }
                          final result =
                              snapshot.data ?? TroubleshootLogRead.empty;
                          final text = result.content;
                          if (text == null || text.isEmpty) {
                            return SliverToBoxAdapter(
                              child: Padding(
                                padding: const EdgeInsets.only(top: 8),
                                child: Text(
                                  l10n.troubleshootLogsEmptyContent,
                                  style: metaStyle,
                                ),
                              ),
                            );
                          }
                          final chunks = splitLogContentChunks(text);
                          return SliverMainAxisGroup(
                            slivers: [
                              SliverList.builder(
                                itemCount: chunks.length,
                                itemBuilder: (context, index) => Padding(
                                  padding: EdgeInsets.only(
                                    top: index == 0 ? 8 : 0,
                                  ),
                                  child: AppSelectableText(
                                    chunks[index],
                                    style: codeStyle,
                                  ),
                                ),
                              ),
                              if (result.truncated)
                                SliverToBoxAdapter(
                                  child: Padding(
                                    padding: const EdgeInsets.only(top: 8),
                                    child: Text(
                                      l10n.troubleshootLogsTruncated,
                                      style: noteStyle,
                                    ),
                                  ),
                                ),
                            ],
                          );
                        },
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
          const SliverToBoxAdapter(child: SizedBox(height: 24)),
        ],
      ),
    );
  }
}
