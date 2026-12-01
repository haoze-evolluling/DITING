library;

import 'dart:async';

import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/polling_notifier.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const logLiveRefreshInterval = Duration(seconds: 10);

final logLiveRefreshProvider = NotifierProvider<LogLiveRefreshNotifier, int>(
  LogLiveRefreshNotifier.new,
);

class LogLiveRefreshNotifier extends PollingNotifier<int> {
  LogLiveRefreshNotifier() : super(pollInterval: logLiveRefreshInterval);

  @override
  int initialValue() => 0;

  @override
  Future<void> poll() {
    ref.read(dnsLogRevisionProvider.notifier).bump();
    return Future<void>.value();
  }
}
