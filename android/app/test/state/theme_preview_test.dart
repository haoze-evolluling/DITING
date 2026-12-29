import 'package:diting_android/app/theme/colors.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/widgets/appearance/theme_preview.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('主题色最多保留 maxThemeColors 个', () {
    final container = ProviderContainer();
    addTearDown(container.dispose);
    final notifier = container.read(themeColorProvider.notifier);
    var color = 0xFF010203;
    while (container.read(themeColorProvider).colors.length < maxThemeColors) {
      expect(notifier.add(color), isTrue);
      color++;
    }
    expect(notifier.add(0xFFABCDEF), isFalse);
    expect(container.read(themeColorProvider).colors.length, maxThemeColors);
    expect(notifier.add(defaultThemeColors.first), isFalse);
  });

  test('主题预览方案缓存有上限并淘汰旧项', () {
    const firstSeed = Color(0xFF100001);
    final first = demoColorScheme(
      seed: firstSeed,
      brightness: Brightness.light,
    );
    for (var index = 2; index <= 200; index++) {
      demoColorScheme(
        seed: Color(0xFF100000 + index),
        brightness: Brightness.light,
      );
    }
    expect(demoColorSchemeCacheSize(), lessThanOrEqualTo(64));
    final again = demoColorScheme(
      seed: firstSeed,
      brightness: Brightness.light,
    );
    expect(identical(first, again), isFalse);
  });
}
