library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/pages/hub/troubleshooting/error_report_sheet.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:material_ui/material_ui.dart';

class ErrorCodeDetailPage extends StatelessWidget {
  const ErrorCodeDetailPage({super.key, required this.code});

  final String code;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final definition = AppErrorCatalog.find(code);
    if (definition == null) {
      return CommonScaffold(
        title: l10n.errorDetailsTitle,
        body: NullStatus(
          label: l10n.errorCodeUnknown,
          description: l10n.errorCodeUnknownBody,
          illustration: NullStatusIllustration.error,
        ),
      );
    }
    return CommonScaffold(
      title: definition.code,
      body: PageBody(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 20),
            child: CommonCard(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 8,
                children: [
                  Text(
                    definition.title(l10n),
                    style: AppTextRole.pageTitle.of(context),
                  ),
                  Text(
                    definition.description(l10n),
                    style: AppTextRole.body.of(context),
                  ),
                ],
              ),
            ),
          ),
          SectionBlock(
            title: l10n.errorDetailsTitle,
            child: CommonCard(
              padding: const EdgeInsets.symmetric(vertical: 4),
              inert: true,
              child: Column(
                children: [
                  KeyValueRow(label: l10n.errorCode, value: definition.code),
                  KeyValueRow(
                    label: l10n.errorModule,
                    value:
                        '${definition.domain} · ${definition.domainLabel(l10n)}',
                  ),
                  KeyValueRow(
                    label: l10n.errorReason,
                    value: definition.reason,
                  ),
                  KeyValueRow(
                    label: l10n.errorSeverity,
                    value: definition.severityLabel(l10n),
                  ),
                  KeyValueRow(
                    label: l10n.errorRetryable,
                    value: definition.retryable
                        ? l10n.errorRetryableYes
                        : l10n.errorRetryableNo,
                  ),
                ],
              ),
            ),
          ),
          SectionBlock(
            title: l10n.errorAction,
            child: CommonCard(
              inert: true,
              child: Text(
                definition.action(l10n),
                style: AppTextRole.body.of(context),
              ),
            ),
          ),
          generateSection(
            title: l10n.errorActions,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.copy, size: 20),
                title: Text(l10n.errorCopyCode),
                onTap: () => copyErrorCode(context, definition.code),
              ),
              ListItem(
                leading: const Icon(TablerIcons.send, size: 20),
                title: Text(l10n.errorReportExport),
                subtitle: Text(l10n.errorReportExportBody),
                onTap: () => showErrorReportSheet(
                  context,
                  selectedCode: definition.code,
                ),
              ),
            ],
            footer: l10n.errorReportPrivacy,
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
