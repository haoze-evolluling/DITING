import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/rust/rust_netprofile_core.dart';
import 'package:diting_android/pages/network/profiles/net_profile_page.dart';
import 'package:diting_android/state/net_profile_providers.dart';
import 'package:flutter/widgets.dart' show Locale;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('内核不可用时返回稳定错误码而不是中文文案', () async {
    final container = ProviderContainer(
      overrides: [
        networkContextProvider.overrideWith(
          (ref) async => const {'type': 'wifi'},
        ),
        networkProfilesProvider.overrideWith((ref) async => const []),
        netprofileCoreProvider.overrideWithValue(_ThrowingNetprofileCore()),
      ],
    );
    addTearDown(container.dispose);

    final answer = await container.read(
      networkProfileResolutionProvider.future,
    );
    expect(answer['matched'], isFalse);
    expect(answer['reason'], 'coreUnavailable');
  });

  test('内核不可用错误码按当前语言展示', () {
    final zh = lookupAppL10n(const Locale('zh'));
    final en = lookupAppL10n(const Locale('en'));
    expect(
      netProfileReasonText(zh, const {'reason': 'coreUnavailable'}),
      '网络档案内核不可用',
    );
    expect(
      netProfileReasonText(en, const {'reason': 'coreUnavailable'}),
      'Network profile engine unavailable',
    );
    expect(
      netProfileReasonText(en, const {'reason': 'matched by rule'}),
      'matched by rule',
    );
  });
}

class _ThrowingNetprofileCore implements RustNetprofileCore {
  @override
  String get libraryPath => 'test';

  @override
  Map<String, Object?> resolve({
    required Map<String, Object?> networkCtx,
    required List<Map<String, Object?>> profiles,
    String fallbackId = '',
  }) => throw StateError('netprofile core unavailable');

  @override
  Map<String, Object?> call(Map<String, Object?> request) =>
      throw StateError('netprofile core unavailable');
}
