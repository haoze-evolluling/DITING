library;

import 'package:flutter_riverpod/flutter_riverpod.dart';

class AppForegroundNotifier extends Notifier<bool> {
  @override
  bool build() => true;

  void setForeground(bool foreground) {
    if (state == foreground) return;
    state = foreground;
  }
}

final appForegroundProvider = NotifierProvider<AppForegroundNotifier, bool>(
  AppForegroundNotifier.new,
);
