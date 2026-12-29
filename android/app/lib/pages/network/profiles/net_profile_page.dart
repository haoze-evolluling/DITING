library;

import 'package:diting_android/data/db/automation_models.dart';
import 'package:diting_android/state/automation_providers.dart';
import 'package:diting_android/state/net_profile_providers.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/confirm_dialog.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class NetProfilePage extends ConsumerWidget {
  const NetProfilePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final contextAsync = ref.watch(networkContextProvider);
    final resolved = ref.watch(networkProfileResolutionProvider);
    final profiles = ref.watch(networkProfilesProvider);
    return CommonScaffold(
      title: context.l10n.netProfileTitle,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.plus,
          tooltip: context.l10n.netProfileAdd,
          onPressed: () => _create(context, ref),
        ),
      ],
      body: PageBody(
        children: [
          _asyncSection(
            contextAsync,
            (network) => generateSection(
              title: context.l10n.netProfileCurrentNet,
              items: [
                ListItem(
                  leading: const Icon(TablerIcons.broadcast),
                  title: Text('${network['type'] ?? 'unknown'}'),
                  subtitle: Text(_contextDetail(network)),
                ),
              ],
            ),
          ),
          _asyncSection(
            resolved,
            (answer) => generateSection(
              title: context.l10n.netProfileResolved,
              items: [
                ListItem(
                  leading: Icon(
                    answer['matched'] == true
                        ? TablerIcons.circle_check
                        : TablerIcons.info_circle,
                  ),
                  title: Text(
                    answer['matched'] == true
                        ? '${answer['name'] ?? answer['profileId']}'
                        : context.l10n.netProfileNone,
                  ),
                  subtitle: Text(netProfileReasonText(context.l10n, answer)),
                ),
              ],
            ),
          ),
          _asyncSection(
            profiles,
            (list) => list.isEmpty
                ? const SizedBox.shrink()
                : generateSection(
                    title: context.l10n.netProfileList,
                    items: [
                      for (final profile in list)
                        ListItem(
                          leading: const Icon(TablerIcons.file_text),
                          title: Text(profile.name),
                          subtitle: Text(
                            '${(profile.payload['networkMatch'] as Map?)?['types'] ?? const []} · '
                            '${profile.upstreamSet}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                          trailing: IconButton(
                            tooltip: context.l10n.netProfileDelete,
                            onPressed: () => _delete(context, ref, profile),
                            icon: const Icon(TablerIcons.trash),
                          ),
                        ),
                    ],
                  ),
          ),
        ],
      ),
    );
  }

  Future<void> _delete(
    BuildContext context,
    WidgetRef ref,
    AutomationProfile profile,
  ) async {
    final confirmed = await showDestructiveConfirm(
      context,
      title: context.l10n.netProfileDeleteTitle,
      message: Text(context.l10n.netProfileDeleteMessage(profile.name)),
    );
    if (!confirmed || !context.mounted) return;
    await ref.read(automationControllerProvider).deleteProfile(profile.id);
  }

  static String _contextDetail(Map<String, Object?> network) {
    final ssid = network['ssid'];
    final parts = <String>[
      if (network['metered'] == true) 'metered',
      if (network['roaming'] == true) 'roaming',
      if (ssid is String && ssid.isNotEmpty) ssid,
    ];
    return parts.isEmpty ? '—' : parts.join(' · ');
  }

  Future<void> _create(BuildContext context, WidgetRef ref) async {
    final draft = await showFloatingDialog<_NetProfileDraft>(
      context: context,
      child: const _NetProfileDialog(),
    );
    if (draft == null || !context.mounted) return;
    final now = DateTime.now().millisecondsSinceEpoch;
    await ref
        .read(automationControllerProvider)
        .saveProfile(
          AutomationProfile(
            id: newAutomationId('net'),
            name: draft.name.isEmpty ? 'network' : draft.name,
            payload: {
              'kind': 'network',
              'priority': draft.priority,
              'enabled': true,
              'networkMatch': {'types': draft.types},
              'upstreamSet': draft.upstream,
              'ruleGroupStates': const <String>[],
              'featureToggles': const <String, Object?>{},
            },
            createdAt: now,
            updatedAt: now,
          ),
        );
  }
}

String netProfileReasonText(AppL10n l10n, Map<String, Object?> answer) {
  final reason = answer['reason'];
  if (reason == 'coreUnavailable') return l10n.netProfileCoreUnavailable;
  return reason == null ? '' : '$reason';
}

Widget _asyncSection<T>(AsyncValue<T> value, Widget Function(T data) build) {
  return value.when(
    data: build,
    loading: () => const SizedBox.shrink(),
    error: (error, _) => ErrorNotice(
      message: presentAppError(error, domain: 'DB', source: 'automation'),
    ),
  );
}

void _toggleValue(Set<String> values, String value) {
  if (values.contains(value)) {
    values.remove(value);
  } else {
    values.add(value);
  }
}

typedef _NetProfileDraft = ({
  String name,
  String upstream,
  int priority,
  List<String> types,
});

class _NetProfileDialog extends StatefulWidget {
  const _NetProfileDialog();

  @override
  State<_NetProfileDialog> createState() => _NetProfileDialogState();
}

class _NetProfileDialogState extends State<_NetProfileDialog> {
  final _name = TextEditingController();
  final _upstream = TextEditingController();
  final _priority = TextEditingController(text: '100');
  final _types = <String>{'wifi'};

  @override
  void dispose() {
    _name.dispose();
    _upstream.dispose();
    _priority.dispose();
    super.dispose();
  }

  void _submit() {
    Navigator.of(context).pop<_NetProfileDraft>((
      name: _name.text.trim(),
      upstream: _upstream.text.trim(),
      priority: int.tryParse(_priority.text.trim()) ?? 100,
      types: _types.toList(),
    ));
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return CommonDialog(
      title: l10n.netProfileAdd,
      hasFields: true,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(l10n.netProfileCancel),
        ),
        TextButton(onPressed: _submit, child: Text(l10n.netProfileSave)),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 12,
        children: [
          AppTextField(
            controller: _name,
            decoration: InputDecoration(labelText: l10n.netProfileName),
          ),
          ChipRow(
            children: [
              for (final type in const ['wifi', 'cellular', 'ethernet'])
                FilterPill(
                  label: type,
                  selected: _types.contains(type),
                  onPressed: () => setState(() => _toggleValue(_types, type)),
                ),
            ],
          ),
          AppTextField(
            controller: _upstream,
            sensitive: true,
            decoration: InputDecoration(labelText: l10n.netProfileUpstreamSet),
          ),
          AppTextField(
            controller: _priority,
            sensitive: true,
            keyboardType: TextInputType.number,
            decoration: InputDecoration(labelText: l10n.netProfilePriority),
          ),
        ],
      ),
    );
  }
}
