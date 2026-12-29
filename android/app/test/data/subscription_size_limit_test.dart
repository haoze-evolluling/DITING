import 'dart:async';
import 'dart:io';

import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/subscriptions/subscription_fetcher.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late HttpServer server;
  var bodySize = 0;
  var chunked = false;
  var oversizedMirror = false;
  Completer<void>? holdBody;

  setUp(() async {
    HttpOverrides.global = null;
    bodySize = 0;
    chunked = false;
    oversizedMirror = false;
    holdBody = null;
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    server.listen((request) async {
      await request.drain<void>();
      final response = request.response;
      try {
        if (oversizedMirror && request.uri.path.startsWith('/mirror/')) {
          response.contentLength = 2048;
          response.write('x' * 2048);
          await response.close();
          return;
        }
        if (holdBody != null) {
          response.contentLength = 4096;
          response.write('x');
          await response.flush();
          await holdBody!.future;
          await response.close();
          return;
        }
        final payload = 'a.test\n' * (bodySize ~/ 7) + 'b' * (bodySize % 7);
        if (chunked) {
          response.contentLength = -1;
          for (var offset = 0; offset < payload.length; offset += 32) {
            final end = offset + 32 > payload.length
                ? payload.length
                : offset + 32;
            response.write(payload.substring(offset, end));
            await response.flush();
          }
        } else {
          response.contentLength = payload.length;
          response.write(payload);
        }
        await response.close();
      } catch (_) {}
    });
  });

  tearDown(() async {
    holdBody?.complete();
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

  test('Content-Length 超过硬上限时立即失败且不等待响应体', () async {
    holdBody = Completer<void>();
    final result = await HttpSubscriptionFetcher(maxBodyBytes: 1024)
        .fetch(record())
        .timeout(const Duration(seconds: 2));
    expect(result.isFailure, isTrue);
    expect(result.error, isNotEmpty);
  });

  test('未知长度的响应流超过硬上限时中止下载并释放连接', () async {
    bodySize = 64 * 1024;
    chunked = true;
    final result = await HttpSubscriptionFetcher(maxBodyBytes: 1024)
        .fetch(record())
        .timeout(const Duration(seconds: 5));
    expect(result.isFailure, isTrue);
    expect(result.error, isNotEmpty);
  });

  test('镜像响应过大时仍回退原始订阅', () async {
    bodySize = 64;
    oversizedMirror = true;
    final result = await HttpSubscriptionFetcher(
      maxBodyBytes: 1024,
      globalMirrorTemplate: 'http://127.0.0.1:${server.port}/mirror/{url}',
    ).fetch(record());
    expect(result.isSuccess, isTrue);
    expect(result.usedMirror, isFalse);
    expect(result.content, contains('a.test'));
  });

  test('小响应只保留文本内容，不再同时保留原始字节', () async {
    bodySize = 70;
    final result = await HttpSubscriptionFetcher(maxBodyBytes: 4096)
        .fetch(record());
    expect(result.isSuccess, isTrue);
    expect(result.content, isNotNull);
    expect(result.bodyBytes, isNull);
  });

  test('超过 2MB 但未达硬上限的响应只保留字节并标记为需确认', () async {
    bodySize = maxSubscriptionBytes + 14;
    final result = await HttpSubscriptionFetcher().fetch(record());
    expect(result.isSuccess, isTrue);
    expect(result.content, isNull);
    expect(result.bodyBytes, isNotNull);
    expect(result.byteLength, greaterThan(maxSubscriptionBytes));
    expect(result.lineCount, greaterThan(0));
  });
}
