import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(legacyPrefsChannel, null);
  });

  test('reload replaces the snapshot with native SharedPreferences', () async {
    var hidden = <String>['provider_management'];
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(legacyPrefsChannel, (call) async {
          if (call.method != 'readAllAll') return null;
          return <Object?, Object?>{
            'dns_vpn_prefs': <Object?, Object?>{
              'hidden_features_set': hidden,
              'hidden_features_set_simple': <String>['logs'],
            },
          };
        });

    final store = await loadLegacyPrefsStore();
    expect(store, isA<MethodChannelLegacyPrefsStore>());
    expect(store.read('dns_vpn_prefs', 'hidden_features_set'), [
      'provider_management',
    ]);

    hidden = <String>['provider_management', 'flow_view'];
    await store.reload();
    expect(store.read('dns_vpn_prefs', 'hidden_features_set'), [
      'provider_management',
      'flow_view',
    ]);
    expect(store.read('dns_vpn_prefs', 'hidden_features_set_simple'), ['logs']);
  });

  test('reload keeps snapshot when channel is unavailable', () async {
    final store = MethodChannelLegacyPrefsStore(<String, Map<String, Object?>>{
      'dns_vpn_prefs': {'hidden_features_set': <String>['logs']},
    });
    await store.reload();
    expect(store.read('dns_vpn_prefs', 'hidden_features_set'), ['logs']);
  });
}
