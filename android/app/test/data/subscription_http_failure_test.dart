import 'dart:async';
import 'dart:io';

import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/subscriptions/subscription_fetcher.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late HttpServer server;
  late List<HttpResponse> pendingResponses;
  late List<String> requests;
  var status = 500;
  var directFailure = true;
  var malformed = false;
  var stallErrors = true;

  setUp(() async {
    HttpOverrides.global = null;
    pendingResponses = [];
    requests = [];
    status = 500;
    directFailure = true;
    malformed = false;
    stallErrors = true;
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    server.listen((request) async {
      await request.drain<void>();
      requests.add(request.uri.path);
      final response = request.response;
      if (directFailure || request.uri.path.startsWith('/mirror/')) {
        if (malformed) {
          final socket = await response.detachSocket(writeHeaders: false);
          socket.write('invalid HTTP response\r\n\r\n');
          await socket.flush();
          await socket.close();
          return;
        }
        response.statusCode = status;
        if (!stallErrors) {
          response.write('upstream unavailable');
          await response.close();
          return;
        }
        pendingResponses.add(response);
        response.contentLength = 2;
        response.write('x');
        await response.flush().catchError((Object _) {});
        return;
      }
      response.write('example.com\n');
      await response.close();
    });
  });

  tearDown(() async {
    for (final response in pendingResponses) {
      await response.close().catchError((Object _) {});
    }
    await server.close(force: true);
  });

  SubscriptionRecord record({String? mirror, bool fallback = true}) =>
      SubscriptionRecord(
        id: 1,
        url: 'http://127.0.0.1:${server.port}/rules.txt',
        name: 'test',
        sourceType: SubscriptionSourceType.remote,
        enabled: true,
        ruleCount: 0,
        lastUpdated: 0,
        addedAt: 0,
        importState: SubscriptionImportState.ready,
        lastAttemptAt: 0,
        consecutiveFailureCount: 0,
        mirrorTemplate: mirror,
        mirrorFallback: fallback,
      );

  HttpSubscriptionFetcher fetcher({bool mirror = false}) =>
      HttpSubscriptionFetcher(
        readTimeout: const Duration(milliseconds: 200),
        globalMirrorTemplate: mirror
            ? 'http://127.0.0.1:${server.port}/mirror/{url}'
            : null,
      );

  for (final code in [412, 500]) {
    test('HTTP $code 响应体挂起时按读取超时结束', () async {
      status = code;
      final result = await fetcher()
          .fetch(record())
          .timeout(const Duration(seconds: 2));
      expect(result.isFailure, isTrue);
    });
  }

  test('镜像错误响应体挂起时仍能回退原始订阅', () async {
    directFailure = false;
    final result = await fetcher(mirror: true)
        .fetch(record())
        .timeout(const Duration(seconds: 2));
    expect(result.isSuccess, isTrue);
    expect(result.usedMirror, isFalse);
    expect(requests.last, '/rules.txt');
  });

  test('镜像返回畸形 HTTP 响应时仍能回退原始订阅', () async {
    directFailure = false;
    malformed = true;
    final result = await fetcher(mirror: true).fetch(record());
    expect(result.isSuccess, isTrue);
    expect(requests.last, '/rules.txt');
  });

  test('镜像正常返回 HTTP 错误状态时仍能回退原始订阅', () async {
    directFailure = false;
    stallErrors = false;
    final result = await fetcher(mirror: true).fetch(record());
    expect(result.isSuccess, isTrue);
    expect(result.usedMirror, isFalse);
    expect(requests.last, '/rules.txt');
  });

  test('原始订阅返回畸形 HTTP 响应时报告失败', () async {
    malformed = true;
    final result = await fetcher().fetch(record());
    expect(result.isFailure, isTrue);
    expect(result.error, isNotEmpty);
  });

  test('自有镜像关闭回退时 HTTP 错误不会触发直连', () async {
    directFailure = false;
    stallErrors = false;
    final result = await fetcher().fetch(
      record(
        mirror: 'http://127.0.0.1:${server.port}/mirror/{url}',
        fallback: false,
      ),
    );
    expect(result.isFailure, isTrue);
    expect(requests, hasLength(1));
    expect(requests.single, startsWith('/mirror/'));
  });

  test('打开请求挂起时按连接超时结束并关闭客户端', () async {
    final client = _StalledClient();
    final result = await HttpSubscriptionFetcher(
      clientFactory: () => client,
      connectTimeout: const Duration(milliseconds: 200),
    ).fetch(record()).timeout(const Duration(seconds: 2));
    expect(result.isFailure, isTrue);
    expect(client.closed, isTrue);
  });
}

class _StalledClient implements HttpClient {
  bool closed = false;

  @override
  set connectionTimeout(Duration? value) {}

  @override
  Future<HttpClientRequest> getUrl(Uri uri) =>
      Completer<HttpClientRequest>().future;

  @override
  void close({bool force = false}) => closed = true;

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}
