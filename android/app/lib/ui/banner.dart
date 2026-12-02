// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:async';
import 'dart:collection';
import 'dart:math' as math;

import 'package:collection/collection.dart';
import 'package:diting_android/ui/color.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/liquid_glass.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/physics.dart';
import 'package:material_ui/material_ui.dart';

part 'banner_view.dart';

// iOS 27's notification banner as the simulator showed it in the foreground.
const _actionMinDuration = Duration(seconds: 6);
const _queuedHold = Duration(milliseconds: 3150);
const _maxBuffered = 8;
const _stackedMaxVisible = 3;
const _bannerGap = 8.0;
const _bannerInset = 8.0;
const _bannerMaxWidth = 556.0;
const _bannerMinHeight = 52.0;
const _dropSpring = SpringDescription(mass: 1, stiffness: 256, damping: 27.2);
const _exitDuration = Duration(milliseconds: 170);
const _dismissVelocity = 700.0;
const _dismissFraction = 0.5;
const _pullExtent = 40.0;
const _pullCoefficient = 0.55;

enum BannerLevel {
  info,
  success,
  warning,
  error;

  Duration get duration => switch (this) {
    info || success => const Duration(seconds: 3),
    warning => const Duration(seconds: 5),
    error => const Duration(seconds: 6),
  };

  /// The banner's fill, or null for the plain surface or glass.
  Color? fillOf(ColorScheme colorScheme) => switch (this) {
    info => null,
    success => colorScheme.successContainer,
    warning => colorScheme.warningContainer,
    error => colorScheme.errorContainer,
  };

  Color contentOf(ColorScheme colorScheme) => switch (this) {
    info => colorScheme.onSurface,
    success => colorScheme.onSuccessContainer,
    warning => colorScheme.onWarningContainer,
    error => colorScheme.onErrorContainer,
  };
}

@immutable
class _BannerMessage {
  const _BannerMessage({
    required this.id,
    required this.text,
    required this.level,
    required this.onTap,
    this.durationOverride,
  });

  final int id;
  final String text;
  final BannerLevel level;
  final VoidCallback? onTap;
  final Duration? durationOverride;

  Duration get duration {
    final override = durationOverride;
    if (override != null) {
      return override;
    }
    final duration = level.duration;
    if (onTap == null || duration >= _actionMinDuration) {
      return duration;
    }
    return _actionMinDuration;
  }

  bool repeats(_BannerMessage other) =>
      text == other.text && level == other.level;
}

/// Shows banners over [child]: one at a time when not [stacked], as iOS
/// does, else a column of up to [_stackedMaxVisible]. Once every slot is
/// taken, the oldest banner leaves when it has shown for [_queuedHold] and
/// the next drops in.
class BannerHost extends StatefulWidget {
  const BannerHost({
    super.key,
    required this.stacked,
    required this.topInset,
    required this.child,
  });

  final bool stacked;

  /// What the app keeps clear below the safe area at the top, such as a
  /// window's own header and the page's app bar.
  final double topInset;

  final Widget child;

  static BannerHostState? maybeOf(BuildContext context) =>
      context.findAncestorStateOfType<BannerHostState>();

  @override
  State<BannerHost> createState() => BannerHostState();
}

class BannerHostState extends State<BannerHost> {
  final _entriesNotifier = ValueNotifier<List<_BannerEntry>>([]);
  final _buffer = Queue<_BannerMessage>();
  final _hideTimers = <int, Timer>{};
  final _holdTimers = <int, Timer>{};
  final _held = <int>{};
  var _nextId = 0;
  int? _draggingId;

  @override
  void dispose() {
    _cancelTimers();
    _buffer.clear();
    _entriesNotifier.dispose();
    super.dispose();
  }

  List<_BannerEntry> get _entries => _entriesNotifier.value;

  Iterable<_BannerEntry> get _visibleEntries =>
      _entries.where((entry) => entry.visible);

  /// A banner with [onTap] runs it when tapped, as an iOS notification
  /// opens what it tells of.
  void show(
    String text, {
    BannerLevel level = BannerLevel.info,
    VoidCallback? onTap,
    Duration? duration,
  }) {
    if (text.isEmpty) {
      return;
    }
    final message = _BannerMessage(
      id: _nextId++,
      text: text,
      level: level,
      onTap: onTap,
      durationOverride: duration,
    );
    if (_merge(message)) {
      return;
    }
    _buffer.add(message);
    _trimBuffer();
    _processQueue();
  }

  bool _merge(_BannerMessage message) {
    final entries = _entries;
    final index = entries.indexWhere(
      (entry) => entry.visible && entry.message.repeats(message),
    );
    if (index != -1) {
      final shown = entries[index];
      final merged = _BannerMessage(
        id: shown.id,
        text: message.text,
        level: message.level,
        onTap: message.onTap,
        durationOverride: message.durationOverride,
      );
      _entriesNotifier.value = List<_BannerEntry>.from(entries)
        ..[index] = _BannerEntry(message: merged, visible: true);
      _startTimers(merged);
      return true;
    }
    return _buffer.any((buffered) => buffered.repeats(message));
  }

