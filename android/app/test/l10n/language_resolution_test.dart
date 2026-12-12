import 'package:diting_android/app/l10n/l10n.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('supportedLocales 顺序', () {
    test('中文是兜底语言', () {
      expect(AppL10n.supportedLocales.first, const Locale('zh'));
      expect(AppL10n.supportedLocales, const [Locale('zh'), Locale('en')]);
    });

    test('系统语言解析：中文/英文按语言匹配，其余落到中文', () {
      Locale resolve(List<Locale> preferred) =>
          basicLocaleListResolution(preferred, AppL10n.supportedLocales);

      expect(resolve(const [Locale('zh', 'CN')]), const Locale('zh'));
      expect(resolve(const [Locale('zh', 'TW')]), const Locale('zh'));
      expect(
        resolve(const [
          Locale.fromSubtags(languageCode: 'zh', scriptCode: 'Hant'),
        ]),
        const Locale('zh'),
      );
      expect(resolve(const [Locale('en', 'US')]), const Locale('en'));
      expect(resolve(const [Locale('ja', 'JP')]), const Locale('zh'));
      expect(resolve(const [Locale('fr')]), const Locale('zh'));
      expect(resolve(const [Locale('und')]), const Locale('zh'));
      expect(resolve(const []), const Locale('zh'));
      expect(
        resolve(const [Locale('ja', 'JP'), Locale('en', 'US')]),
        const Locale('en'),
      );
    });
  });
}
