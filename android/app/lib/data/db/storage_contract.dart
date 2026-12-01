library;

enum DatabaseKind {
  normalRules(StorageContract.normalRulesDatabase, 0x44495431),
  normalLogs(StorageContract.normalLogsDatabase, 0x44495432),
  expressRules(StorageContract.expressRulesDatabase, 0x44495433),
  expressLogs(StorageContract.expressLogsDatabase, 0x44495434),
  serverRules(StorageContract.serverRulesDatabase, 0x44495435),
  serverLogs(StorageContract.serverLogsDatabase, 0x44495436),
  global(StorageContract.globalDatabase, 0x44495437);

  const DatabaseKind(this.fileName, this.applicationId);

  final String fileName;

  final int applicationId;

  bool get isRules => switch (this) {
    DatabaseKind.normalRules ||
    DatabaseKind.expressRules ||
    DatabaseKind.serverRules => true,
    _ => false,
  };

  static DatabaseKind? fromFileName(String fileName) {
    for (final kind in values) {
      if (kind.fileName == fileName) return kind;
    }
    return null;
  }
}

abstract final class StorageContract {
  static const normalRulesDatabase = 'diting_normal_rules_v2';
  static const normalLogsDatabase = 'diting_normal_logs_v2';
  static const expressRulesDatabase = 'diting_express_rules_v2';
  static const expressLogsDatabase = 'diting_express_logs_v2';
  static const serverRulesDatabase = 'diting_server_rules_v2';
  static const serverLogsDatabase = 'diting_server_logs_v2';
  static const globalDatabase = 'diting_global_v2';

  /// v2：简洁模式日志库补齐 http_request_log / app_traffic_daily 两张表，
  /// 使简洁模式与普通模式具备相同的 HTTP 记录与按应用流量统计能力。
  /// v3：规则唯一索引纳入 denyallow，避免不同 denyallow 的规则被误合并。
  /// v4：dns_log 补齐客户端、上游与响应字段（clientIp/clientName/protocol/
  /// upstreamProvider/rcode/cacheHit/durationMs/ttl），并新增按客户端、上游查询的索引。
  /// v5：新增 scriptlet_rule / remove_param_rule，用于把 AdGuard 的
  /// 脚本规则和 URL 参数清洗规则真正下发到 MITM 引擎。
  /// v6：新增 ip_rule，用于在 DNS 解析出地址后按 IP/CIDR 补充拦截。
  /// v7：订阅不再区分黑白名单 / hosts 收录类型。合并同 URL 的重复订阅，
  /// 订阅唯一性改为仅按 URL 判定。
  static const schemaVersion = 7;

  static const allDatabases = <String>[
    normalRulesDatabase,
    normalLogsDatabase,
    expressRulesDatabase,
    expressLogsDatabase,
    serverRulesDatabase,
    serverLogsDatabase,
    globalDatabase,
  ];
}
