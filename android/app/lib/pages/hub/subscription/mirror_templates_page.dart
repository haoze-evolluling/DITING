// ignore_for_file: sort_child_properties_last

part of 'subscription_tools_pages.dart';

class MirrorTemplatesPage extends ConsumerWidget {
  const MirrorTemplatesPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final templates = ref.watch(mirrorTemplatesProvider);
    final rows = templates.value;
    return CommonScaffold(
      title: context.l10n.mirrorTplTitle,
      iconActions: [
        IconButtonData(
          glyph: TablerIcons.plus,
          tooltip: context.l10n.mirrorTplAdd,
          onPressed: () => _add(context, ref),
        ),
      ],
      body: PageBody(
        children: [
          if (rows != null) GlobalMirrorSection(templates: rows),
          generateSection(
            title: context.l10n.mirrorTplActions,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.info_circle),
                title: Text(context.l10n.mirrorTplFormatExample),
                onTap: () => _showFormatGuide(context),
              ),
            ],
          ),
          if (templates.hasError)
            generateSection(
              title: context.l10n.mirrorTplSaved,
              items: [
                ListItem(
                  leading: Icon(TablerIcons.alert_circle),
                  title: Text(context.l10n.mirrorTplReadFailed),
                  subtitle: Text(context.l10n.mirrorTplReadFailedSubtitle),
                ),
              ],
            )
          else
            generateSection(
              title: context.l10n.mirrorTplSavedCount(rows?.length ?? 0),
              items: [
                if (rows == null)
                  ListItem(
                    leading: const Icon(TablerIcons.info_circle),
                    title: Text(context.l10n.mirrorTplReading),
                  )
                else if (rows.isEmpty)
                  ListItem(
                    leading: const Icon(TablerIcons.info_circle),
                    title: Text(context.l10n.mirrorTplEmpty),
                  )
                else
                  for (final row in rows)
                    ListItem(
                      leading: const Icon(
                        TablerIcons.flip_horizontal,
                        size: 20,
                      ),
                      title: Text(row.name),
                      subtitle: Text(row.template),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          IconButton(
                            tooltip: context.l10n.commonEdit,
                            onPressed: () => _edit(context, ref, row),
                            icon: const Icon(TablerIcons.pencil, size: 20),
                          ),
                          IconButton(
                            tooltip: context.l10n.commonDelete,
                            onPressed: () => _remove(context, ref, row),
                            icon: const Icon(TablerIcons.trash, size: 20),
                          ),
                        ],
                      ),
                    ),
              ],
            ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  Future<void> _remove(
    BuildContext context,
    WidgetRef ref,
    MirrorTemplateRecord row,
  ) async {
    final confirmed = await showDestructiveConfirm(
      context,
      title: context.l10n.mirrorTplDeleteTitle,
      message: Text(context.l10n.mirrorTplDeleteMessage(row.name)),
    );
    if (!confirmed || !context.mounted) return;
    await ref.read(mirrorTemplateActionsProvider).remove(row.id);
    ref.read(globalMirrorProvider.notifier).templateRemoved(row.template);
  }

  Future<void> _add(BuildContext context, WidgetRef ref) async {
    final result = await _editTemplate(context);
    if (result == null) return;
    final id = await ref
        .read(mirrorTemplateActionsProvider)
        .create(name: result.name, template: result.template);
    if (id == null && context.mounted) {
      showAppSnack(context, context.l10n.mirrorTplDuplicate);
    }
  }

  Future<void> _edit(
    BuildContext context,
    WidgetRef ref,
    MirrorTemplateRecord row,
  ) async {
    final result = await _editTemplate(
      context,
      initial: (name: row.name, template: row.template),
    );
    if (result == null) return;
    final ok = await ref
        .read(mirrorTemplateActionsProvider)
        .update(id: row.id, name: result.name, template: result.template);
    if (!ok) {
      if (context.mounted) {
        showAppSnack(context, context.l10n.mirrorTplDuplicateSave);
      }
      return;
    }
    ref
        .read(globalMirrorProvider.notifier)
        .templateChanged(row.template, result.template);
  }

  Future<({String name, String template})?> _editTemplate(
    BuildContext context, {
    ({String name, String template})? initial,
  }) {
    return showFloatingDialog<({String name, String template})>(
      context: context,
      child: _TemplateDialog(initial: initial),
    );
  }

  void _showFormatGuide(BuildContext context) {
    showFloatingDialog<void>(
      context: context,
      child: CommonDialog(
        title: context.l10n.mirrorTplFormatTitle,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          spacing: 8,
          children: [
            Text(context.l10n.mirrorTplFormatIntro),
            Text(context.l10n.mirrorTplFormatUrl('{url}')),
            Text(context.l10n.mirrorTplFormatScheme('{scheme}')),
            Text(context.l10n.mirrorTplFormatUrlEncoded('{urlEncoded}')),
            Text(context.l10n.mirrorTplFormatHost('{host}')),
            Text(context.l10n.mirrorTplFormatPath('{path}')),
            Text(context.l10n.mirrorTplFormatPathAndQuery('{pathAndQuery}')),
            Text(context.l10n.mirrorTplFormatSample('{url}')),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(context.l10n.uiClose),
          ),
        ],
      ),
    );
  }
}

