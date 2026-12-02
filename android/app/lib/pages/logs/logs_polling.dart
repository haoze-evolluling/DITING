import 'package:diting_android/state/log_refresh_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Attaches live log polling while the page is visible and detaches it on exit.
mixin LogPollingMixin<T extends ConsumerStatefulWidget> on ConsumerState<T> {
  LogLiveRefreshNotifier? _logRefresh;
  bool _polling = false;

  @override
  void initState() {
    super.initState();
    _logRefresh = ref.read(logLiveRefreshProvider.notifier);
  }

  void onPageVisibilityChanged(bool visible) {
    if (visible == _polling) return;
    _polling = visible;
    if (visible) {
      _logRefresh?.attachPolling();
    } else {
      _logRefresh?.detachPolling();
    }
  }

  @override
  void dispose() {
    if (_polling) _logRefresh?.detachPolling();
    super.dispose();
  }
}
