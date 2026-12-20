library;

import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Defaults to the unavailable stub so tests and hosts without the native
/// channel report a readable reason instead of throwing.
final mitmInspectionServiceProvider = Provider<MitmInspectionService>(
  (ref) => const UnavailableMitmInspectionService(),
);