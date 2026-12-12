import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// 说明文字应放在 `generateSection` 的 items（卡片）内。
/// 卡片外的 `ListFooter` / `footer:` 只允许实时状态、空态等已审核文案。
///
/// 新增、删除或改写页脚后，需要同步更新 [_reviewedFooters]，
/// 并在提交时确认该文案确实不能放进卡片。
const _reviewedFooters = <String, int>{
  r"forms/form_page.dart|if (footer case final footer?) ListFooter(text: footer),":
      1,
  r"home/dashboard/cards/site_latency_sheet.dart|ListFooter(text: context.l10n.siteLatencySheetNotTested)":
      1,
  r"home/dashboard/cards/site_latency_sheet.dart|ListFooter(": 1,
  r"home/dashboard/detail/dashboard_detail_chart.dart|footer: caption,": 1,
  r"home/dashboard/detail/intranet_ip_detail_page.dart|footer: info == null || info.interfaceName.isEmpty":
      1,
  r"home/dashboard/detail/intranet_ip_detail_page.dart|footer: info != null && info.privateDns != 'off'":
      1,
  r"home/widgets/provider_sheet.dart|ListFooter(": 1,
  r"hub/agent/agent_api_page.dart|footer: ready": 1,
  r"hub/network/outbound_proxy_pages.dart|footer: _statusFooter(context.l10n, config),":
      1,
  r"hub/recognition/recognition_common.dart|return ListFooter(text: parts.join(' · '));":
      1,
  r"hub/troubleshooting/troubleshooting_codes_view.dart|footer: l10n.errorCodesCount(entries.length),":
      1,
  r"hub/troubleshooting/troubleshooting_issues_view.dart|child: ListFooter(text: l10n.troubleshootEventsCount(0)),":
      1,
  r"hub/troubleshooting/troubleshooting_issues_view.dart|footer: l10n.troubleshootEventsCount(filtered.length),":
      1,
  r"hub/troubleshooting/troubleshooting_issues_view.dart|child: ListFooter(text: l10n.troubleshootCaptureWarning),":
      1,
  r"hub/troubleshooting/troubleshooting_log_content_page.dart|footer: '${_kindLabel()} · ${widget.name}',":
      1,
  r"hub/troubleshooting/troubleshooting_logs_view.dart|footer: l10n.troubleshootLogsCount(entries.length),":
      1,
  r"logs/logs_bootstrap_page.dart|footer: hasData": 1,
  r"logs/logs_cache_page.dart|footer: context.l10n.logsCacheFooterCount(entries.length),":
      1,
  r"logs/logs_race_page.dart|footer: hasData": 1,
  r"observability/request_export_apps_sheet.dart|footer: visible.isEmpty ? l10n.obsAppsEmpty : null,":
      1,
  r"observability/request_export_page.dart|footer: l10n.obsExportSelectedColumns(_columns.length),":
      1,
  r"system/developer_page.dart|footer: context.l10n.devFooterWarning(_stressRowCount),":
      1,
  r"system/sponsor_page.dart|ListFooter(text: context.l10n.sponsorFooter),": 1,
  r"traffic/traffic_page.dart|footer: context.l10n.trafficShareWindow(": 1,
};

final _footerArgument = RegExp(r'\bfooter\s*:');

void main() {
  test('卡片外说明文字只出现在已审核的页脚中', () {
    final pages = _pagesDirectory();
    final found = <String, int>{};
    for (final entity in pages.listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) continue;
      final relative = entity.path
          .substring(pages.path.length + 1)
          .replaceAll(Platform.pathSeparator, '/');
      for (final line in entity.readAsLinesSync()) {
        final text = line.trim();
        if (text.isEmpty || text.startsWith('//')) continue;
        if (!text.contains('ListFooter(') && !_footerArgument.hasMatch(text)) {
          continue;
        }
        final fingerprint = '$relative|$text';
        found.update(fingerprint, (count) => count + 1, ifAbsent: () => 1);
      }
    }

    final unreviewed = <String>[
      for (final entry in found.entries)
        if (entry.value > (_reviewedFooters[entry.key] ?? 0))
          '${entry.key}（新增 ${entry.value - (_reviewedFooters[entry.key] ?? 0)} 处）',
    ];
    expect(
      unreviewed,
      isEmpty,
      reason:
          '发现未审核的卡片外说明文字。说明文字应放进卡片内的 ListItem；'
          '若确实是实时状态、空态等必要页脚，请确认文案后加入白名单。\n'
          '${unreviewed.join('\n')}',
    );

    final stale = <String>[
      for (final entry in _reviewedFooters.entries)
        if ((found[entry.key] ?? 0) < entry.value)
          '${entry.key}（缺少 ${entry.value - (found[entry.key] ?? 0)} 处）',
    ];
    expect(
      stale,
      isEmpty,
      reason:
          '白名单中的页脚已被删除或改写，请同步更新白名单。\n'
          '${stale.join('\n')}',
    );
  });
}

Directory _pagesDirectory() {
  final direct = Directory('lib/pages');
  if (direct.existsSync()) return direct;
  final root = _repoRoot();
  return Directory('${root.path}/android/app/lib/pages');
}

Directory _repoRoot() {
  var directory = Directory.current;
  while (!Directory('${directory.path}/.git').existsSync()) {
    final parent = directory.parent;
    if (parent.path == directory.path) {
      throw StateError('Repository root not found from ${Directory.current}');
    }
    directory = parent;
  }
  return directory;
}
