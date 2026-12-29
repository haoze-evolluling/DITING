import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/state/rules_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class BatchEditorPage extends ConsumerStatefulWidget {
  const BatchEditorPage({super.key});

  @override
  ConsumerState<BatchEditorPage> createState() => _BatchEditorPageState();
}

class _BatchEditorPageState extends ConsumerState<BatchEditorPage> {
  static const _parseDebounce = Duration(milliseconds: 200);

  final _controller = TextEditingController();

  var _kind = RuleKind.block;

  Timer? _debounce;
  List<MockRule>? _rulesSource;
  Set<String> _existing = const {};
  String? _parsedText;
  RuleLineParseResult? _parsedResult;

  @override
  void initState() {
    super.initState();
    _controller.addListener(_onTextChanged);
    ref.read(rulesProvider.notifier).requestKind(_kind);
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _controller.removeListener(_onTextChanged);
    _controller.dispose();
    super.dispose();
  }

  void _onTextChanged() {
    _debounce?.cancel();
    _debounce = Timer(_parseDebounce, () {
      if (!mounted) return;
      setState(() {});
    });
  }

  RuleLineParseResult _parsedFor(String text) {
    final cached = _parsedResult;
    if (cached != null && _parsedText == text) return cached;
    final parsed = parseRuleLines(text, existing: _existing);
    _parsedText = text;
    _parsedResult = parsed;
    return parsed;
  }

  void _syncExisting(List<MockRule> rules) {
    if (identical(rules, _rulesSource)) return;
    _rulesSource = rules;
    _existing = {for (final rule in rules) rule.pattern};
    _parsedText = null;
    _parsedResult = null;
  }

  Future<void> _submit() async {
    _debounce?.cancel();
    final parsed = _parsedFor(_controller.text);
    if (parsed.accepted.isEmpty) {
      return;
    }
    final count = await ref
        .read(rulesProvider.notifier)
        .importRules(_kind, parsed.accepted);
    _controller.clear();
    if (!mounted) {
      return;
    }
    await showFloatingDialog<void>(
      context: context,
      child: CommonDialog(
        title: context.l10n.batchImportDone,
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(UiLocalizations.of(context).submit),
          ),
        ],
        child: Text(_reportText(count: count, parsed: parsed)),
      ),
    );
    if (!mounted) {
      return;
    }
    context.pop();
  }

  String _reportText({
    required int count,
    required RuleLineParseResult parsed,
  }) {
    final lines = <String>[
      context.l10n.ruleBatchImported(_kind.title(context.l10n), count),
    ];
    if (parsed.duplicated.isNotEmpty) {
      lines.add(
        context.l10n.ruleBatchSkippedDuplicates(parsed.duplicated.length),
      );
    }
    if (parsed.rejected.isNotEmpty) {
      lines.add(context.l10n.ruleBatchAllowRejected(parsed.rejected.length));
    }
    return lines.join('\n');
  }

  @override
  Widget build(BuildContext context) {
    _syncExisting(ref.watch(rulesOfKindProvider(_kind)));
    final parsed = _parsedFor(_controller.text);
    final colorScheme = context.colorScheme;
    final canSubmit = parsed.accepted.isNotEmpty;

    return CommonScaffold(
      title: context.l10n.batchAddTitle,
      resizeToAvoidBottomInset: true,
      body: ListView(
        padding: EdgeInsets.fromLTRB(16, 8 + context.appBarInset, 16, 16),
        children: [
          generateSection(
            padding: EdgeInsets.zero,
            title: context.l10n.batchTarget,
            items: [
              ListItem<RuleKind>.options(
                title: Text(context.l10n.batchTargetTable),
                options: RuleKind.values,
                value: _kind,
                textBuilder: (kind) => kind.title(context.l10n),
                onChanged: (kind) {
                  ref.read(rulesProvider.notifier).requestKind(kind);
                  setState(() => _kind = kind);
                },
              ),
            ],
          ),
          const SizedBox(height: 12),
          SizedBox(
            height: 360,
            child: FilledInputTheme(
              borderRadius: AppRadius.standard,
              child: AppTextField(
                controller: _controller,
                sensitive: true,
                expands: true,
                maxLines: null,
                minLines: null,
                textAlignVertical: TextAlignVertical.top,
                keyboardType: TextInputType.multiline,
                style: AppTextRole.body
                    .of(context)
                    .copyWith(fontFeatures: appTabularFigures),
                decoration: InputDecoration(
                  hintText: context.l10n.batchPlaceholder,
                ),
              ),
            ),
          ),
          const SizedBox(height: 12),
          CommonCard(
            child: StatStrip(
              stats: [
                StatItem(
                  label: context.l10n.batchImportable,
                  value: '${parsed.accepted.length}',
                  color: colorScheme.success,
                ),
                StatItem(
                  label: context.l10n.batchDuplicated,
                  value: '${parsed.duplicated.length}',
                  color: colorScheme.warning,
                ),
                StatItem(
                  label: context.l10n.batchInvalid,
                  value: '${parsed.rejected.length}',
                  color: parsed.rejected.isEmpty
                      ? null
                      : colorScheme.destructive,
                ),
              ],
            ),
          ),
          const SizedBox(height: 12),
          TonalButton(
            label: context.l10n.ruleBatchImportCount(parsed.accepted.length),
            onPressed: canSubmit ? _submit : null,
          ),
          if (parsed.rejected.isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: CommonCard(
                isError: true,
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 6,
                    children: [
                      Row(
                        spacing: 6,
                        children: [
                          Icon(
                            TablerIcons.alert_triangle,
                            size: 16,
                            color: colorScheme.error,
                          ),
                          Text(
                            context.l10n.batchInvalidHeader,
                            style: AppTextRole.rowTitle.of(context),
                          ),
                        ],
                      ),
                      for (final line in parsed.rejected.take(5))
                        Text(
                          line,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: AppTextRole.supportingText
                              .of(context)
                              .copyWith(fontFeatures: appTabularFigures),
                        ),
                      Text(
                        context.l10n.ruleAllowNeedsAllowlist,
                        style: AppTextRole.supportingText
                            .of(context)
                            .copyWith(color: colorScheme.error),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          if (parsed.duplicated.isNotEmpty)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: CommonCard(
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 4,
                    children: [
                      Text(
                        context.l10n.batchDuplicateHeader,
                        style: AppTextRole.rowTitle.of(context),
                      ),
                      for (final line in parsed.duplicated.take(3))
                        Text(
                          line,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: AppTextRole.supportingText
                              .of(context)
                              .copyWith(fontFeatures: appTabularFigures),
                        ),
                      if (parsed.duplicated.length > 3)
                        Text(
                          context.l10n.ruleBatchMoreDuplicates(
                            parsed.duplicated.length,
                          ),
                          style: AppTextRole.supportingText.of(context),
                        ),
                    ],
                  ),
                ),
              ),
            ),
          const DockSpacer(),
        ],
      ),
    );
  }
}
