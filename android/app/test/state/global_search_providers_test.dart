import 'package:diting_android/state/global_search_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  ProviderContainer container(AppWorkMode mode) {
    final instance = ProviderContainer(
      overrides: [workModeProvider.overrideWith(() => _Mode(mode))],
    );
    addTearDown(instance.dispose);
    return instance;
  }

  List<String> routesFor(ProviderContainer instance, String query) {
    instance.read(globalSearchQueryProvider.notifier).set(query);
    return instance
        .read(globalSearchResultsProvider)
        .map((entry) => entry.route)
        .toList();
  }

  test('普通模式搜索不到服务器设置', () {
    final routes = routesFor(container(AppWorkMode.normal), '服务器设置');
    expect(routes, isNot(contains('/server/settings')));
  });

  test('服务器模式能搜到服务器设置，但搜不到隧道专属入口', () {
    final containerInstance = container(AppWorkMode.server);
    expect(
      routesFor(containerInstance, '服务器设置'),
      contains('/server/settings'),
    );
    expect(
      routesFor(containerInstance, '应用规则'),
      isNot(contains('/hub/app-rules')),
    );
  });

  test('简洁模式既不显示服务器设置也不显示隧道专属入口', () {
    final containerInstance = container(AppWorkMode.express);
    expect(
      routesFor(containerInstance, '服务器设置'),
      isNot(contains('/server/settings')),
    );
    expect(
      routesFor(containerInstance, '应用规则'),
      isNot(contains('/hub/app-rules')),
    );
  });
}

class _Mode extends WorkModeNotifier {
  _Mode(this.mode);

  final AppWorkMode mode;

  @override
  AppWorkMode build() => mode;
}
