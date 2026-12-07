import 'dart:convert';
import 'dart:io';

import 'package:diting_android/data/update/app_update_checker.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late HttpServer server;
  late String base;
  late List<HttpResponse> pendingResponses;
  late List<String> requests;
  var stallBody = false;
  var stallDirect = false;
  var truncateBody = false;

  setUp(() async {
    HttpOverrides.global = null;
    pendingResponses = [];
    requests = [];
    stallBody = false;
    stallDirect = false;
    truncateBody = false;
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    base = 'http://127.0.0.1:${server.port}';
    server.listen((request) async {
      await request.drain<void>();
      requests.add(request.uri.path);
      final response = request.response;
      if (truncateBody) {
        response.contentLength = 100;
        response.write('{');
        await response.close().catchError((Object _) {});
        return;
      }
      if (stallDirect || request.uri.path.startsWith('/mirror/')) {
        pendingResponses.add(response);
        if (stallBody) {
          response.contentLength = 2;
          response.write('{');
          await response.flush().catchError((Object _) {});
        }
        return;
      }
      response.write(
        jsonEncode({
          'tag_name': 'v2.8.5',
          'assets': [
            {
              'name': 'DITING-arm64-v8a.apk',
              'browser_download_url': '$base/app.apk',
            },
          ],
        }),
      );
      await response.close();
    });
  });

  tearDown(() async {
    for (final response in pendingResponses) {
      await response.close().catchError((Object _) {});
    }
    await server.close(force: true);
  });

  AppUpdateChecker checker({bool mirror = false}) => AppUpdateChecker(
    releaseUrl: '$base/releases/latest',
    timeout: const Duration(milliseconds: 200),
    mirrorTemplate: mirror ? '$base/mirror/{url}' : null,
  );

  test('版本检查响应超时后返回失败结果', () async {
    stallDirect = true;
    final result = await checker().check('2.8.4');
    expect(result.failed, isTrue);
    expect(result.error, isNotEmpty);
  });

  test('版本检查响应体超时后返回失败结果', () async {
    stallDirect = true;
    stallBody = true;
    final result = await checker().check('2.8.4');
    expect(result.failed, isTrue);
  });

  test('镜像等待响应超时后仍能回退原始地址', () async {
    final result = await checker(mirror: true).check('2.8.4');
    expect(result.hasUpdate, isTrue);
    expect(result.info?.version, '2.8.5');
    expect(requests, hasLength(2));
    expect(requests.last, '/releases/latest');
  });

  test('镜像响应体超时后仍能回退原始地址', () async {
    stallBody = true;
    final result = await checker(mirror: true).check('2.8.4');
    expect(result.hasUpdate, isTrue);
    expect(requests.last, '/releases/latest');
  });

  test('版本检查超时后页面忙碌状态复位', () async {
    stallDirect = true;
    final container = ProviderContainer(
      overrides: [appUpdateCheckerProvider.overrideWithValue(checker())],
    );
    addTearDown(container.dispose);
    await container.read(updateProvider.notifier).check();
    final state = container.read(updateProvider);
    expect(state.stage, UpdateStage.idle);
    expect(state.error, isNotEmpty);
  });

  test('服务器提前关闭响应体后返回失败结果', () async {
    truncateBody = true;
    final result = await checker().check('2.8.4');
    expect(result.failed, isTrue);
    expect(result.error, isNotEmpty);
  });
}
