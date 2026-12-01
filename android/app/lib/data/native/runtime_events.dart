library;

import 'dart:async';

import 'package:diting_android/data/native/runtime_log_bridge.dart';

abstract final class RuntimeEvents {
  static final RuntimeLogBridge _bridge = RuntimeLogBridge();

  static void report(
    String module,
    String event, {
    int level = RuntimeEventLevel.info,
    Map<String, Object?> fields = const {},
  }) {
    // 运行日志是纯诊断通道：宿主未初始化（如单元测试）或通道不可用时，
    // 记录失败不能反过来打断业务逻辑。
    unawaited(
      _bridge
          .appendEvent(
            module: module,
            event: event,
            level: level,
            fields: fields,
          )
          .catchError((Object _) {}),
    );
  }

  static void startup(String stage, int elapsedMs) =>
      report('startup', stage, fields: {'ms': elapsedMs});

  static void error(String module, Object error, {StackTrace? stack}) => report(
    module,
    'error',
    level: RuntimeEventLevel.error,
    fields: {'error': '$error'},
  );
}
