library;

import 'package:diting_android/app/l10n/l10n.dart';

/// 四位稳定标识：两位功能域 + 两位原因序号。编码不包含严重级别等易变属性。
final errorCodePattern = RegExp(r'^[A-Z]{2}[0-9]{2}$');

enum AppErrorSeverity { info, warning, error, fatal }

class AppErrorCode {
  const AppErrorCode({
    required this.code,
    required this.domain,
    required this.reason,
    required this.severity,
    required this.retryable,
    required this.titleZh,
    required this.titleEn,
    required this.descriptionZh,
    required this.descriptionEn,
    required this.actionZh,
    required this.actionEn,
    this.aliases = const [],
  });

  final String code;
  final String domain;
  final String reason;
  final AppErrorSeverity severity;
  final bool retryable;
  final String titleZh;
  final String titleEn;
  final String descriptionZh;
  final String descriptionEn;
  final String actionZh;
  final String actionEn;

  /// 内部技术原因。只用于映射和诊断，不能直接展示给用户。
  final List<String> aliases;

  String title(AppL10n l10n) => l10n.localeName == 'zh' ? titleZh : titleEn;

  String description(AppL10n l10n) =>
      l10n.localeName == 'zh' ? descriptionZh : descriptionEn;

  String action(AppL10n l10n) => l10n.localeName == 'zh' ? actionZh : actionEn;

  String domainLabel(AppL10n l10n) => switch (domain) {
    'DN' => l10n.errorDomainDns,
    'NW' => l10n.errorDomainNetwork,
    'RU' => l10n.errorDomainRules,
    'DB' => l10n.errorDomainDatabase,
    'SY' => l10n.errorDomainSystem,
    'CF' => l10n.errorDomainConfig,
    'AI' => l10n.errorDomainAgent,
    'UP' => l10n.errorDomainUpdate,
    'UI' => l10n.errorDomainUi,
    _ => l10n.errorDomainUnknown,
  };

  String severityLabel(AppL10n l10n) => switch (severity) {
    AppErrorSeverity.info => l10n.errorSeverityInfo,
    AppErrorSeverity.warning => l10n.errorSeverityWarning,
    AppErrorSeverity.error => l10n.errorSeverityError,
    AppErrorSeverity.fatal => l10n.errorSeverityFatal,
  };
}
