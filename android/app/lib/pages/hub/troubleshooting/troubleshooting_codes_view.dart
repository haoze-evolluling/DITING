library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_catalog.dart';
import 'package:diting_android/state/error_code_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class TroubleshootingCodesView extends ConsumerStatefulWidget {
  const TroubleshootingCodesView({super.key});

  @override
  ConsumerState<TroubleshootingCodesView> createState() =>
      _TroubleshootingCodesViewState();
}

class _TroubleshootingCodesViewState
    extends ConsumerState<TroubleshootingCodesView> {
  final _search = TextEditingController();
  String _query = '';
  String? _domain;

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final entries = AppErrorCatalog.search(_query, domain: _domain);
    final recentCount = ref.watch(errorRecordsCountProvider);
    final domains = AppErrorCatalog.values
        .map((entry) => entry.domain)
        .toSet()
        .toList(growable: false);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
          child: SearchField(
            controller: _search,
            hintText: l10n.errorCodesSearchHint,
            onChanged: (value) => setState(() => _query = value),
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: ChipRow(
            children: [
              FilterPill(
                label: l10n.errorCodesAll,
                selected: _domain == null,
                onPressed: _domain == null
                    ? null
                    : () => setState(() => _domain = null),
              ),
              for (final domain in domains)
                FilterPill(
                  label:
                      '$domain · ${AppErrorCatalog.domainLabel(l10n, domain)}',
                  selected: _domain == domain,
                  onPressed: _domain == domain
                      ? null
                      : () => setState(() => _domain = domain),
                ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: CommonCard(
            child: StatStrip(
              stats: [
                StatItem(
                  label: l10n.errorCodesRegistered,
                  value: '${AppErrorCatalog.values.length}',
                ),
                StatItem(label: l10n.errorRecentTitle, value: '$recentCount'),
              ],
            ),
          ),
        ),
        if (entries.isEmpty)
          Padding(
            padding: const EdgeInsets.only(top: 48),
            child: NullStatus(
              label: l10n.errorCodesNoMatch,
              description: l10n.errorCodesNoMatchBody,
              illustration: NullStatusIllustration.search,
            ),
          )
        else
          generateSection(
            title: l10n.errorCodesCatalog,
            items: [
              for (final entry in entries)
                ErrorCodeCard(
                  definition: entry,
                  onTap: () => context.push(errorCodeDetailsPath(entry.code)),
                ),
            ],
            footer: SectionNoteCard(
              text: l10n.errorCodesCount(entries.length),
              compact: true,
            ),
          ),
        const SizedBox(height: 24),
      ],
    );
  }
}
