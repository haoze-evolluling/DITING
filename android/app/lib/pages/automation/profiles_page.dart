library;

import 'package:diting_android/data/db/automation_models.dart';
import 'package:diting_android/state/automation_providers.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/confirm_dialog.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ProfilesPage extends ConsumerWidget {
  const ProfilesPage({super.key});

  static const _modes = ['normal', 'express'];

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profiles = ref.watch(automationProfilesProvider);
    return CommonScaffold(
      title: context.l10n.profilesTitle,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.plus,
          tooltip: context.l10n.profilesAdd,
          onPressed: () => _create(context, ref),
        ),
      ],
      body: PageBody(
        children: [
          profiles.when(
            data: (list) {
              final configs = [
                for (final profile in list)
                  if ((profile.payload['kind'] as String?) != 'network')
                    profile,
              ];
              if (configs.isEmpty) {
                return const SizedBox.shrink();
              }
              return generateSection(
                title: context.l10n.profilesListSection,
                items: [
                  for (final profile in configs)
                    ListItem(
                      leading: const Icon(TablerIcons.file_text),
                      title: Text(
                        profile.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      subtitle: Text(
                        '${profile.workMode} · ${profile.upstreamSet.isEmpty ? '—' : profile.upstreamSet}',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          TextButton(
                            onPressed: () => _apply(context, ref, profile),
                            child: Text(context.l10n.profilesApply),
                          ),
                          IconButton(
                            tooltip: context.l10n.profilesDelete,
                            onPressed: () => _delete(context, ref, profile),
                            icon: const Icon(TablerIcons.trash),
                          ),
                        ],
                      ),
                    ),
                ],
              );
            },
            loading: () => const SizedBox.shrink(),
            error: (error, _) => ErrorNotice(
              message: presentAppError(
                error,
                domain: 'DB',
                source: 'automation',
              ),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _create(BuildContext context, WidgetRef ref) async {
    final result =
        await showFloatingDialog<({String name, String upstream, String mode})>(
          context: context,
          child: const _ProfileDialog(),
        );
    if (result == null || !context.mounted) return;
    final now = DateTime.now().millisecondsSinceEpoch;
    await ref
        .read(automationControllerProvider)
        .saveProfile(
          AutomationProfile(
            id: newAutomationId('profile'),
            name: result.name.isEmpty ? 'profile' : result.name,
            payload: {
              'kind': 'config',
              'workMode': result.mode,
              'upstreamSet': result.upstream,
              'ruleGroupStates': const <String>[],
              'featureToggles': const <String, Object?>{},
            },
            createdAt: now,
            updatedAt: now,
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
      title: context.l10n.profilesDeleteTitle,
      message: Text(context.l10n.profilesDeleteMessage(profile.name)),
    );
    if (!confirmed || !context.mounted) return;
    await ref.read(automationControllerProvider).deleteProfile(profile.id);
  }

  Future<void> _apply(
    BuildContext context,
    WidgetRef ref,
    AutomationProfile profile,
  ) async {
    await ref
        .read(automationControllerProvider)
        .logEvent(
          AutomationEvent(
            ts: DateTime.now().millisecondsSinceEpoch,
            event: 'profile.applied',
            outcome: 'ok',
            detail: {'profileId': profile.id, 'name': profile.name},
          ),
        );
    if (context.mounted) {
      showAppSnack(context, context.l10n.profilesApplied(profile.name));
    }
  }
}

class _ProfileDialog extends StatefulWidget {
  const _ProfileDialog();

  @override
  State<_ProfileDialog> createState() => _ProfileDialogState();
}

class _ProfileDialogState extends State<_ProfileDialog> {
  final _name = TextEditingController();
  final _upstream = TextEditingController();
  String _mode = ProfilesPage._modes.first;

  @override
  void dispose() {
    _name.dispose();
    _upstream.dispose();
    super.dispose();
  }

  static String _modeLabel(BuildContext context, String mode) => switch (mode) {
    'normal' => context.l10n.workModeNormalTitle,
    'express' => context.l10n.workModeExpressTitle,
    'server' => context.l10n.workModeServerTitle,
    _ => mode,
  };

  void _submit() {
    Navigator.of(context).pop((
      name: _name.text.trim(),
      upstream: _upstream.text.trim(),
      mode: _mode,
    ));
  }

  @override
  Widget build(BuildContext context) {
    return CommonDialog(
      title: context.l10n.profilesAdd,
      hasFields: true,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(context.l10n.profilesCancel),
        ),
        TextButton(onPressed: _submit, child: Text(context.l10n.profilesSave)),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 10,
        children: [
          AppTextField(
            controller: _name,
            decoration: InputDecoration(labelText: context.l10n.profilesName),
          ),
          ListItem<String>.options(
            leading: const Icon(TablerIcons.bolt),
            title: Text(context.l10n.workModeSettingTitle),
            value: _mode,
            options: ProfilesPage._modes,
            textBuilder: (mode) => _modeLabel(context, mode),
            onChanged: (value) => setState(() => _mode = value),
          ),
          AppTextField(
            controller: _upstream,
            sensitive: true,
            decoration: InputDecoration(
              labelText: context.l10n.profilesUpstreamSet,
            ),
          ),
        ],
      ),
    );
  }
}
