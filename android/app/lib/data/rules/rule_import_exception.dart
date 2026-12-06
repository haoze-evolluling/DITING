library;

class RuleImportException implements Exception {
  const RuleImportException(this.message);

  final String message;

  @override
  String toString() => 'RuleImportException: $message';
}
