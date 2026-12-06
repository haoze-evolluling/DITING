library;

import 'package:diting_android/data/db/kernel_core.dart';

const _payloadMagic = 0x31495244;

class RustRuleImportCore {
  RustRuleImportCore._(this._core);

  final KernelCore _core;

  static RustRuleImportCore? _instance;

  static RustRuleImportCore get instance => _instance ??= _load();

  static RustRuleImportCore _load() => RustRuleImportCore._(
    KernelCore.load(
      crate: 'diting-rule-import-core',
      payloadMagic: _payloadMagic,
      errorPrefix: 'rule import core',
    ),
  );

  String get libraryPath => _core.libraryPath;

  Map<String, Object?> run(Map<String, Object?> request) => _core.call(request);
}
