library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/pages/system/app_info.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:material_ui/material_ui.dart';

class OpenSourceCreditsPage extends StatelessWidget {
  const OpenSourceCreditsPage({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return CommonScaffold(
      title: l10n.aboutCredits,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.aboutCreditsProjects,
            items: [
              _ProjectRow(
                glyph: TablerIcons.palette,
                name: 'FlClash',
                description: l10n.aboutCreditsUi,
                url: flClashRepositoryUrl,
              ),
              _ProjectRow(
                glyph: TablerIcons.shield_lock,
                name: 'BlockAds',
                description: l10n.aboutCreditsCore,
                url: blockAdsRepositoryUrl,
              ),
              _ProjectRow(
                glyph: TablerIcons.photo,
                name: 'Bettbox',
                description: l10n.aboutCreditsBettbox,
                url: bettboxRepositoryUrl,
              ),
            ],
            footer: l10n.aboutCreditsBody,
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}

class _ProjectRow extends StatelessWidget {
  const _ProjectRow({
    required this.glyph,
    required this.name,
    required this.description,
    required this.url,
  });

  final IconData glyph;
  final String name;
  final String description;
  final String url;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      leading: Icon(glyph),
      title: Text(name),
      subtitle: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 6,
        children: [
          Text(description),
          const MetaChip(label: 'GPL-3.0'),
        ],
      ),
      trailing: const Icon(TablerIcons.external_link, size: 20),
      onTap: () =>
          openLinkOrCopy(context, url, context.l10n.aboutLinkCopyFallback(url)),
    );
  }
}
