import 'package:diting_android/app/l10n/l10n.dart';

String remainingLabel(int seconds, AppL10n l10n) {
  if (seconds <= 0) return l10n.logsExpired;
  if (seconds >= 3600) return l10n.durationHours(seconds ~/ 3600);
  if (seconds >= 60) return l10n.durationMinutes(seconds ~/ 60);
  return l10n.durationSeconds(seconds);
}

String _twoDigits(int value) => value.toString().padLeft(2, '0');

String shortDateTimeOf(int milliseconds) {
  if (milliseconds <= 0) return currentL10n.obsNone;
  final time = DateTime.fromMillisecondsSinceEpoch(milliseconds);
  return '${_twoDigits(time.month)}-${_twoDigits(time.day)} '
      '${_twoDigits(time.hour)}:${_twoDigits(time.minute)}:'
      '${_twoDigits(time.second)}';
}

String countOf(int value) {
  final digits = value.abs().toString();
  final buffer = StringBuffer(value < 0 ? '-' : '');
  for (var i = 0; i < digits.length; i++) {
    if (i > 0 && (digits.length - i) % 3 == 0) {
      buffer.write(',');
    }
    buffer.write(digits[i]);
  }
  return buffer.toString();
}

String percentOf(double ratio) {
  final rounded = (ratio.clamp(0.0, 1.0) * 1000).round() / 10;
  return rounded % 1 == 0 ? '${rounded.toInt()}%' : '$rounded%';
}

String millisOf(num milliseconds) => '${milliseconds.round()} ms';