  void _trimBuffer() {
    while (_buffer.length > _maxBuffered) {
      final dropped =
          _buffer.firstWhereOrNull(
            (message) => message.level != BannerLevel.error,
          ) ??
          _buffer.first;
      _buffer.remove(dropped);
    }
  }

  void _processQueue() {
    if (_draggingId != null) {
      return;
    }
    final stacked = widget.stacked;
    final maxVisible = stacked ? _stackedMaxVisible : 1;
    while (_buffer.isNotEmpty) {
      final visible = _visibleEntries.toList();
      if (visible.length >= maxVisible) {
        final oldest = visible.last;
        if (_held.contains(oldest.id) && oldest.message.onTap == null) {
          _hide(oldest.id);
          continue;
        }
        return;
      }
      // A lone banner's successor waits until it has risen off the screen.
      if (!stacked && _entries.isNotEmpty) {
        return;
      }
      final next =
          _buffer.firstWhereOrNull(
            (message) => message.level == BannerLevel.error,
          ) ??
          _buffer.first;
      _buffer.remove(next);
      _entriesNotifier.value = [
        _BannerEntry(message: next, visible: true),
        ..._entries,
      ];
      _startTimers(next);
    }
  }

  void _startTimers(_BannerMessage message) {
    final id = message.id;
    _cancelTimersOf(id);
    if (_draggingId != null) {
      return;
    }
    _holdTimers[id] = Timer(_queuedHold, () {
      _holdTimers.remove(id);
      _held.add(id);
      _processQueue();
    });
    _hideTimers[id] = Timer(message.duration, () => _hide(id));
  }

  void _cancelTimersOf(int id) {
    _hideTimers.remove(id)?.cancel();
    _holdTimers.remove(id)?.cancel();
    _held.remove(id);
  }

  void _cancelTimers() {
    for (final timer in [..._hideTimers.values, ..._holdTimers.values]) {
      timer.cancel();
    }
    _hideTimers.clear();
    _holdTimers.clear();
    _held.clear();
  }

  void _hide(int id) {
    final entries = _entries;
    final index = entries.indexWhere((entry) => entry.id == id);
    if (index == -1 || !entries[index].visible) {
      return;
    }
    _cancelTimersOf(id);
    _entriesNotifier.value = List<_BannerEntry>.from(entries)
      ..[index] = _BannerEntry(message: entries[index].message, visible: false);
    _processQueue();
  }

  void _dismiss(int id) {
    if (_draggingId == id) {
      _draggingId = null;
      _resumeTimers();
    }
    _buffer.removeWhere((message) => message.id == id);
    _hide(id);
  }

  void _setDragging(int id, bool dragging) {
    if (dragging) {
      if (_draggingId == id) {
        return;
      }
      _draggingId = id;
      _cancelTimers();
      return;
    }
    if (_draggingId != id) {
      return;
    }
    _draggingId = null;
    _resumeTimers();
    _processQueue();
  }

  void _resumeTimers() {
    for (final entry in _visibleEntries) {
      _startTimers(entry.message);
    }
  }

  void _remove(int id) {
    if (!mounted) {
      return;
    }
    final entries = _entries;
    if (!entries.any((entry) => entry.id == id)) {
      return;
    }
    _entriesNotifier.value = entries
        .where((entry) => entry.id != id)
        .toList(growable: false);
    _processQueue();
  }

  Widget _buildBanner(
    _BannerEntry entry, {
    required double top,
    required double width,
    required double areaWidth,
  }) {
    final message = entry.message;
    final onTap = message.onTap;
    return _Banner(
      key: ValueKey(entry.id),
      visible: entry.visible,
      stacked: widget.stacked,
      level: message.level,
      top: top,
      width: width,
      areaWidth: areaWidth,
      onHidden: () => _remove(entry.id),
      onDismiss: () => _dismiss(entry.id),
      onTap: onTap == null
          ? null
          : () {
              _dismiss(entry.id);
              onTap();
            },
      onDragging: (dragging) => _setDragging(entry.id, dragging),
      child: _BannerContent(message: message),
    );
  }

  @override
  Widget build(BuildContext context) {
    final top = math.max(
      MediaQuery.viewPaddingOf(context).top + widget.topInset,
      _bannerInset,
    );
    return Stack(
      children: [
        widget.child,
        Positioned.fill(
          child: ValueListenableBuilder(
            valueListenable: _entriesNotifier,
            builder: (_, entries, _) => LayoutBuilder(
              builder: (_, constraints) {
                final areaWidth = constraints.maxWidth;
                final width = (areaWidth - _bannerInset * 2).clamp(
                  0.0,
                  _bannerMaxWidth,
                );
                final banners = [
                  for (final entry in entries)
                    _buildBanner(
                      entry,
                      top: top,
                      width: width,
                      areaWidth: areaWidth,
                    ),
                ];
                return Stack(
                  children: widget.stacked
                      ? [
                          Positioned(
                            top: top,
                            left: (areaWidth - width) / 2,
                            width: width,
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: banners,
                            ),
                          ),
                        ]
                      : banners,
                );
              },
            ),
          ),
        ),
      ],
    );
  }
}

