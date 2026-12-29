library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/data/cleanup/cleanup_categories.dart';
import 'package:diting_android/data/mock/mock_data.dart';

part 'global_search_data_pages.dart';
part 'global_search_pages.dart';
part 'global_search_route_keywords.dart';
part 'global_search_route_keywords_en.dart';
part 'global_search_route_keywords_en_app.dart';
part 'global_search_settings.dart';
part 'global_search_settings_ui.dart';

class GlobalSearchEntry {
  GlobalSearchEntry({
    required this.title,
    required this.route,
    required this.group,
    this.subtitle = '',
    this.glyphName = 'search',
    this.keywords = const [],
  }) : titleLower = title.toLowerCase(),
       subtitleLower = subtitle.toLowerCase(),
       keywordsLower = [for (final keyword in keywords) keyword.toLowerCase()],
       groupLower = group.toLowerCase();

  final String title;
  final String subtitle;
  final String route;
  final String group;
  final String glyphName;
  final List<String> keywords;
  final String titleLower;
  final String subtitleLower;
  final List<String> keywordsLower;
  final String groupLower;

  bool matches(String lowercaseQuery) => matchScore(lowercaseQuery) >= 0;

  int matchScore(String lowercaseQuery) {
    final tokens = lowercaseQuery
        .split(RegExp(r'\s+'))
        .where((token) => token.isNotEmpty);
    var total = 0;
    var matched = false;
    for (final token in tokens) {
      final score = _tokenScore(token);
      if (score < 0) return -1;
      total += score;
      matched = true;
    }
    return matched ? total : -1;
  }

  int _tokenScore(String token) {
    if (titleLower == token) return 0;
    if (titleLower.startsWith(token)) return 1;
    if (titleLower.contains(token)) return 2;
    if (subtitleLower == token) return 3;
    if (subtitleLower.contains(token)) return 4;
    for (final keywordLower in keywordsLower) {
      if (keywordLower == token) return 5;
      if (keywordLower.contains(token)) return 6;
    }
    if (groupLower.contains(token)) return 7;
    return -1;
  }
}

GlobalSearchEntry _entry(
  String title,
  String route,
  String group, {
  String subtitle = '',
  String glyphName = 'search',
  List<String> keywords = const [],
}) => GlobalSearchEntry(
  title: title,
  subtitle: subtitle,
  route: route,
  group: group,
  glyphName: glyphName,
  keywords: keywords,
);

const _featureKeywords = <String, List<String>>{
  'provider_management': [
    'dns',
    'doh',
    'dot',
    'udp',
    'tcp',
    '服务商',
    '上游',
    '解析服务',
    'dns server',
  ],
  'resolution_mode': [
    'resolution',
    'smart',
    'parallel',
    'race',
    'backup',
    '解析',
    '竞速',
    '主备',
    '智能选择',
  ],
  'cache_settings': ['cache', 'ttl', '缓存', '生存时间', 'dns cache'],
  'service_display': ['visibility', 'provider', '显示', '服务商', '隐藏服务'],
  'server_settings': [
    'server',
    'dns server',
    'port',
    'root',
    '服务器',
    '监听',
    '端口',
  ],
  'rule_control': [
    'rules',
    'block',
    'allow',
    'rewrite',
    '拦截',
    '规则',
    '黑名单',
    '白名单',
    '覆写',
    '域名规则',
  ],
  'subscriptions': [
    'subscription',
    'subscriptions',
    'rules',
    '订阅',
    '规则订阅',
    '订阅源',
  ],
  'app_rules': ['app', 'apps', 'rules', '应用规则', '分应用', '应用控制'],
  'privacy_suite': [
    'privacy',
    'svcb',
    'https',
    'rebinding',
    '隐私',
    '重绑定',
    'dns 隐私',
  ],
  'flow_view': ['flow', 'connection', 'connections', '连接', '监控', '实时连接'],
  'traffic_stats': ['traffic', '流量', '统计', '应用流量'],
  'network_tools': [
    'tools',
    'ping',
    'dns lookup',
    'traceroute',
    '工具',
    '诊断',
    '网络诊断',
  ],
  'connection_rate_limit': ['rate limit', 'limit', '限速', '连接', '速率', '突发'],
  'https_inspection': ['https', 'mitm', 'inspection', '抓包', '解密', '证书', 'ca'],
  'outbound_proxy': ['proxy', 'socks5', 'http', '代理', '出站', '代理服务器'],
  'data_management': [
    'backup',
    'export',
    'import',
    'webdav',
    'json',
    '备份',
    '迁移',
    '导入',
    '导出',
    '云同步',
  ],
  'log_retention': ['log', 'logs', 'retention', '日志', '保留', '日志模式', '悬浮窗'],
  'logs': ['logs', 'requests', '日志', '请求', '仪表盘', '统计'],
  'troubleshooting': [
    'troubleshooting',
    'error',
    'errors',
    'crash',
    '故障',
    '排查',
    '错误',
    '崩溃',
    '诊断',
  ],
  'data_cleanup': ['cleanup', 'clear', '清理', '删除', '重置'],
  'foreground_behavior': [
    'foreground',
    'background',
    'boot',
    'watchdog',
    '前后台',
    '自启动',
    '看门狗',
    '后台',
    '电池',
  ],
  'appearance': [
    'appearance',
    'theme',
    'font',
    'wallpaper',
    '外观',
    '主题',
    '字体',
    '壁纸',
    '背景',
    '颜色',
    '图标',
  ],
  'other_settings': ['settings', 'language', 'mode', '设置', '语言', '模式', '其他设置'],
  'app_info': [
    'about',
    'update',
    'version',
    'sponsor',
    '关于',
    '更新',
    '版本',
    '赞助',
    '开源',
  ],
};

