library;

import 'package:sqflite/sqflite.dart';

bool isDatabaseCorruption(DatabaseException error) {
  if (error.isDatabaseClosedError()) return false;
  final text = error.toString().toLowerCase();
  return text.contains('file is not a database') ||
      text.contains('database disk image is malformed') ||
      text.contains('database corruption') ||
      text.contains('sqlite_database_corrupt') ||
      text.contains('sqlite_corrupt');
}

bool isRecoverableSchemaError(DatabaseException error) {
  final text = error.toString().toLowerCase();
  return text.contains('duplicate column name') ||
      text.contains('no such index');
}
