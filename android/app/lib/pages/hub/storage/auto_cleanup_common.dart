import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/ui/ui.dart';

IconData autoCleanupIcon(AutoCleanupCategory category) => switch (category) {
  AutoCleanupCategory.dnsLogs => TablerIcons.logs,
  AutoCleanupCategory.httpLogs => TablerIcons.link,
  AutoCleanupCategory.raceLogs => TablerIcons.bolt,
  AutoCleanupCategory.bootstrapLogs => TablerIcons.database,
  AutoCleanupCategory.trafficStats => TablerIcons.chart_bar,
  AutoCleanupCategory.runtimeLogs => TablerIcons.activity,
  AutoCleanupCategory.crashLogs => TablerIcons.bug,
  AutoCleanupCategory.dnsCache => TablerIcons.router,
};

String autoCleanupClock(int minutes) {
  String two(int value) => value.toString().padLeft(2, '0');
  return '${two(minutes ~/ 60)}:${two(minutes % 60)}';
}
