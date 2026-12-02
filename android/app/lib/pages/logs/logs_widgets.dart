import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class LogsDashboardHero extends StatelessWidget {
  const LogsDashboardHero({
    super.key,
    required this.title,
    required this.description,
    this.padding = const EdgeInsets.fromLTRB(16, 8, 16, 4),
  });

  final String title;
  final String description;

  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return Padding(
      padding: padding,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        spacing: 6,
        children: [
          Text(title, style: AppTextRole.sectionTitle.of(context)),
          Text(
            description,
            style: AppTextRole.body
                .of(context)
                .copyWith(color: colorScheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }
}

class LogRefreshButton extends ConsumerWidget {
  const LogRefreshButton({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return IconButton(
      tooltip: context.l10n.logsRefresh,
      onPressed: () => ref.read(dnsLogRevisionProvider.notifier).bump(),
      icon: const Icon(TablerIcons.refresh),
    );
  }
}

class LogStatsRangeSelector<T> extends StatelessWidget {
  const LogStatsRangeSelector({
    super.key,
    required this.values,
    required this.labelOf,
    required this.value,
    required this.onChanged,
  });

  final List<T> values;
  final String Function(T value) labelOf;
  final T value;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) {
    return ChipRow(
      children: [
        for (final option in values)
          FilterPill(
            label: labelOf(option),
            selected: option == value,
            onPressed: () => onChanged(option),
          ),
      ],
    );
  }
}
