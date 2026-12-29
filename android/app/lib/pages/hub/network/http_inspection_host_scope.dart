library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/network/http_inspection_host_scope_dialog.dart';
import 'package:diting_android/state/mitm_inspection_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/reorder_drag_handle.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

typedef _Feedback = ({String text, SectionNoteTone tone, IconData glyph});

/// Ordered host scope. Rules are persisted first, then pushed to the running
/// engine; without a tunnel the saved list is applied on the next start.
class HttpInspectionHostScopeSection extends ConsumerStatefulWidget {
  const HttpInspectionHostScopeSection({super.key});

  @override
  ConsumerState<HttpInspectionHostScopeSection> createState() =>
      _HttpInspectionHostScopeSectionState();
}

class _HttpInspectionHostScopeSectionState
    extends ConsumerState<HttpInspectionHostScopeSection> {
  _Feedback? _feedback;
  bool _applying = false;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final settings = ref.watch(legacySettingsProvider);
    final rules = settings.httpsHostScopeRules;
    final actions = [
      IconButtonData(
        glyph: TablerIcons.plus,
        tooltip: l10n.httpInspHostScopeAddTitle,
        isLoading: _applying,
        onPressed: _applying ? null : () => _add(rules),
      ),
    ];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (rules.isEmpty)
          generateSection(
            title: l10n.httpInspHostScopeTitle(0),
            actions: actions,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.info_circle),
                title: Text(l10n.httpInspHostScopeEmpty),
                subtitle: Text(l10n.httpInspHostScopeEmptySubtitle),
              ),
            ],
          )
        else ...[
          ListHeader(
            title: l10n.httpInspHostScopeTitle(rules.length),
            actions: actions,
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: ReorderableListView.builder(
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              buildDefaultDragHandles: false,
              proxyDecorator: commonProxyDecorator,
              itemCount: rules.length,
              onReorderItem: (oldIndex, newIndex) => _reorder(rules, oldIndex, newIndex),
              itemBuilder: (context, index) {
                final rule = rules[index];
                return ReorderableDelayedDragStartListener(
                  key: ValueKey(rule),
                  index: index,
                  child: ItemPositionProvider(
                    position: ItemPosition.get(index, rules.length),
                    child: _RuleRow(
                      rule: rule,
                      index: index,
                      onDelete: () => _commit(
                        [...rules]..removeWhere((item) => item == rule),
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
        if (_feedback case final feedback?) _feedbackCard(feedback),
      ],
    );
  }

  /// The engine's answer reads as a plain section note below the rules.
  Widget _feedbackCard(_Feedback feedback) => SectionNote(
    text: feedback.text,
    tone: feedback.tone,
    glyph: feedback.glyph,
  );

  Future<void> _add(List<String> rules) async {
    final rule = await showFloatingDialog<String>(
      context: context,
      child: HttpInspectionHostScopeDialog(existing: rules),
    );
    if (rule == null || !mounted) {
      return;
    }
    await _commit([...rules, rule]);
  }

  /// The framework has already decremented [newIndex] for a downward drag, so a
  /// move is only a remove-then-insert. Both steps must run on the same copy:
  /// mutating the original after the copy is built leaves a duplicate behind,
  /// and the persisted dedupe then drops it, which makes every downward drag a
  /// silent no-op.
  Future<void> _reorder(List<String> rules, int oldIndex, int newIndex) {
    final next = [...rules];
    next.insert(newIndex, next.removeAt(oldIndex));
    return _commit(next);
  }

  Future<void> _commit(List<String> next) async {
    final settings = ref.read(legacySettingsProvider);
    settings.setHttpsHostScopeRules(next);
    ref.read(legacySettingsRevisionProvider.notifier).bump();
    final l10n = context.l10n;
    if (!ref.read(powerProvider).isRunning) {
      setState(() {
        _feedback = (
          text: l10n.httpInspHostScopeSavedOnly,
          tone: SectionNoteTone.neutral,
          glyph: TablerIcons.plug_off,
        );
      });
      return;
    }
    setState(() => _applying = true);
    final result = await ref
        .read(mitmInspectionServiceProvider)
        .setHostScope(next.join('\n'));
    if (!mounted) {
      return;
    }
    setState(() {
      _applying = false;
      _feedback = _feedbackOf(result, l10n);
    });
  }

  static _Feedback _feedbackOf(MitmHostListResult result, AppL10n l10n) {
    if (result.failed) {
      return (
        text: l10n.httpInspHostScopeApplyFailed(result.error!),
        tone: SectionNoteTone.error,
        glyph: TablerIcons.alert_circle,
      );
    }
    if (result.rejectedAny) {
      return (
        text: l10n.httpInspHostScopeRejected(
          result.errors.length,
          result.errors.join(l10n.commonSemicolonSeparator),
        ),
        tone: SectionNoteTone.warning,
        glyph: TablerIcons.alert_triangle,
      );
    }
    return (
      text: l10n.httpInspHostScopeAccepted(result.accepted),
      tone: SectionNoteTone.success,
      glyph: TablerIcons.circle_check,
    );
  }
}

class _RuleRow extends StatelessWidget {
  const _RuleRow({
    required this.rule,
    required this.index,
    required this.onDelete,
  });

  final String rule;
  final int index;

  final VoidCallback onDelete;

  /// Matches the engine's `parse_host_entry`, which drops a leading `-`, `@@`
  /// or `!` before reading the pattern; otherwise an `@@` rule would render as
  /// an include while the engine honours it as an exclusion.
  bool get _excluded =>
      rule.startsWith('!') || rule.startsWith('-') || rule.startsWith('@@');

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return ListItem(
      leading: Icon(_excluded ? TablerIcons.ban : TablerIcons.route, size: 20),
      title: Text(rule, maxLines: 1, overflow: TextOverflow.ellipsis),
      subtitle: Text(
        _excluded
            ? l10n.httpInspHostScopeExcludeRowSubtitle
            : l10n.httpInspHostScopeRowSubtitle,
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
      ),
      padding: const EdgeInsets.only(left: 16, right: 4),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          IconButton(
            tooltip: l10n.commonDelete,
            onPressed: onDelete,
            icon: const Icon(TablerIcons.trash, size: 20),
          ),
          ReorderDragHandle(index: index),
        ],
      ),
    );
  }
}
