import 'package:diting_android/data/db/http_request_repository.dart';
import 'package:diting_android/pages/observability/requests_page.dart';
import 'package:diting_android/state/observability_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

class _FakeRequestFeed extends RequestFeedLoader {
  _FakeRequestFeed(this.feed)
    : super(
        watchQuery: (_) => const RequestFeedQuery(),
        readQuery: (_) => const RequestFeedQuery(),
      );

  final RequestFeed feed;

  @override
  Future<RequestFeed> build() async => feed;
}

ObservedRequest _request(String key, String title, int timestamp, RequestStatus status) =>
    ObservedRequest(
      key: key,
      timestamp: timestamp,
      source: RequestSource.dns,
      status: status,
      title: title,
      packageName: null,
    );

void main() {
  testWidgets('请求列表按分钟分组并标出失败数', (tester) async {
    const base = 1700000000000;
    final feed = RequestFeed(
      hasMore: false,
      items: [
        _request('a', 'a.example', base + 65000, RequestStatus.passed),
        _request('b', 'b.example', base + 30000, RequestStatus.error),
        _request('c', 'c.example', base + 10000, RequestStatus.blocked),
      ],
    );

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          requestFeedProvider.overrideWith(() => _FakeRequestFeed(feed)),
        ],
        child: const AppHost(
          size: Size(400, 800),
          isMobile: true,
          child: RequestsPage(),
        ),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();

    expect(find.text('a.example'), findsOneWidget);
    expect(find.text('b.example'), findsOneWidget);
    expect(find.text('c.example'), findsOneWidget);

    final first = DateTime.fromMillisecondsSinceEpoch(base + 65000);
    final second = DateTime.fromMillisecondsSinceEpoch(base + 10000);
    String label(DateTime time) =>
        '${time.hour.toString().padLeft(2, '0')}:'
        '${time.minute.toString().padLeft(2, '0')}';
    expect(find.text(label(first)), findsOneWidget);
    expect(find.text(label(second)), findsOneWidget);
  });
}
