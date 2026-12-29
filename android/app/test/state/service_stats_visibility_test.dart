import 'package:diting_android/state/service_stats_visibility.dart';
import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

class _Probe extends ConsumerStatefulWidget {
  const _Probe();

  @override
  ConsumerState<_Probe> createState() => _ProbeState();
}

class _ProbeState extends ConsumerState<_Probe>
    with PageVisibilityMixin<_Probe>, ServiceStatsVisibilityMixin<_Probe> {
  @override
  Widget build(BuildContext context) => const SizedBox.shrink();
}

void main() {
  testWidgets('页面不可见时释放统计轮询占用，恢复可见后重新占用', (tester) async {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    final visible = ValueNotifier(true);
    addTearDown(visible.dispose);

    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          home: ValueListenableBuilder<bool>(
            valueListenable: visible,
            builder: (context, value, child) =>
                TickerMode(enabled: value, child: child!),
            child: const _Probe(),
          ),
        ),
      ),
    );
    expect(container.read(serviceStatsWatchersProvider).count, 1);

    visible.value = false;
    await tester.pump();
    expect(container.read(serviceStatsWatchersProvider).count, 0);

    visible.value = true;
    await tester.pump();
    expect(container.read(serviceStatsWatchersProvider).count, 1);

    await tester.pumpWidget(const SizedBox.shrink());
    expect(container.read(serviceStatsWatchersProvider).count, 0);
  });
}
