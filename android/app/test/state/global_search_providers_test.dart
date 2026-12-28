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

  test('普通模式能搜到域名白名单、设置项与二级页面', () {
    final containerInstance = container(AppWorkMode.normal);
    expect(routesFor(containerInstance, '域名白名单'), contains('/rules/allow'));
    expect(
      routesFor(containerInstance, '开机自启动'),
      contains('/settings/background'),
    );
    expect(
      routesFor(containerInstance, '开机自启动'),
      isNot(contains('/server/settings')),
    );
    expect(
      routesFor(containerInstance, 'CA 证书'),
      contains('/hub/https-inspection/ca'),
    );
    expect(routesFor(containerInstance, 'IPv6'), contains('/settings/ipv6'));
  });

  test('服务器模式隐藏隧道专属的二级页面与设置项', () {
    final containerInstance = container(AppWorkMode.server);
    expect(
      routesFor(containerInstance, '应用规则'),
      isNot(contains('/hub/app-rules')),
    );
    expect(
      routesFor(containerInstance, '禁止联网应用'),
      isNot(contains('/hub/blocked-apps')),
    );
    expect(
      routesFor(containerInstance, 'HTTPS 检查'),
      isNot(contains('/hub/https-inspection')),
    );
    expect(
      routesFor(containerInstance, 'CA 证书'),
      isNot(contains('/hub/https-inspection/ca')),
    );
    expect(
      routesFor(containerInstance, '连接限速'),
      isNot(contains('/network/connection-rate-limit')),
    );
    expect(routesFor(containerInstance, '流量统计'), isNot(contains('/traffic')));
    expect(
      routesFor(containerInstance, '状态详情'),
      isNot(contains('/home/status')),
    );
    expect(routesFor(containerInstance, '服务器设置'), contains('/server/settings'));
  });

  test('简洁模式隐藏隧道专属设置项但保留域名规则', () {
    final containerInstance = container(AppWorkMode.express);
    expect(
      routesFor(containerInstance, 'IPv6'),
      isNot(contains('/settings/ipv6')),
    );
    expect(
      routesFor(containerInstance, '自定义路由'),
      isNot(contains('/settings/route-include')),
    );
    expect(routesFor(containerInstance, '域名白名单'), contains('/rules/allow'));
  });
}

class _Mode extends WorkModeNotifier {
  _Mode(this.mode);

  final AppWorkMode mode;

  @override
  AppWorkMode build() => mode;
}
