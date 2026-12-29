library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/state/error_code_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ErrorReportSheet extends ConsumerStatefulWidget {
  const ErrorReportSheet({super.key, this.selectedCode});

  final String? selectedCode;

  @override
  ConsumerState<ErrorReportSheet> createState() => _ErrorReportSheetState();
}

class _ErrorReportSheetState extends ConsumerState<ErrorReportSheet> {
  final _description = TextEditingController();
  bool _includeEvents = false;
  bool _busy = false;

  @override
  void dispose() {
    _description.dispose();
    super.dispose();
  }

  Future<void> _export() async {
    if (_busy) return;
    setState(() => _busy = true);
    final shared = await ref
        .read(errorReportServiceProvider)
        .export(
          l10n: context.l10n,
          version: ref.read(appVersionProvider),
          selectedCode: widget.selectedCode,
          description: _description.text,
          includeEvents: _includeEvents,
          records: ref.read(errorRecordsProvider),
        );
    if (!mounted) return;
    setState(() => _busy = false);
    if (shared) Navigator.of(context).pop();
    showAppSnack(
      context,
      shared
          ? context.l10n.errorReportExported
          : context.l10n.errorReportFailed,
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return Material(
      type: MaterialType.transparency,
      child: SingleChildScrollView(
        padding: EdgeInsets.fromLTRB(
          20,
          12,
          20,
          24 + MediaQuery.viewInsetsOf(context).bottom,
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              l10n.errorReportTitle,
              style: AppTextRole.pageTitle.of(context),
            ),
            const SizedBox(height: 8),
            Text(
              l10n.errorReportIntro,
              style: AppTextRole.supportingText.of(context),
            ),
            const SizedBox(height: 18),
            Text(
              l10n.errorReportDescription,
              style: AppTextRole.rowTitle.of(context),
            ),
            const SizedBox(height: 8),
            FilledInputTheme(
              child: AppTextField(
                controller: _description,
                minLines: 3,
                maxLines: 5,
                maxLength: 1000,
                decoration: InputDecoration(
                  hintText: l10n.errorReportDescriptionHint,
                ),
              ),
            ),
            const SizedBox(height: 10),
            ListItem.toggle(
              padding: EdgeInsets.zero,
              leading: const Icon(TablerIcons.logs, size: 20),
              title: Text(l10n.errorReportIncludeEvents),
              value: _includeEvents,
              onChanged: _busy
                  ? null
                  : (value) => setState(() => _includeEvents = value),
            ),
            const SizedBox(height: 14),
            TonalButton(
              icon: _busy
                  ? const CommonCircleLoading(size: 18)
                  : const Icon(TablerIcons.send),
              label: l10n.errorReportExport,
              onPressed: _busy ? null : _export,
            ),
          ],
        ),
      ),
    );
  }
}

Future<void> showErrorReportSheet(
  BuildContext context, {
  String? selectedCode,
}) => showSheet<void>(
  context: context,
  builder: (_) => ErrorReportSheet(selectedCode: selectedCode),
);
