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
