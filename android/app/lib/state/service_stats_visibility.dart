library;

import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

class ServiceStatsWatchers extends ChangeNotifier {
  var _count = 0;

  int get count => _count;

  bool get hasWatchers => _count > 0;

  void attach() {
    _count++;
    notifyListeners();
  }

  void detach() {
    if (_count == 0) return;
    _count--;
    notifyListeners();
  }
}

final serviceStatsWatchersProvider = Provider<ServiceStatsWatchers>(
  (ref) => ServiceStatsWatchers(),
);

mixin ServiceStatsVisibilityMixin<T extends ConsumerStatefulWidget>
    on ConsumerState<T>, PageVisibilityMixin<T> {
  ServiceStatsWatchers? _watchers;

  ServiceStatsWatchers _statsWatchers() {
    final existing = _watchers;
    if (existing != null) return existing;
    final created = ref.read(serviceStatsWatchersProvider);
    _watchers = created;
    return created;
  }

  @override
  void onPageVisibilityChanged(bool visible) {
    final watchers = _statsWatchers();
    if (visible) {
      watchers.attach();
    } else {
      watchers.detach();
    }
  }

  @override
  void dispose() {
    if (pageVisible) {
      _watchers?.detach();
    }
    super.dispose();
  }
}
