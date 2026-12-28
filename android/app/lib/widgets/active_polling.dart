// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/ui.dart';
import 'package:flutter/widgets.dart';

typedef PollGuard = bool Function();

// The overlay turns tickers off on a page an opaque route covers once that
// route has finished moving in.
bool isPageActiveOf(BuildContext context) =>
    PageActivityScope.isActiveOf(context) &&
    TickerMode.valuesOf(context).enabled;

mixin ActivePollingMixin<T extends StatefulWidget>
    on State<T>, WidgetsBindingObserver {
  Timer? _pollTimer;
  bool _isForeground = false;
  bool _isPageActive = true;
  bool _isPolling = false;
  int _pollGeneration = 0;

  Duration get pollInterval;

  bool get pollOnStart => true;

  Future<void> poll(PollGuard isCurrent);

  bool get canPoll => mounted && _isForeground && _isPageActive;

  bool get isPageActive => _isPageActive;

  /// Runs after the frame that shows the page again.
  @protected
  void didActivatePage() {}

  /// Runs as polling begins: when the page is first shown, each time it is
  /// shown again, and on [restartPolling].
  @protected
  void didStartPolling() {}

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final lifecycleState = WidgetsBinding.instance.lifecycleState;
    _isForeground =
        lifecycleState == null || lifecycleState == AppLifecycleState.resumed;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        _syncPolling();
      }
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final isPageActive = isPageActiveOf(context);
    if (_isPageActive == isPageActive) {
      return;
    }
    _isPageActive = isPageActive;
    if (!isPageActive) {
      stopPolling();
      return;
    }
    // A poll starts synchronously, so one that finishes at once would change
    // state the tree is still building from.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) {
        return;
      }
      if (_isPageActive) {
        didActivatePage();
      }
      _syncPolling();
    });
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    super.didChangeAppLifecycleState(state);
    final isForeground = state == AppLifecycleState.resumed;
    if (_isForeground == isForeground) {
      return;
    }
    _isForeground = isForeground;
    _syncPolling();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _isForeground = false;
    stopPolling();
    super.dispose();
  }

  void startPolling() {
    if (!canPoll || _isPolling) {
      return;
    }
    _isPolling = true;
    final generation = ++_pollGeneration;
    didStartPolling();
    if (pollOnStart) {
      unawaited(_runPoll(generation));
      return;
    }
    _schedulePoll(generation);
  }

  void stopPolling() {
    _isPolling = false;
    _pollGeneration++;
    _pollTimer?.cancel();
    _pollTimer = null;
  }

  void restartPolling() {
    stopPolling();
    _syncPolling();
  }

  void _syncPolling() {
    if (canPoll) {
      startPolling();
    } else {
      stopPolling();
    }
  }

  bool _isCurrentPoll(int generation) =>
      canPoll && _isPolling && generation == _pollGeneration;

  @protected
  void reschedulePoll() {
    if (_pollTimer == null) return;
    _pollTimer!.cancel();
    _schedulePoll(_pollGeneration);
  }

  void _schedulePoll(int generation) {
    _pollTimer = Timer(pollInterval, () {
      _pollTimer = null;
      if (_isCurrentPoll(generation)) {
        unawaited(_runPoll(generation));
      }
    });
  }

  Future<void> _runPoll(int generation) async {
    try {
      await poll(() => _isCurrentPoll(generation));
    } catch (error) {
      debugPrint('$runtimeType poll error: $error');
    } finally {
      if (_isCurrentPoll(generation)) {
        _schedulePoll(generation);
      }
    }
  }
}

typedef TickWidgetBuilder = Widget Function(BuildContext context, int tick);

class TickBuilder extends StatefulWidget {
  final Duration duration;
  final TickWidgetBuilder builder;

  const TickBuilder({super.key, required this.duration, required this.builder})
    : assert(duration > Duration.zero);

  @override
  State<TickBuilder> createState() => _TickBuilderState();
}

class _TickBuilderState extends State<TickBuilder>
    with WidgetsBindingObserver, ActivePollingMixin<TickBuilder> {
  int _tick = 0;

  @override
  Duration get pollInterval => widget.duration;

  @override
  bool get pollOnStart => false;

  @override
  Future<void> poll(PollGuard isCurrent) async {
    setState(() {
      _tick++;
    });
  }

  // Resuming restarts the interval, so a desktop window that loses focus more
  // often than that would otherwise never tick.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final couldPoll = canPoll;
    super.didChangeAppLifecycleState(state);
    if (!couldPoll && canPoll) {
      setState(() {
        _tick++;
      });
    }
  }

  @override
  void didUpdateWidget(covariant TickBuilder oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.duration != widget.duration) {
      restartPolling();
    }
  }

  @override
  Widget build(BuildContext context) {
    return widget.builder(context, _tick);
  }
}
