enum Ipv6Mode {
  ipv4('ipv4'),

  auto('auto'),

  ipv6('ipv6');

  const Ipv6Mode(this.storageValue);

  final String storageValue;

  static Ipv6Mode? fromStorage(String? raw) {
    final value = raw?.trim().toLowerCase();
    if (value == null) return null;
    for (final mode in values) {
      if (mode.storageValue == value) return mode;
    }
    return null;
  }
}
