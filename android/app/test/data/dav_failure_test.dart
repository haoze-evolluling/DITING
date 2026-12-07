import 'dart:async';
import 'dart:io';

import 'package:diting_android/data/backup/dav_client.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late HttpServer server;
  late DavCredentials credentials;
  late List<HttpResponse> pendingResponses;
  const client = DavClient(timeout: Duration(milliseconds: 200));

  setUp(() async {
    HttpOverrides.global = null;
    pendingResponses = [];
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    credentials = DavCredentials(
      server: 'http://127.0.0.1:${server.port}',
      username: 'user',
      password: 'password',
      path: '/backup/',
    );
  });

  tearDown(() async {
    for (final response in pendingResponses) {
      await response.close().catchError((Object _) {});
    }
    await server.close(force: true);
  });

  void stall({bool sendHeaders = false, int status = 200}) {
    server.listen((request) async {
      await request.drain<void>();
      final response = request.response;
      pendingResponses.add(response);
      if (sendHeaders) {
        response.statusCode = status;
        response.contentLength = 2;
        response.write('x');
        await response.flush().catchError((Object _) {});
      }
    });
  }

  test('连接测试等待响应超时后返回失败结果', () async {
    stall();
    final result = await client.probe(credentials);
    expect(result.succeeded, isFalse);
    expect(result.error, isNotEmpty);
  });

  test('上传等待响应超时后返回失败结果', () async {
    stall();
    final result = await client.putText(
      credentials,
      name: 'backup.json',
      content: '{}',
    );
    expect(result.succeeded, isFalse);
    expect(result.error, isNotEmpty);
  });

  test('连接测试响应体中断后在超时内返回失败结果', () async {
    stall(sendHeaders: true, status: 207);
    final result = await client
        .probe(credentials)
        .timeout(const Duration(seconds: 2));
    expect(result.succeeded, isFalse);
  });

  test('上传响应体中断后在超时内返回失败结果', () async {
    stall(sendHeaders: true);
    final result = await client
        .putText(credentials, name: 'backup.json', content: '{}')
        .timeout(const Duration(seconds: 2));
    expect(result.succeeded, isFalse);
  });

  test('下载不存在文件时读取错误响应体也有超时限制', () async {
    stall(sendHeaders: true, status: 404);
    await expectLater(
      client.getText(credentials, name: 'missing.json'),
      throwsA(isA<TimeoutException>()),
    ).timeout(const Duration(seconds: 2));
  });

  test('不支持的服务器协议返回可展示的失败结果', () async {
    const invalid = DavCredentials(
      server: 'ftp://localhost',
      username: 'user',
      password: 'password',
      path: '/backup/',
    );
    expect((await client.probe(invalid)).succeeded, isFalse);
    expect(
      (await client.putText(
        invalid,
        name: 'backup.json',
        content: '{}',
      )).succeeded,
      isFalse,
    );
  });
}
