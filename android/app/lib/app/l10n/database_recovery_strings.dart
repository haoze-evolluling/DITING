import 'package:diting_android/app/l10n/l10n.dart';

/// 恢复状态提示独立维护，避免为少量消息扩展超长的生成文件。
extension DatabaseRecoveryStrings on AppL10n {
  String databaseRecoveryNotice({required bool rebuilt}) {
    final chinese = localeName.startsWith('zh');
    if (rebuilt) {
      return chinese
          ? '检测到数据库损坏，已保留原文件并重建部分数据库。缺失内容可从备份恢复，订阅可重新添加'
          : 'Database corruption was detected. Original files were preserved and some databases were rebuilt. Restore missing data from a backup or add subscriptions again';
    }
    return chinese
        ? '检测到数据库损坏，已从有效备份恢复并保留原文件。请检查恢复后的数据'
        : 'Database corruption was detected. Data was restored from a valid backup and original files were preserved. Please check the restored data';
  }
}
