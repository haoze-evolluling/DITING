part of 'legacy_settings.dart';

extension LegacyBackupSettings on LegacySettings {
  static const autoBackupEnabledKey = 'auto_backup_enabled';
  static const autoBackupIntervalHoursKey = 'auto_backup_interval_hours';
  static const autoBackupRetentionDaysKey = 'auto_backup_retention_days';
  static const autoBackupLastRunMsKey = 'auto_backup_last_run_ms';

  static const defaultAutoBackupIntervalHours = 24;
  static const minAutoBackupIntervalHours = 1;
  static const maxAutoBackupIntervalHours = 720;

  static const defaultAutoBackupRetentionDays = 10;
  static const minAutoBackupRetentionDays = 1;
  static const maxAutoBackupRetentionDays = 365;

  bool get autoBackupEnabled =>
      _bool(LegacySettings.uiContainer, autoBackupEnabledKey, true);

  void setAutoBackupEnabled(bool value) =>
      _store.putBool(LegacySettings.uiContainer, autoBackupEnabledKey, value);

  int get autoBackupIntervalHours => _int(
    LegacySettings.uiContainer,
    autoBackupIntervalHoursKey,
    defaultAutoBackupIntervalHours,
  ).clamp(minAutoBackupIntervalHours, maxAutoBackupIntervalHours).toInt();

  void setAutoBackupIntervalHours(int hours) => _store.putInt(
    LegacySettings.uiContainer,
    autoBackupIntervalHoursKey,
    hours.clamp(minAutoBackupIntervalHours, maxAutoBackupIntervalHours).toInt(),
  );

  int get autoBackupRetentionDays => _int(
    LegacySettings.uiContainer,
    autoBackupRetentionDaysKey,
    defaultAutoBackupRetentionDays,
  ).clamp(minAutoBackupRetentionDays, maxAutoBackupRetentionDays).toInt();

  void setAutoBackupRetentionDays(int days) => _store.putInt(
    LegacySettings.uiContainer,
    autoBackupRetentionDaysKey,
    days.clamp(minAutoBackupRetentionDays, maxAutoBackupRetentionDays).toInt(),
  );

  int get autoBackupLastRunMs =>
      _int(LegacySettings.uiContainer, autoBackupLastRunMsKey, 0);

  void setAutoBackupLastRunMs(int value) =>
      _store.putLong(LegacySettings.uiContainer, autoBackupLastRunMsKey, value);
}
