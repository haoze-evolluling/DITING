library;

import 'dart:async';

import 'package:diting_android/ui/scroll_activity.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

bool debugDisableDashboardLiveUpdates = false;

abstract class PollingNotifier<T> extends Notifier<T> {
  PollingNotifier({required this.pollInterval, this.pollOnAttach = false});

  final Duration pollInterval;

  final bool pollOnAttach;

  Timer? _timer;
  int _attachments = 0;
  bool _inFlight = false;
  bool _queuedForIdle = false;

  T initialValue();

  Future<void> poll();

  @override
  T build() {
    ref.onDispose(() {
      _timer?.cancel();
      _timer = null;
      _attachments = 0;
    });
    return initialValue();
  }

  void attachPolling() {
    _attachments++;
    if (debugDisableDashboardLiveUpdates || _timer != null) return;
    _timer = Timer.periodic(pollInterval, (_) => tick());
    if (pollOnAttach) unawaited(tick());
  }

  void detachPolling() {
    if (_attachments > 0) _attachments--;
    if (_attachments > 0) return;
    _timer?.cancel();
    _timer = null;
  }

  Future<void> tick() async {
    if (!ref.mounted) return;
    if (ScrollActivityGate.isScrolling) {
      if (!_queuedForIdle) {
        _queuedForIdle = true;
        ScrollActivityGate.whenIdle(() {
          _queuedForIdle = false;
          if (ref.mounted && _attachments > 0) unawaited(tick());
        });
      }
      return;
    }
    if (_inFlight) return;
    _inFlight = true;
    try {
      await poll();
    } finally {
      _inFlight = false;
    }
  }
}
