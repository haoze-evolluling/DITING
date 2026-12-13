import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/icon_badge.dart';
import 'package:diting_android/widgets/page_intro.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class ConfigTransferPage extends ConsumerWidget {
  const ConfigTransferPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auto = ref.watch(autoBackupSettingsProvider);
    final autoInfo = ref.watch(autoBackupInfoProvider).value;
    final latest = autoInfo?.latestAt;
    return CommonScaffold(
      title: context.l10n.transferTitle,
      body: PageBody(
        children: [
          PageIntroText(text: context.l10n.transferEntryIntro),
          generateSection(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            items: [
              _TransferEntry(
                glyph: TablerIcons.file_import,
                title: context.l10n.transferIoTitle,
                onPressed: () => context.push(HubPaths.configTransferIo),
              ),
              _TransferEntry(
                glyph: TablerIcons.cloud_upload,
                title: context.l10n.transferAutoBackupSection,
                subtitle: auto.enabled
                    ? context.l10n.transferAutoBackupIntervalValue(
                        auto.intervalHours,
                      )
                    : context.l10n.transferAutoDisabled,
                onPressed: () => context.push(HubPaths.configTransferAuto),
              ),
              _TransferEntry(
                glyph: TablerIcons.history,
                title: context.l10n.transferHistoryTitle,
                subtitle: latest == null
                    ? context.l10n.transferHistoryEmpty
                    : context.l10n.transferEntryHistoryCount(
                        autoInfo!.count,
                        _timeText(latest),
                      ),
                onPressed: () => context.push(HubPaths.configTransferHistory),
              ),
              _TransferEntry(
                glyph: TablerIcons.cloud_network,
                title: context.l10n.transferWebdav,
                onPressed: () => context.push(HubPaths.configTransferWebdav),
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  static String _timeText(DateTime time) {
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)} '
        '${two(time.hour)}:${two(time.minute)}';
  }
}

class _TransferEntry extends StatelessWidget {
  const _TransferEntry({
    required this.glyph,
    required this.title,
    this.subtitle,
    required this.onPressed,
  });

  final IconData glyph;
  final String title;
  final String? subtitle;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return ListItem(
      leading: IconBadge(
        glyph: glyph,
        size: 36,
        glyphSize: 20,
        color: context.raisedSurfaceLevel.colorOf(colorScheme),
        foregroundColor: colorScheme.primary,
      ),
      title: Text(title),
      subtitle: subtitle == null ? null : Text(subtitle!),
      trailing: const Icon(TablerIcons.chevron_right),
      onTap: onPressed,
    );
  }
}
