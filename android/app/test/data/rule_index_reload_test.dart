import 'package:diting_android/data/db/rule_dataset_providers.dart';
import 'package:diting_android/data/db/rule_index_bridge.dart';
import 'package:diting_android/data/server/server_client.dart';
import 'package:diting_android/data/vpn/vpn_bridge.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('服务器数据集刷新后只通知服务器内核重载', (tester) async {
    final calls = <String>[];
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

    void mock(String channel, String prefix) {
      messenger.setMockMethodCallHandler(MethodChannel(channel), (call) async {
        calls.add('$prefix:${call.method}');
        return true;
      });
    }

    mock(serverChannelName, 'server');
    for (final name in dataPlaneChannelNames) {
      mock(name, 'vpn');
    }
    messenger.setMockMethodCallHandler(
      const MethodChannel(ruleIndexChannelName),
      (call) async => null,
    );
    addTearDown(() {
      messenger.setMockMethodCallHandler(
        const MethodChannel(serverChannelName),
        null,
      );
      for (final name in dataPlaneChannelNames) {
        messenger.setMockMethodCallHandler(MethodChannel(name), null);
      }
      messenger.setMockMethodCallHandler(
        const MethodChannel(ruleIndexChannelName),
        null,
      );
    });

    scheduleRuleIndexRefresh(RuleIndexDataset.server);
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pump();
    await tester.pump();

    expect(calls, contains('server:reload_rules'));
    expect(calls.where((call) => call.startsWith('vpn:')), isEmpty);
  });
}
