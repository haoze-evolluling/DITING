import 'package:diting_android/app/l10n/database_recovery_strings.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('有效备份恢复不再错误提示重新添加订阅', () {
    final zh = lookupAppL10n(const Locale('zh'));
    final en = lookupAppL10n(const Locale('en'));
    expect(zh.databaseRecoveryNotice(rebuilt: false), contains('有效备份恢复'));
    expect(zh.databaseRecoveryNotice(rebuilt: false), isNot(contains('重新添加')));
    expect(en.databaseRecoveryNotice(rebuilt: false), contains('valid backup'));
    expect(en.databaseRecoveryNotice(rebuilt: false), isNot(contains('again')));
  });

  test('无有效备份重建明确说明如何恢复缺失内容', () {
    final zh = lookupAppL10n(const Locale('zh'));
    final en = lookupAppL10n(const Locale('en'));
    expect(zh.databaseRecoveryNotice(rebuilt: true), contains('缺失内容'));
    expect(en.databaseRecoveryNotice(rebuilt: true), contains('missing data'));
  });
}
