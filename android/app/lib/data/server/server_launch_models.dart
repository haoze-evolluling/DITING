library;

class ServerLaunchSettings {
  const ServerLaunchSettings({this.autoStart = false, this.autoRestart = true});

  final bool autoStart;

  final bool autoRestart;

  factory ServerLaunchSettings.fromMap(Object? raw) {
    final map = raw is Map ? raw : const {};
    return ServerLaunchSettings(
      autoStart: map['autoStart'] == true,
      autoRestart: map['autoRestart'] != false,
    );
  }

  ServerLaunchSettings copyWith({bool? autoStart, bool? autoRestart}) =>
      ServerLaunchSettings(
        autoStart: autoStart ?? this.autoStart,
        autoRestart: autoRestart ?? this.autoRestart,
      );

  @override
  bool operator ==(Object other) =>
      other is ServerLaunchSettings &&
      other.autoStart == autoStart &&
      other.autoRestart == autoRestart;

  @override
  int get hashCode => Object.hash(autoStart, autoRestart);
}
