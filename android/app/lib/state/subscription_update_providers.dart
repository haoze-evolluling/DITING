part of 'subscription_providers.dart';

typedef LargeSubscriptionConfirmer = Future<bool> Function(
  SubscriptionEntry entry,
  int byteLength,
);

class SubscriptionUpdateNotifier extends Notifier<SubscriptionUpdateState>
    with SubscriptionProgressController {
  @override
  SubscriptionUpdateState build() {
    ref.onDispose(disposeProgress);
    return const SubscriptionUpdateState();
  }

  Future<SubscriptionFetchResult?> updateOne(
    int id, {
    LargeSubscriptionConfirmer? confirmLarge,
  }) async {
    if (state.isBusy) {
      return null;
    }
    final entry = await _loadEntry(id);
    if (entry == null) {
      return null;
    }
    beginCardProgress(id);
    SubscriptionFetchResult? result;
    try {
      result = await _runSafely(entry, confirmLarge);
    } finally {
      finishCardProgress(id);
      if (ref.mounted) {
        state = state.copyWith(
          lastMessage: result == null ? null : _summarize([result]),
        );
        _invalidateEntries();
      }
    }
    return result;
  }

  Future<SubscriptionEntry?> _loadEntry(int id) async {
    final repository = await ref.read(subscriptionRepositoryProvider.future);
    if (repository == null) {
      return null;
    }
    final record = await repository.byId(id);
    if (record == null) {
      return null;
    }
    final groups = await repository.groups();
    final groupName = groups
        .where((group) => group.id == record.groupId)
        .map((group) => group.name)
        .firstOrNull;
    return SubscriptionEntry(record: record, groupName: groupName);
  }

  Future<void> updateAll(
    List<SubscriptionEntry> targets, {
    LargeSubscriptionConfirmer? confirmLarge,
  }) async {
    if (state.isBusy || targets.isEmpty) {
      return;
    }
    beginBatchProgress(targets.length);
    final results = <SubscriptionFetchResult>[];
    try {
      for (var index = 0; index < targets.length; index++) {
        if (!ref.mounted) {
          return;
        }
        final entry = targets[index];
        beginBatchItem(index, targets.length, entry.id);
        results.add(await _runSafely(entry, confirmLarge));
        if (!ref.mounted) {
          return;
        }
        finishBatchItem(index, targets.length);
      }
    } finally {
      // 先把进度补满，停留片刻后由进度条自身淡出，避免提前完成时闪一下消失。
      finishBatchProgress(targets.length, lastMessage: _summarize(results));
      if (ref.mounted) {
        _invalidateEntries();
      }
    }
  }

  /// 按 id 批量更新，供从其他模式导入后拉取规则正文使用。
  Future<void> updateIds(
    Iterable<int> ids, {
    LargeSubscriptionConfirmer? confirmLarge,
  }) async {
    // 导入发生在页面退出之后，若此时正在批量更新，等当前批次结束再接手。
    while (state.isBusy) {
      if (!ref.mounted) {
        return;
      }
      await Future<void>.delayed(const Duration(milliseconds: 250));
    }
    final entries = <SubscriptionEntry>[];
    for (final id in ids) {
      final entry = await _loadEntry(id);
      if (entry != null) {
        entries.add(entry);
      }
    }
    await updateAll(entries, confirmLarge: confirmLarge);
  }

  void _invalidateEntries() {
    if (!ref.mounted) {
      return;
    }
    ref.read(subscriptionRevisionProvider.notifier).bump();
  }

  Future<SubscriptionFetchResult> _runSafely(
    SubscriptionEntry entry,
    LargeSubscriptionConfirmer? confirmLarge,
  ) async {
    try {
      return await _runOne(entry, confirmLarge);
    } on RuleImportException catch (error, stack) {
      // 原生内核已经明确报错（最常见的是规则库损坏/读不出来）。把真实原因
      // 同时写进运行日志和订阅状态，不再伪装成「订阅不存在」。
      debugPrint(
        'subscription import rejected for ${entry.url}: $error\n$stack',
      );
      RuntimeEvents.error(
        'subscription',
        'import failed for ${entry.url}: ${error.message}',
      );
      final message = presentAppError(
        error,
        domain: 'RU',
        source: 'subscription_import',
      );
      await _markFailedQuietly(entry.id, message);
      return SubscriptionFetchResult.failed(message, requestedUrl: entry.url);
    } catch (error, stack) {
      debugPrint('subscription update failed for ${entry.url}: $error\n$stack');
      RuntimeEvents.error(
        'subscription',
        'update failed for ${entry.url}: $error',
      );
      final message = presentAppError(
        error,
        domain: 'RU',
        source: 'subscription_update',
      );
      await _markFailedQuietly(entry.id, message);
      return SubscriptionFetchResult.failed(message, requestedUrl: entry.url);
    }
  }

  /// 导入抛错时订阅会停在 `importing`，界面就一直转圈。这里尽力写回失败
  /// 状态；连状态都写不进去（例如库已损坏）时只能放弃，但不再掩盖原因。
  Future<void> _markFailedQuietly(int id, String message) async {
    try {
      final repository = await ref.read(subscriptionRepositoryProvider.future);
      await repository?.markUpdateFailed(
        id,
        error: message,
        attemptedAt: DateTime.now().millisecondsSinceEpoch,
      );
    } catch (error) {
      debugPrint('subscription failure state could not be stored: $error');
    }
  }

  Future<SubscriptionFetchResult> _runOne(
    SubscriptionEntry entry,
    LargeSubscriptionConfirmer? confirmLarge,
  ) async {
    final repository = await ref.read(subscriptionRepositoryProvider.future);
    if (repository == null) {
      return SubscriptionFetchResult.failed(
        currentL10n.subscriptionDatabaseUnavailable,
      );
    }
    if (!entry.isRemote) {
      return _runLocal(entry, repository, confirmLarge);
    }
    await repository.setImportState(
      entry.id,
      SubscriptionImportState.importing,
    );
    final result = await ref
        .read(subscriptionFetcherProvider)
        .fetch(entry.record);
    final now = DateTime.now().millisecondsSinceEpoch;
    switch (result.outcome) {
      case SubscriptionFetchOutcome.notModified:
        await repository.markNotModified(
          entry.id,
          attemptedAt: now,
          etag: result.etag ?? entry.record.httpEtag,
          lastModified: result.lastModified ?? entry.record.httpLastModified,
        );
      case SubscriptionFetchOutcome.content:
        if (await _skipLargeImport(
          entry,
          result.byteLength,
          confirmLarge,
          repository,
        )) {
          return SubscriptionFetchResult.skipped(
            requestedUrl: entry.url,
            usedMirror: result.usedMirror,
            byteLength: result.byteLength,
          );
        }
        final imported = await _importContent(
          entry,
          bytes: result.bodyBytes,
          text: result.content,
        );
        if (imported == null) {
          await repository.markUpdateFailed(
            entry.id,
            error: currentL10n.subscriptionRuleDbUnavailable,
            attemptedAt: now,
          );
          return SubscriptionFetchResult.failed(
            currentL10n.subscriptionRuleDbUnavailable,
            requestedUrl: entry.url,
          );
        }
        if (imported.deleted) {
          // 导入期间订阅被删除，Rust 已回滚；没有可写回的状态。
          return SubscriptionFetchResult.failed(
            currentL10n.subscriptionDeletedDuringUpdate,
            requestedUrl: entry.url,
          );
        }
        if (imported.unchanged) {
          await repository.markNotModified(
            entry.id,
            attemptedAt: now,
            etag: result.etag,
            lastModified: result.lastModified,
          );
          return SubscriptionFetchResult.notModified(
            etag: result.etag,
            lastModified: result.lastModified,
            requestedUrl: entry.url,
            usedMirror: result.usedMirror,
          );
        }
        await repository.markImported(
          entry.id,
          ruleCount: imported.summary.insertedCount,
          lastUpdated: now,
          etag: result.etag,
          lastModified: result.lastModified,
          ruleSetHash: imported.hash,
        );
      case SubscriptionFetchOutcome.failed:
        await repository.markUpdateFailed(
          entry.id,
          error: result.error ?? currentL10n.subscriptionUpdateFailed,
          attemptedAt: now,
        );
      case SubscriptionFetchOutcome.skipped:
        break;
    }
    return result;
  }

  Future<bool> _skipLargeImport(
    SubscriptionEntry entry,
    int byteLength,
    LargeSubscriptionConfirmer? confirmLarge,
    SubscriptionRepository repository,
  ) async {
    if (byteLength <= maxSubscriptionBytes || confirmLarge == null) {
      return false;
    }
    final allowed = await confirmLarge(entry, byteLength);
    if (allowed) {
      return false;
    }
    final restore =
        entry.record.importState == SubscriptionImportState.importing
        ? SubscriptionImportState.ready
        : entry.record.importState;
    await repository.setImportState(entry.id, restore);
    return true;
  }

  Future<SubscriptionFetchResult> _runLocal(
    SubscriptionEntry entry,
    SubscriptionRepository repository,
    LargeSubscriptionConfirmer? confirmLarge,
  ) async {
    final now = DateTime.now().millisecondsSinceEpoch;
    final read = await ref
        .read(subscriptionFileReaderProvider)
        .readPersistedText(entry.url);
    if (!read.isOk) {
      final reason = read.error ?? currentL10n.subscriptionLocalFileUnreadable;
      await repository.markUpdateFailed(
        entry.id,
        error: reason,
        attemptedAt: now,
      );
      return SubscriptionFetchResult.failed(reason, requestedUrl: entry.url);
    }
    final content = read.text!;
    if (await _skipLargeImport(
      entry,
      content.length,
      confirmLarge,
      repository,
    )) {
      return SubscriptionFetchResult.skipped(
        requestedUrl: entry.url,
        byteLength: content.length,
      );
    }
    final imported = await _importContent(entry, text: content);
    if (imported == null) {
      final reason = currentL10n.subscriptionLocalRuleDbUnavailable;
      await repository.markUpdateFailed(
        entry.id,
        error: reason,
        attemptedAt: now,
      );
      return SubscriptionFetchResult.failed(reason);
    }
    if (imported.deleted) {
      return SubscriptionFetchResult.failed(
        currentL10n.subscriptionDeletedDuringUpdate,
        requestedUrl: entry.url,
      );
    }
    if (imported.unchanged) {
      await repository.markNotModified(entry.id, attemptedAt: now);
      return SubscriptionFetchResult.notModified(requestedUrl: entry.url);
    }
    await repository.markImported(
      entry.id,
      ruleCount: imported.summary.insertedCount,
      lastUpdated: now,
      etag: null,
      lastModified: null,
      ruleSetHash: imported.hash,
    );
    return SubscriptionFetchResult(
      outcome: SubscriptionFetchOutcome.content,
      content: read.text,
      byteLength: content.length,
      requestedUrl: entry.url,
    );
  }

  Future<RuleDocumentImport?> _importContent(
    SubscriptionEntry entry, {
    Uint8List? bytes,
    String? text,
  }) async {
    final importer = await ref.read(ruleImporterProvider.future);
    if (importer == null) {
      return null;
    }
    final source = subscriptionSourceTag(entry.id);
    final staging = subscriptionStagingTag(entry.id);
    // 解析、写库与原子切换都在 Rust 的同一个事务里完成。
    final imported = await importer.importDocument(
      text ?? utf8.decode(bytes ?? Uint8List(0)),
      source: source,
      staging: staging,
      enabled: entry.enabled,
      subscriptionId: entry.id,
      knownHash: entry.record.ruleSetHash,
      now: DateTime.now().millisecondsSinceEpoch,
      maxVersionRules: maxVersionSnapshotRules,
    );
    // 订阅在导入期间被删除时 Rust 已回滚本次写入；由调用方区分提示，
    // 不能当成「规则库不可用」。
    if (imported.deleted || imported.unchanged) {
      return imported;
    }

    if (imported.versionSkipped) {
      debugPrint(
        'rule version skipped for ${entry.url}: over '
        '$maxVersionSnapshotRules rules',
      );
    } else {
      await _recordVersion(
        entry,
        imported.versionRules,
        imported.hash,
        imported.summary.insertedCount,
      );
    }
    refreshRuleIndexesForCurrentMode(ref);
    return imported;
  }

  static const int maxVersionSnapshotRules = 60000;

  Future<void> _recordVersion(
    SubscriptionEntry entry,
    List<String> rules,
    String hash,
    int ruleCount,
  ) async {
    if (rules.length > maxVersionSnapshotRules) {
      debugPrint(
        'rule version skipped for ${entry.url}: ${rules.length} rules over '
        '$maxVersionSnapshotRules',
      );
      return;
    }
    try {
      final repository = await ref.read(ruleVersionRepositoryProvider.future);
      await repository?.recordVersion(
        groupId: 'sub_${entry.id}',
        hash: hash,
        ruleCount: ruleCount,
        rules: rules,
      );
    } catch (error, stack) {
      debugPrint('rule version record failed for ${entry.url}: $error\n$stack');
    }
  }

  static String _summarize(List<SubscriptionFetchResult> results) {
    if (results.isEmpty) {
      return currentL10n.subscriptionNothingToUpdate;
    }
    final updated = results.where((result) => result.isSuccess).length;
    final unchanged = results.where((result) => result.isNotModified).length;
    final failed = results.where((result) => result.isFailure).length;
    final skipped = results.where((result) => result.isSkipped).length;
    final parts = <String>[
      if (updated > 0) currentL10n.subscriptionUpdatedCount(updated),
      if (unchanged > 0) currentL10n.subscriptionUnchangedCount(unchanged),
      if (skipped > 0) currentL10n.subscriptionSkippedCount(skipped),
      if (failed > 0) currentL10n.subscriptionFailedCount(failed),
    ];
    return parts.isEmpty
        ? currentL10n.subscriptionNothingToUpdate
        : parts.join('，');
  }
}

final subscriptionUpdateProvider =
    NotifierProvider<SubscriptionUpdateNotifier, SubscriptionUpdateState>(
      SubscriptionUpdateNotifier.new,
    );
