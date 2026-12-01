library;

/// 原生导入内核拒绝或执行失败时抛出。
///
/// 与「订阅在导入期间被删除」区分开：后者是正常情况（不写库），前者是真正的
/// 读库/写库错误，需要把原因显示给用户并写进运行日志。
class RuleImportException implements Exception {
  const RuleImportException(this.message);

  final String message;

  @override
  String toString() => 'RuleImportException: $message';
}
