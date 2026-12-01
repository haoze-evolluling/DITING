library;

import 'dart:async';

import 'package:diting_android/ui/scroll_activity.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 关闭仪表盘实时轮询；仅测试与调试使用。
bool debugDisableDashboardLiveUpdates = false;

/// 带引用计数的轮询 Notifier。
///
/// 多个页面可同时 [attachPolling]，只有最后一个 [detachPolling] 才停止定时器；
/// 滚动期间推迟刷新，避免在滚动中触发重建。子类只需提供初始状态与一次刷新。
abstract class PollingNotifier<T> extends Notifier<T> {
  PollingNotifier({required this.pollInterval, this.pollOnAttach = false});

  final Duration pollInterval;

  /// 启动定时器时是否立即刷新一次。
  final bool pollOnAttach;

  Timer? _timer;
  int _attachments = 0;
  bool _inFlight = false;
  bool _queuedForIdle = false;

  /// 初始状态，仅在 [build] 时读取一次。
  T initialValue();

  /// 执行一次实际刷新；异常由实现自行处理。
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
