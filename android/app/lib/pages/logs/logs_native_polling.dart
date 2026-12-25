library;

import 'dart:async';

import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/log_refresh_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

Timer? _logsPollTimer;
bool _logsPolling = false;
bool _speedPolling = false;

/// 原生日志页面可见期间：按快照请求续期日志定时刷新（以及仪表盘的实时速率轮询）。
///
/// 连续 4 秒没有快照请求即停止轮询，等价于迁移前 `LogPollingMixin` 的可见性行为。
void keepLogsNativePolling(
  ProviderContainer container, {
  bool includeSpeed = false,
}) {
  if (!_logsPolling) {
    container.read(logLiveRefreshProvider.notifier).attachPolling();
    _logsPolling = true;
  }
  if (includeSpeed && !_speedPolling) {
    container.read(speedSeriesProvider.notifier).attachPolling();
    _speedPolling = true;
  }
  _logsPollTimer?.cancel();
  _logsPollTimer = Timer(const Duration(seconds: 4), () {
    _logsPollTimer = null;
    if (_logsPolling) {
      container.read(logLiveRefreshProvider.notifier).detachPolling();
      _logsPolling = false;
    }
    if (_speedPolling) {
      container.read(speedSeriesProvider.notifier).detachPolling();
      _speedPolling = false;
    }
  });
}
