library;

import 'dart:async';

import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/state/connection_rate_limit_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/rate_limit_stepper_row.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class ConnectionRateLimitPage extends ConsumerWidget {
  const ConnectionRateLimitPage({super.key});

  Future<void> _save(
    BuildContext context,
    WidgetRef ref,
    VoidCallback write,
  ) async {
    write();
    final error = await ref
        .read(powerProvider.notifier)
        .applyDnsConfigIfRunning();
    if (error == null || !context.mounted) return;
    showAppSnack(
      context,
      presentAppError(error, domain: 'DN', source: 'rate_limit_apply'),
    );
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = context.l10n;
    final state = ref.watch(connectionRateLimitProvider);
    final notifier = ref.read(connectionRateLimitProvider.notifier);
    return CommonScaffold(
      title: l10n.connectionRateLimitTitle,
      body: PageBody(
        children: [
          generateSection(
            title: l10n.connectionRateLimitSectionSwitch,
            items: [
              ListItem(
                leading: const Icon(TablerIcons.gauge),
                title: Text(l10n.connectionRateLimitEnable),
                subtitle: Text(l10n.connectionRateLimitEnableDesc),
                trailing: CommonSwitch(
                  value: state.enabled,
                  onChanged: (value) => unawaited(
                    _save(context, ref, () => notifier.setEnabled(value)),
                  ),
                  semanticLabel: l10n.connectionRateLimitEnable,
                ),
              ),
            ],
          ),
          generateSection(
            title: l10n.connectionRateLimitSectionParameters,
            footer: l10n.connectionRateLimitFooter,
            items: [
              RateLimitStepperRow(
                glyph: TablerIcons.gauge,
                label: l10n.connectionRateLimitRate,
                value: state.rate,
                min: ConnectionRateLimitSettings.minRate,
                max: ConnectionRateLimitSettings.maxRate,
                step: 5,
                enabled: state.enabled,
                onChanged: (value) => unawaited(
                  _save(context, ref, () => notifier.setRate(value)),
                ),
              ),
              RateLimitStepperRow(
                glyph: TablerIcons.topology_star,
                label: l10n.connectionRateLimitBurst,
                value: state.burst,
                min: ConnectionRateLimitSettings.minBurst,
                max: ConnectionRateLimitSettings.maxBurst,
                step: 10,
                enabled: state.enabled,
                onChanged: (value) => unawaited(
                  _save(context, ref, () => notifier.setBurst(value)),
                ),
              ),
            ],
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
