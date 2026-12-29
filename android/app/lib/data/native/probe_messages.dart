library;

import 'package:diting_android/app/l10n/l10n.dart';

Map<String, Object?> probeArgsOf(Object? raw) =>
    raw is Map ? Map<String, Object?>.from(raw) : const {};

String? dnsProbeErrorText(String? code, Map<String, Object?> args) {
  if (code == null || code.isEmpty) return null;
  final l10n = currentL10n;
  String arg(String key) => '${args[key] ?? ''}';
  return switch (code) {
    'emptyDomain' => l10n.toolDnsErrEmptyDomain,
    'invalidServer' => l10n.toolDnsErrInvalidServer,
    'serverQueryFailed' => l10n.toolDnsErrServerQueryFailed(arg('server')),
    'noRecords' => l10n.toolDnsErrNoRecords(arg('server'), arg('type')),
    'tunnelInactive' => l10n.toolDnsErrTunnelInactive,
    'tunnelNoResult' => l10n.toolDnsErrTunnelNoResult,
    'invalidTunnelResult' => l10n.toolDnsErrInvalidTunnelResult,
    'resolverNotReady' => l10n.toolDnsErrResolverNotReady,
    'noAddressRecords' => l10n.toolDnsErrNoAddressRecords,
    'nxdomain' => l10n.toolDnsErrNxdomain,
    'servfail' => l10n.toolDnsErrServfail,
    'noResultWithReason' => l10n.toolDnsErrNoResult(arg('reason')),
    'engineError' => l10n.toolDnsErrEngine(arg('reason')),
    'systemResolveFailed' => l10n.toolDnsErrSystemResolveFailed,
    'systemNoRecords' => l10n.toolDnsErrSystemNoRecords,
    'invalidResponse' => l10n.toolDnsErrInvalidResponse,
    'truncatedResponse' => l10n.toolDnsErrTruncatedResponse,
    'rcodeFormerr' => l10n.toolDnsErrFormerr,
    'rcodeServfail' => l10n.toolDnsErrServfailServer,
    'rcodeNxdomain' => l10n.toolDnsErrNxdomainServer,
    'rcodeNotimp' => l10n.toolDnsErrNotimp,
    'rcodeRefused' => l10n.toolDnsErrRefused,
    'rcodeOther' => l10n.toolDnsErrRcode(arg('code')),
    _ => dataPlaneErrorText(code) ?? l10n.toolDnsErrUnknown,
  };
}

String? pingProbeMessageText(String? code, Map<String, Object?> args) {
  if (code == null || code.isEmpty) return null;
  final l10n = currentL10n;
  return switch (code) {
    'emptyTarget' => l10n.toolPingErrEmptyTarget,
    'resolveFailed' => l10n.toolPingErrResolveFailed,
    'noReply' => l10n.toolPingErrNoReply,
    'fallbackMeasured' => l10n.toolPingErrFallbackMeasured,
    'timeoutOrUnreachable' => l10n.toolPingErrTimeoutOrUnreachable,
    'timeout' => l10n.toolPingReplyTimeout,
    _ => l10n.toolPingErrUnknown,
  };
}

String? traceProbeMessageText(String? code, Map<String, Object?> args) {
  if (code == null || code.isEmpty) return null;
  final l10n = currentL10n;
  String arg(String key) => '${args[key] ?? ''}';
  return switch (code) {
    'emptyTarget' => l10n.toolTraceErrEmptyTarget,
    'resolveFailed' => l10n.toolTraceErrResolveFailed,
    'pingUnavailable' => l10n.toolTraceErrPingUnavailable,
    'ttlUnsupported' => l10n.toolTraceErrTtlUnsupported,
    'reached' => l10n.toolTraceMsgReached(arg('hops')),
    'unreachableAtHop' => l10n.toolTraceErrUnreachableAtHop(arg('hop')),
    'networkUnreachable' => l10n.toolTraceErrNetworkUnreachable,
    'maxHopsExceeded' => l10n.toolTraceErrMaxHops(arg('limit')),
    _ => l10n.toolTraceErrUnknown,
  };
}

String? dnsLatencyErrorText(String? code, Map<String, Object?> args) {
  if (code == null || code.isEmpty) return null;
  final l10n = currentL10n;
  return switch (code) {
    'noResponse' => l10n.dnsLatencyErrNoResponse,
    'invalidResponse' => l10n.dnsLatencyErrInvalidResponse,
    'timeout' => l10n.dnsLatencyErrTimeout,
    'resolveFailed' => l10n.dnsLatencyErrResolveFailed,
    'tlsFailed' => l10n.dnsLatencyErrTlsFailed,
    'httpError' => l10n.dnsLatencyErrHttp('${args['code'] ?? ''}'),
    'ioFailed' => l10n.dnsLatencyErrIoFailed,
    _ => l10n.dnsLatencyErrUnknown,
  };
}

String? dataPlaneErrorText(String? code) {
  if (code == null || code.isEmpty) return null;
  final l10n = currentL10n;
  return switch (code) {
    'dataPlaneUnavailable' => l10n.dataPlaneErrUnavailable,
    'dataPlaneMainThread' => l10n.dataPlaneErrMainThread,
    'dataPlaneInactive' => l10n.dataPlaneErrInactive,
    'dataPlaneNotBound' => l10n.dataPlaneErrNotBound,
    'dataPlaneTimeout' => l10n.dataPlaneErrTimeout,
    'dataPlaneBindNoBinder' => l10n.dataPlaneErrNoBinder,
    'dataPlaneBindDisconnected' => l10n.dataPlaneErrDisconnected,
    'dataPlaneBindDied' => l10n.dataPlaneErrDied,
    'dataPlaneBindNull' => l10n.dataPlaneErrNullBinding,
    'missingDnsConfig' => l10n.dataPlaneErrMissingDnsConfig,
    'serviceNotRunning' => l10n.dataPlaneErrServiceNotRunning,
    'notificationNotRefreshed' => l10n.dataPlaneErrNotificationNotRefreshed,
    'clearCacheUnsupported' => l10n.dataPlaneErrClearCacheUnsupported,
    'cacheNotCleared' => l10n.dataPlaneErrCacheNotCleared,
    'tunnelNotRunning' => l10n.dataPlaneErrTunnelNotRunning,
    'dataPlaneQueryFailed' => l10n.dataPlaneErrUnknown,
    _ => null,
  };
}
