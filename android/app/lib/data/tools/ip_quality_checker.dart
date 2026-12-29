library;

import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:diting_android/data/errors/error_presenter.dart';

import 'package:diting_android/data/rust/rust_ip_quality_core.dart';
import 'package:diting_android/data/http/request_user_agent.dart';
import 'package:diting_android/app/l10n/l10n.dart';

class IpSourceResult {
  const IpSourceResult({
    required this.name,
    required this.status,
    this.ipType,
    this.latencyMs,
    this.detail,
    this.organization,
    this.asn,
  });

  final String name;

  final String status;

  final String? ipType;
  final int? latencyMs;

  final String? detail;

  final String? organization;

  final String? asn;

  bool get isHit => status == 'hit';
}

class IpQualityReport {
  const IpQualityReport({
    required this.ip,
    required this.ipType,
    required this.level,
    required this.organization,
    required this.asn,
    required this.sources,
  });

  final String ip;
  final String ipType;

  final String level;
  final String organization;
  final String asn;
  final List<IpSourceResult> sources;

  int get hitCount => sources.where((s) => s.isHit).length;
}

class IpQualityFailure {
  const IpQualityFailure(this.message);

  final String message;
}

sealed class IpQualityOutcome {
  const IpQualityOutcome();
}

class IpQualitySuccess extends IpQualityOutcome {
  const IpQualitySuccess(this.report);

  final IpQualityReport report;
}

class IpQualityError extends IpQualityOutcome {
  const IpQualityError(this.failure);

  final IpQualityFailure failure;
}

class IpQualityChecker {
  const IpQualityChecker({
    this.timeout = const Duration(seconds: 6),
    this.probeUrls = const [
      'https://api64.ipify.org?format=json',
      'https://api.ip.sb/ip',
      'https://ifconfig.me/ip',
    ],
    this.ipApiUrl = 'http://ip-api.com/json',
    this.ipWhoIsUrl = 'https://ipwho.is',
    this.ipInfoUrl = 'https://ipinfo.io',
    this.userAgent = appFallbackUserAgent,
  });

  final Duration timeout;

  final String userAgent;

  final List<String> probeUrls;

  final String ipApiUrl;
  final String ipWhoIsUrl;
  final String ipInfoUrl;

  Future<IpQualityOutcome> detect() async {
    final client = HttpClient()..connectionTimeout = timeout;
    try {
      final probe = await _myIp(client);
      if (probe == null) {
        return IpQualityError(IpQualityFailure(currentL10n.ipQualityNoExitIp));
      }
      final sources = await _querySources(client, probe);
      if (sources.every((source) => !source.isHit)) {
        return IpQualityError(
          IpQualityFailure(currentL10n.ipQualityNoSourceResult),
        );
      }
      return IpQualitySuccess(_summarize(probe, sources));
    } finally {
      client.close(force: true);
    }
  }

  Future<String?> _myIp(HttpClient client) async {
    for (final url in probeUrls) {
      final ip = await _fetchIp(client, url);
      if (ip != null) return ip;
    }
    return null;
  }

  Future<({int status, String body})> _fetch(
    HttpClient client,
    String url,
  ) async {
    final request = await client.getUrl(Uri.parse(url)).timeout(timeout);
    request.headers.set(HttpHeaders.userAgentHeader, userAgent);
    final response = await request.close().timeout(timeout);
    final body = await response.transform(utf8.decoder).join().timeout(timeout);
    return (status: response.statusCode, body: body);
  }

  Future<String?> _fetchIp(HttpClient client, String url) async {
    try {
      final response = await _fetch(client, url);
      if (response.status != 200) return null;
      return RustIpQualityCore.instance.parseProbe(response.body);
    } on StateError {
      rethrow;
    } on Object {
      return null;
    }
  }

  Future<List<IpSourceResult>> _querySources(
    HttpClient client,
    String ip,
  ) async {
    final probes = <Future<IpSourceResult>>[
      _ipApi(client, ip),
      _ipWhoIs(client, ip),
      _ipInfo(client, ip),
    ];
    return Future.wait(probes);
  }

  Future<IpSourceResult> _ipApi(HttpClient client, String ip) => _get(
    client,
    'ipApi',
    'ip-api.com',
    '$ipApiUrl/$ip?fields=status,message,as,isp,org',
  );

  Future<IpSourceResult> _ipWhoIs(HttpClient client, String ip) =>
      _get(client, 'ipWhoIs', 'ipwho.is', '$ipWhoIsUrl/$ip');

  Future<IpSourceResult> _ipInfo(HttpClient client, String ip) =>
      _get(client, 'ipInfo', 'ipinfo.io', '$ipInfoUrl/$ip/json');

  Future<IpSourceResult> _get(
    HttpClient client,
    String source,
    String name,
    String url,
  ) async {
    final watch = Stopwatch()..start();
    try {
      final response = await _fetch(client, url);
      watch.stop();
      final row = RustIpQualityCore.instance.sourceResult(
        source: source,
        status: response.status,
        body: response.body,
      );
      return IpSourceResult(
        name: name,
        status: row['status'] as String? ?? 'failed',
        ipType: row['ipType'] as String?,
        latencyMs: watch.elapsedMilliseconds,
        detail: row['detail'] as String?,
        organization: row['organization'] as String?,
        asn: row['asn'] as String?,
      );
    } on TimeoutException {
      return IpSourceResult(name: name, status: 'timeout');
    } on SocketException {
      return IpSourceResult(
        name: name,
        status: 'timeout',
        detail: 'connectFailed',
      );
    } on FormatException {
      return IpSourceResult(
        name: name,
        status: 'failed',
        detail: 'invalidJson',
      );
    } on StateError {
      rethrow;
    } on Object catch (error) {
      return IpSourceResult(
        name: name,
        status: 'failed',
        detail: presentAppError(error, domain: 'NW', source: 'ip_quality'),
      );
    }
  }

  static IpQualityReport _summarize(String ip, List<IpSourceResult> sources) {
    final summary = RustIpQualityCore.instance.summarize(ip, [
      for (final source in sources)
        {
          'status': source.status,
          'ipType': source.ipType,
          'organization': source.organization,
          'asn': source.asn,
        },
    ]);
    return IpQualityReport(
      ip: ip,
      ipType: summary['ipType'] as String? ?? 'business',
      level: summary['level'] as String? ?? 'normal',
      organization: summary['organization'] as String? ?? '',
      asn: summary['asn'] as String? ?? '',
      sources: sources,
    );
  }
}
