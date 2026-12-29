import 'package:diting_android/data/vpn/power_state.dart';
import 'package:diting_android/widgets/dashboard/dashboard_density.dart';
import 'package:diting_android/pages/home/widgets/home_power_button.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

List<Widget> buildHomeHeadline({
  required BuildContext context,
  required WidgetRef ref,
  required PowerState state,
  required VoidCallback onPressed,
  EdgeInsets padding = const EdgeInsets.fromLTRB(32, 20, 32, 4),
}) {
  final opacity = ref.watch(homeOpacityProvider);
  final sentence = ref.watch(homeSentenceProvider);
  final text = state.isRunning || state == PowerState.starting
      ? sentence.running
      : sentence.stopped;
  final scale = DashboardDensityScope.scaleOf(context);
  final buttonOpacity = (opacity[HomeLayer.powerButton] ?? 1)
      .clamp(0.0, 1.0)
      .toDouble();
  final poemOpacity = (opacity[HomeLayer.poem] ?? 1).clamp(0.0, 1.0).toDouble();
  final poemColor = context.colorScheme.onSurfaceVariant;
  return [
    SizedBox(height: 8 * scale),
    HomePowerButton(state: state, onPressed: onPressed, opacity: buttonOpacity),
    if (text.isNotEmpty)
      Padding(
        padding: padding,
        child: Text(
          text,
          textAlign: TextAlign.center,
          style: AppTextRole.body
              .of(context)
              .copyWith(
                color: poemOpacity >= 1
                    ? poemColor
                    : poemColor.withValues(alpha: poemColor.a * poemOpacity),
              ),
        ),
      ),
    const SizedBox(height: 16),
  ];
}
