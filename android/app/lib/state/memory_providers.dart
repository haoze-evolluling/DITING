library;

import 'dart:async';

import 'package:diting_android/data/native/process_memory.dart';
import 'package:diting_android/state/cleanup_providers.dart';
import 'package:diting_android/state/polling_notifier.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const memoryPollInterval = Duration(seconds: 2);

final processMemoryProvider =
    NotifierProvider<ProcessMemoryNotifier, ProcessMemory>(
      ProcessMemoryNotifier.new,
    );

class ProcessMemoryNotifier extends PollingNotifier<ProcessMemory> {
  ProcessMemoryNotifier()
    : super(pollInterval: memoryPollInterval, pollOnAttach: true);

  @override
  ProcessMemory initialValue() => const ProcessMemory();

  @override
  Future<void> poll() async {
    ProcessMemory next;
    try {
      next = await ref.read(platformBridgeProvider).memoryInfo();
    } catch (_) {
      next = const ProcessMemory();
    }
    if (!ref.mounted) return;
    if (state == next) return;
    state = next;
  }
}
