import 'package:diting_android/app/l10n/l10n.dart';

/// Shared number/byte formatting for dashboard and log surfaces.
///
/// Traffic totals use decimal units (1000), while memory figures use binary
/// units (1024); keep the two helpers separate so the unit base stays explicit.
String dashboardPercent(double ratio) {
  final rounded = (ratio.clamp(0.0, 1.0) * 1000).round() / 10;
  return rounded % 1 == 0 ? '${rounded.toInt()}%' : '$rounded%';
}

String dashboardLatency(double milliseconds) => '${milliseconds.round()} ms';

String dashboardDuration(int seconds, AppL10n l10n) {
  if (seconds >= 3600) return l10n.durationHours(seconds ~/ 3600);
  if (seconds >= 60) return l10n.durationMinutes(seconds ~/ 60);
  return l10n.durationSeconds(seconds);
}

String dashboardTraffic(num bytes) {
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  var value = bytes.toDouble();
  var unit = 0;
  while (value >= 1000 && unit < units.length - 1) {
    value /= 1000;
    unit++;
  }
  final text = unit == 0 ? value.toStringAsFixed(0) : value.toStringAsFixed(1);
  return '$text ${units[unit]}';
}

String dashboardBinaryBytes(num bytes) {
  const k = 1024.0;
  final value = bytes.toDouble();
  if (value >= k * k * k * k) {
    return '${(value / (k * k * k * k)).toStringAsFixed(2)} TB';
  }
  if (value >= k * k * k) {
    return '${(value / (k * k * k)).toStringAsFixed(2)} GB';
  }
  if (value >= k * k) {
    return '${(value / (k * k)).toStringAsFixed(2)} MB';
  }
  if (value >= k) {
    return '${(value / k).toStringAsFixed(1)} KB';
  }
  return '${value.round()} B';
}

String dashboardBinarySpeed(num bytesPerSecond) {
  const k = 1024.0;
  final value = bytesPerSecond.toDouble();
  if (value >= k * k) return '${(value / (k * k)).toStringAsFixed(2)} MB/s';
  if (value >= k) return '${(value / k).toStringAsFixed(0)} KB/s';
  return '${value.round()} B/s';
}

String dashboardCount(int count) {
  if (count >= 100000) {
    return '${(count / 1000).toStringAsFixed(0)}k';
  }
  final digits = count.abs().toString();
  final buffer = StringBuffer(count < 0 ? '-' : '');
  for (var i = 0; i < digits.length; i++) {
    if (i > 0 && (digits.length - i) % 3 == 0) {
      buffer.write(',');
    }
    buffer.write(digits[i]);
  }
  return buffer.toString();
}