List<GlobalSearchEntry> _extraCommands(AppL10n l10n) {
  final group = l10n.searchGroupTools;
  return [
    _entry(
      l10n.healthTitle,
      '/health',
      group,
      subtitle: l10n.healthIntro,
      glyphName: 'verified',
      keywords: const ['health', '健康', '评分', '保护', '体检'],
    ),
    _entry(
      l10n.hitRankingTitle,
      '/logs/hit-ranking',
      group,
      subtitle: l10n.hitRankingEntrySubtitle,
      glyphName: 'rules',
      keywords: const ['hit', 'ranking', 'blocked', '命中', '排行', '拦截', '域名'],
    ),
    _entry(
      l10n.ruleTestTitle,
      '/hub/rules/test',
      group,
      subtitle: l10n.ruleTestEnterSubtitle,
      glyphName: 'search',
      keywords: const ['rule test', 'test', 'domain', '规则测试', '测试', '域名', '判定'],
    ),
    _entry(
      l10n.blockPauseTitle,
      '/hub/rules/pause',
      group,
      subtitle: l10n.blockPauseEntrySubtitle,
      glyphName: 'block',
      keywords: const [
        'pause',
        'temporary',
        'allowlist',
        '暂停',
        '临时',
        '白名单',
        '放行',
      ],
    ),
    _entry(
      l10n.dnsLeakSection,
      '/tools/dns-leak',
      group,
      glyphName: 'shield',
      keywords: const ['dns leak', 'leak', '泄漏', '泄露', '检测', 'dns'],
    ),
    _entry(
      l10n.captiveSection,
      '/tools/captive-portal',
      group,
      glyphName: 'wifi',
      keywords: const ['captive', 'portal', 'wifi', '认证', '门户', '登录'],
    ),
    _entry(
      l10n.devIpQuality,
      '/ip-quality',
      group,
      glyphName: 'target',
      keywords: const ['ip quality', 'ip', '质量', '住宅', '原生', '出口', '检测'],
    ),
    _entry(
      l10n.hubAiAnalysis,
      '/hub/agent',
      group,
      glyphName: 'sparkle',
      keywords: const ['ai', 'agent', 'analysis', '分析', '智能', '大模型'],
    ),
  ];
}

List<GlobalSearchEntry> buildGlobalSearchIndex(
  AppL10n l10n, {
  Set<String> excludedKeys = const {},
  bool hasTunnelFeatures = true,
  bool serverMode = false,
}) {
  final entries = <GlobalSearchEntry>[
    for (final category in mockFeatureCategories(l10n))
      for (final card in category.cards)
        if (card.isFixed || !excludedKeys.contains(card.featureKey))
          GlobalSearchEntry(
            title: card.title,
            subtitle: card.description,
            route: card.route,
            group: category.title,
            glyphName: card.glyphName,
            keywords: [card.description, ...?_featureKeywords[card.featureKey]],
          ),
    ..._extraCommands(l10n),
    ..._dnsPageEntries(l10n),
    ..._rulePageEntries(l10n, excludedKeys),
    ..._networkPageEntries(l10n, excludedKeys),
    ..._advancedPageEntries(l10n, excludedKeys),
    ..._interfacePageEntries(l10n),
    ..._homePageEntries(l10n, serverMode),
    ..._systemPageEntries(l10n),
    ..._dataPageEntries(l10n),
    ..._ruleSettingEntries(l10n, excludedKeys, hasTunnelFeatures),
    ..._dnsSettingEntries(l10n),
    ..._networkSettingEntries(l10n, excludedKeys),
    ..._advancedSettingEntries(l10n, excludedKeys),
    ..._dataSettingEntries(l10n),
    ..._interfaceSettingEntries(l10n),
    ..._foregroundSettingEntries(l10n, hasTunnelFeatures),
    ..._serverSettingEntries(l10n, excludedKeys),
    ..._aboutSettingEntries(l10n),
  ];
  final result = <GlobalSearchEntry>[];
  final seenRoutes = <String>{};
  for (final entry in entries) {
    final extra = seenRoutes.add(entry.route)
        ? _routeKeywords[entry.route]
        : null;
    final english =
        _routeKeywordsEnHub[entry.route] ?? _routeKeywordsEnApp[entry.route];
    if (extra == null && english == null) {
      result.add(entry);
      continue;
    }
    result.add(
      GlobalSearchEntry(
        title: entry.title,
        subtitle: entry.subtitle,
        route: entry.route,
        group: entry.group,
        glyphName: entry.glyphName,
        keywords: [...entry.keywords, ...?extra, ...?english],
      ),
    );
  }
  return result;
}

List<GlobalSearchEntry> filterGlobalSearch(
  List<GlobalSearchEntry> entries,
  String query,
) {
  final lowercaseQuery = query.trim().toLowerCase();
  if (lowercaseQuery.isEmpty) return const [];
  final scored = <({GlobalSearchEntry entry, int score, int index})>[];
  for (var index = 0; index < entries.length; index++) {
    final entry = entries[index];
    final score = entry.matchScore(lowercaseQuery);
    if (score >= 0) {
      scored.add((entry: entry, score: score, index: index));
    }
  }
  scored.sort((a, b) {
    final byScore = a.score.compareTo(b.score);
    if (byScore != 0) return byScore;
    return a.index.compareTo(b.index);
  });
  return [for (final item in scored) item.entry];
}
