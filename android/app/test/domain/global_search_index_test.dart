import 'package:diting_android/data/search/global_search_index.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_test/flutter_test.dart';

void main() {
  final entries = [
    GlobalSearchEntry(
      title: 'DNS 缓存',
      subtitle: '缓存设置',
      route: '/hub/cache',
      group: 'DNS',
      keywords: ['memory', 'cache'],
    ),
    GlobalSearchEntry(title: '规则测试', route: '/hub/rules/test', group: '常用命令'),
    GlobalSearchEntry(
      title: '保护健康',
      route: '/health',
      group: '常用命令',
      keywords: ['health'],
    ),
  ];

  test('an empty or whitespace query yields no results', () {
    expect(filterGlobalSearch(entries, ''), isEmpty);
    expect(filterGlobalSearch(entries, '   '), isEmpty);
  });

  test('matches title, subtitle, group and keywords', () {
    expect(filterGlobalSearch(entries, 'cache').map((e) => e.route), [
      '/hub/cache',
    ]);
    expect(filterGlobalSearch(entries, '健康').map((e) => e.route), ['/health']);
    expect(filterGlobalSearch(entries, 'dns').map((e) => e.route), [
      '/hub/cache',
    ]);
    expect(filterGlobalSearch(entries, '规则').map((e) => e.route), [
      '/hub/rules/test',
    ]);
  });

  test('an unmatched query yields nothing', () {
    expect(filterGlobalSearch(entries, 'zzz'), isEmpty);
  });

  test('multi-token queries require every token to match', () {
    expect(filterGlobalSearch(entries, 'dns 缓存').map((e) => e.route), [
      '/hub/cache',
    ]);
    expect(filterGlobalSearch(entries, 'dns 不存在'), isEmpty);
  });

  test('title matches rank ahead of keyword matches', () {
    final ranked = [
      GlobalSearchEntry(
        title: '其他页面',
        route: '/other',
        group: '测试',
        keywords: ['白名单'],
      ),
      GlobalSearchEntry(title: '域名白名单', route: '/rules/allow', group: '测试'),
    ];
    expect(filterGlobalSearch(ranked, '白名单').map((e) => e.route), [
      '/rules/allow',
      '/other',
    ]);
  });

  test('connection rate limiting is indexed for every tunnel mode', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(l10n);
    expect(
      entries.map((entry) => entry.route),
      contains('/network/connection-rate-limit'),
    );
  });

  test('excluded keys are omitted from the index', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(
      l10n,
      excludedKeys: {'server_settings'},
    );
    expect(
      entries.map((entry) => entry.route),
      isNot(contains('/server/settings')),
    );
  });

  test('domain allowlist and secondary pages are searchable', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(l10n);
    final allowlist = filterGlobalSearch(entries, '域名白名单');
    expect(allowlist.first.route, '/rules/allow');
    expect(allowlist.map((entry) => entry.route), contains('/rules/allow'));
    expect(
      filterGlobalSearch(entries, '开机自启动').map((entry) => entry.route),
      contains('/settings/background'),
    );
    expect(
      filterGlobalSearch(entries, 'CA 证书').map((entry) => entry.route),
      containsAll([
        '/hub/https-inspection/ca',
        '/hub/https-inspection/ca/guide',
      ]),
    );
    expect(
      filterGlobalSearch(entries, 'WebDAV').map((entry) => entry.route),
      contains('/hub/config-transfer/webdav'),
    );
    expect(
      filterGlobalSearch(entries, '错误码').map((entry) => entry.route),
      contains('/hub/troubleshooting/errors'),
    );
  });

  test('section titles and aliases are searchable', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(l10n);
    expect(
      filterGlobalSearch(entries, '速率与突发').map((entry) => entry.route),
      contains('/network/connection-rate-limit'),
    );
    expect(
      filterGlobalSearch(entries, '启动与保活').map((entry) => entry.route),
      contains('/server/settings'),
    );
    expect(
      filterGlobalSearch(entries, 'DNS 隐私').map((entry) => entry.route),
      contains('/network/privacy'),
    );
    expect(
      filterGlobalSearch(entries, '审计时间线').map((entry) => entry.route),
      contains('/automation'),
    );
    expect(
      filterGlobalSearch(entries, '预设规则受保护').map((entry) => entry.route),
      contains('/rules/allow'),
    );
    expect(
      filterGlobalSearch(entries, 'allowlist').map((entry) => entry.route),
      contains('/rules/allow'),
    );
  });

  test('secondary pages follow their feature exclusions', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(
      l10n,
      excludedKeys: {'https_inspection', 'app_rules'},
      hasTunnelFeatures: false,
    );
    final routes = entries.map((entry) => entry.route).toSet();
    expect(routes, isNot(contains('/hub/https-inspection/ca')));
    expect(routes, isNot(contains('/hub/https-inspection/apps')));
    expect(routes, isNot(contains('/hub/blocked-apps')));
    expect(routes, isNot(contains('/settings/ipv6')));
    expect(routes, contains('/rules/allow'));
  });

  test('server mode omits home detail pages', () {
    final l10n = lookupAppL10n(const Locale('zh'));
    final entries = buildGlobalSearchIndex(l10n, serverMode: true);
    expect(
      entries.map((entry) => entry.route),
      isNot(contains('/home/status')),
    );
  });

  test('english synonyms match routes in both locales', () {
    for (final locale in const [Locale('zh'), Locale('en')]) {
      final l10n = lookupAppL10n(locale);
      final entries = buildGlobalSearchIndex(l10n);
      expect(
        filterGlobalSearch(entries, 'font size').map((entry) => entry.route),
        contains('/font-size'),
      );
      expect(
        filterGlobalSearch(entries, 'wallpaper').map((entry) => entry.route),
        contains('/theme/background'),
      );
      expect(
        filterGlobalSearch(entries, 'transparency').map((entry) => entry.route),
        contains('/theme/home-opacity'),
      );
      expect(
        filterGlobalSearch(
          entries,
          'battery optimization',
        ).map((entry) => entry.route),
        contains('/settings/background'),
      );
      expect(
        filterGlobalSearch(entries, 'dns provider').map((entry) => entry.route),
        contains('/hub/providers'),
      );
    }
  });

  test('chinese keywords still match in the english locale', () {
    final l10n = lookupAppL10n(const Locale('en'));
    final entries = buildGlobalSearchIndex(l10n);
    expect(
      filterGlobalSearch(entries, '域名白名单').map((entry) => entry.route),
      contains('/rules/allow'),
    );
    expect(
      filterGlobalSearch(entries, '开机自启动').map((entry) => entry.route),
      contains('/settings/background'),
    );
  });
}