class _TemplateDialog extends StatefulWidget {
  const _TemplateDialog({this.initial});

  final ({String name, String template})? initial;

  @override
  State<_TemplateDialog> createState() => _TemplateDialogState();
}

class _TemplateDialogState extends State<_TemplateDialog> {
  static final _placeholder = RegExp(
    r'\{(url|scheme|urlEncoded|host|path|pathAndQuery)\}',
  );

  late final _name = TextEditingController(text: widget.initial?.name ?? '');
  late final _template = TextEditingController(
    text: widget.initial?.template ?? '',
  );

  @override
  void dispose() {
    _name.dispose();
    _template.dispose();
    super.dispose();
  }

  bool get _valid =>
      _template.text.startsWith('http') &&
      _placeholder.hasMatch(_template.text);

  void _submit() {
    if (!_valid || _name.text.trim().isEmpty) {
      return;
    }
    Navigator.of(context)
        .pop((name: _name.text.trim(), template: _template.text.trim()));
  }

  @override
  Widget build(BuildContext context) {
    return CommonDialog(
      title: widget.initial == null
          ? context.l10n.mirrorTplAddTitle
          : context.l10n.mirrorTplEditTitle,
      hasFields: true,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 10,
        children: [
          AppTextField(
            controller: _name,
            onChanged: (_) => setState(() {}),
            decoration: InputDecoration(
              labelText: context.l10n.mirrorTplNameLabel,
              hintText: context.l10n.mirrorTplNameHint,
            ),
          ),
          AppTextField(
            controller: _template,
            sensitive: true,
            onChanged: (_) => setState(() {}),
            decoration: InputDecoration(
              labelText: context.l10n.mirrorTplAddressLabel,
              hintText: 'https://mirror.example.com/{url}',
            ),
          ),
          Text(
            _valid
                ? context.l10n.mirrorTplFormatPlaceholders(
                    '{url}',
                    '{scheme}',
                    '{urlEncoded}',
                    '{host}',
                    '{path}',
                    '{pathAndQuery}',
                  )
                : context.l10n.mirrorTplInvalid,
            style: AppTextRole.supportingText
                .of(context)
                .copyWith(
                  color: _valid
                      ? context.colorScheme.onSurfaceVariant
                      : context.colorScheme.error,
                ),
          ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(context.l10n.uiCancel),
        ),
        TextButton(
          onPressed: _valid && _name.text.trim().isNotEmpty ? _submit : null,
          child: Text(context.l10n.commonSave),
        ),
      ],
    );
  }
}
