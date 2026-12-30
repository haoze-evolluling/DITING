import 'dart:async';

import 'package:diting_android/data/server/server_client.dart';
import 'package:diting_android/data/server/server_launch_models.dart';
import 'package:diting_android/data/server/server_models.dart';
import 'package:diting_android/data/server/server_runtime_models.dart';

class FakeServerClient implements ServerClient {
  FakeServerClient({
    ServerStatus? status,
    ServerConfig? config,
    ServerStats? stats,
  }) : _status = status ?? const ServerStatus(),
       _config = config ?? ServerConfig.defaults(),
       _stats = stats ?? const ServerStats();

  final _statusController = StreamController<ServerStatus>.broadcast();
  ServerStatus _status;
  ServerConfig _config;
  final ServerStats _stats;
  final refreshCalls = <String>[];

  void emitStatus(ServerStatus next) {
    _status = next;
    if (!_statusController.isClosed) {
      _statusController.add(next);
    }
  }

  void dispose() {
    _statusController.close();
  }

  @override
  Future<ServerStatus> status() async => _status;

  @override
  Stream<ServerStatus> watchStatus() => _statusController.stream;

  @override
  Future<bool> start({required bool preferRoot}) async {
    final port = normalizeServerPort(_config.listen.port, root: preferRoot);
    emitStatus(
      ServerStatus(
        running: true,
        root: preferRoot,
        port: port,
        addresses: ['0.0.0.0:$port'],
      ),
    );
    return true;
  }

  @override
  Future<bool> stop() async {
    emitStatus(const ServerStatus());
    return true;
  }

  @override
  Future<ServerRootStatus> probeRoot() async =>
      const ServerRootStatus(available: false, message: 'test');

  ServerLaunchSettings _launchSettings = const ServerLaunchSettings();

  @override
  Future<ServerLaunchSettings> getLaunchSettings() async => _launchSettings;

  @override
  Future<void> saveLaunchSettings(ServerLaunchSettings settings) async {
    _launchSettings = settings;
  }

  @override
  Future<String?> readConfig() async => null;

  @override
  Future<void> writeConfig(ServerConfig config) async => _config = config;

  @override
  Future<ServerConfig> getConfig() async => _config;

  @override
  Future<ServerConfig> saveConfig(ServerConfig config) async {
    _config = config;
    return config;
  }

  @override
  Future<ServerStats> stats() async => _stats;

  @override
  Future<ServerQueryResult> queryLog(ServerLogQuery query) async =>
      const ServerQueryResult();

  @override
  Future<void> clearQueryLog() async {}

  @override
  Future<void> clearCache() async {}

  @override
  Future<ServerFilterConfig> refreshFilter([String id = '']) async {
    refreshCalls.add(id);
    return _config.filter;
  }

  @override
  Future<ServerFilterCheck> filterCheck(
    String domain, {
    String qtype = 'A',
  }) async => const ServerFilterCheck(blocked: false, action: 'pass');
}
