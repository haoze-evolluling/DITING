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
    if (!ref.mounted || state.isBusy) {
      return null;
    }
    final dataset = ref.read(activeDataSetProvider);
    final entry = await _loadEntry(id);
    if (!_canContinue(dataset) || entry == null || state.isBusy) {
      return null;
    }
    beginCardProgress(id);
    SubscriptionFetchResult? result;
    try {
      result = await _runSafely(entry, confirmLarge, dataset);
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
    if (!ref.mounted || state.isBusy || targets.isEmpty) {
      return;
    }
    final dataset = ref.read(activeDataSetProvider);
    beginBatchProgress(targets.length);
    final results = <SubscriptionFetchResult>[];
    try {
      for (var index = 0; index < targets.length; index++) {
        if (!_canContinue(dataset)) {
          return;
        }
        final entry = targets[index];
        beginBatchItem(index, targets.length, entry.id);
        results.add(await _runSafely(entry, confirmLarge, dataset));
        if (!ref.mounted) {
          return;
        }
        finishBatchItem(index, targets.length);
      }
    } finally {
      finishBatchProgress(targets.length, lastMessage: _summarize(results));
      if (ref.mounted) {
        _invalidateEntries();
      }
    }
  }

  Future<void> updateIds(
    Iterable<int> ids, {
    LargeSubscriptionConfirmer? confirmLarge,
  }) async {
    if (!ref.mounted) return;
    final dataset = ref.read(activeDataSetProvider);
    while (_canContinue(dataset) && state.isBusy) {
      await Future<void>.delayed(const Duration(milliseconds: 250));
    }
    if (!_canContinue(dataset)) return;
    final entries = <SubscriptionEntry>[];
    for (final id in ids) {
      final entry = await _loadEntry(id);
      if (!_canContinue(dataset)) return;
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
    DataSet dataset,
  ) async {
    SubscriptionRepository? repository;
    try {
      if (!_canContinue(dataset)) {
        return SubscriptionFetchResult.skipped(requestedUrl: entry.url);
      }
      repository = await ref.read(subscriptionRepositoryProvider.future);
      return await _runOne(entry, confirmLarge, dataset, repository);
    } on RuleImportException catch (error, stack) {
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
      await _markFailedQuietly(repository, entry.id, message);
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
      await _markFailedQuietly(repository, entry.id, message);
      return SubscriptionFetchResult.failed(message, requestedUrl: entry.url);
    }
  }

  bool _canContinue(DataSet dataset) =>
      ref.mounted && ref.read(activeDataSetProvider) == dataset;

  Future<void> _markFailedQuietly(
    SubscriptionRepository? repository,
    int id,
    String message,
  ) async {
    try {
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
    DataSet dataset,
    SubscriptionRepository? repository,
  ) async {
    if (!_canContinue(dataset)) {
      return SubscriptionFetchResult.skipped(requestedUrl: entry.url);
    }
    if (repository == null) {
      return SubscriptionFetchResult.failed(
        currentL10n.subscriptionDatabaseUnavailable,
      );
    }
    if (!entry.isRemote) {
      return _runLocal(entry, repository, confirmLarge, dataset);
    }
    await repository.setImportState(
      entry.id,
      SubscriptionImportState.importing,
    );
    if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
    final SubscriptionFetchResult result;
    try {
      result = await ref.read(subscriptionFetcherProvider).fetch(entry.record);
    } catch (_) {
      if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
      rethrow;
    }
    if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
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
        if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
        final imported = await _importContent(
          entry,
          dataset: dataset,
          bytes: result.bodyBytes,
          text: result.content,
        );
        if (imported == null) {
          if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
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

  Future<SubscriptionFetchResult> _cancelUpdate(
    SubscriptionEntry entry,
    SubscriptionRepository repository,
  ) async {
    final previous =
        entry.record.importState == SubscriptionImportState.importing
        ? SubscriptionImportState.ready
        : entry.record.importState;
    await repository.setImportState(
      entry.id,
      previous,
      error: entry.importError,
    );
    return SubscriptionFetchResult.skipped(requestedUrl: entry.url);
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
    await repository.setImportState(
      entry.id,
      restore,
      error: entry.importError,
    );
    return true;
  }

  Future<SubscriptionFetchResult> _runLocal(
    SubscriptionEntry entry,
    SubscriptionRepository repository,
    LargeSubscriptionConfirmer? confirmLarge,
    DataSet dataset,
  ) async {
    final now = DateTime.now().millisecondsSinceEpoch;
    final read = await ref
        .read(subscriptionFileReaderProvider)
        .readPersistedText(entry.url);
    if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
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
    if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
    final imported = await _importContent(
      entry,
      dataset: dataset,
      text: content,
    );
    if (imported == null) {
      if (!_canContinue(dataset)) return _cancelUpdate(entry, repository);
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
    required DataSet dataset,
    Uint8List? bytes,
    String? text,
  }) async {
    final importer = await ref.read(ruleImporterProvider.future);
    if (importer == null || !_canContinue(dataset)) {
      return null;
    }
    RuleVersionRepository? versions;
    try {
      versions = await ref.read(ruleVersionRepositoryProvider.future);
    } catch (error) {
      debugPrint(
        'rule version repository unavailable for ${entry.url}: $error',
      );
    }
    if (!_canContinue(dataset)) return null;
    final source = subscriptionSourceTag(entry.id);
    final staging = subscriptionStagingTag(entry.id);
    final imported = text != null
        ? await importer.importDocument(
            text,
            source: source,
            staging: staging,
            enabled: entry.enabled,
            subscriptionId: entry.id,
            knownHash: entry.record.ruleSetHash,
            now: DateTime.now().millisecondsSinceEpoch,
            maxVersionRules: maxVersionSnapshotRules,
          )
        : await importer.importDocumentBytes(
            bytes ?? Uint8List(0),
            source: source,
            staging: staging,
            enabled: entry.enabled,
            subscriptionId: entry.id,
            knownHash: entry.record.ruleSetHash,
            now: DateTime.now().millisecondsSinceEpoch,
            maxVersionRules: maxVersionSnapshotRules,
          );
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
        versions,
        entry,
        imported.versionRules,
        imported.hash,
        imported.summary.insertedCount,
      );
    }
    scheduleRuleIndexRefresh(dataset.ruleIndex);
    return imported;
  }

  static const int maxVersionSnapshotRules = 60000;

  Future<void> _recordVersion(
    RuleVersionRepository? repository,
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
        : parts.join(currentL10n.commonClauseSeparator);
  }
}

final subscriptionUpdateProvider =
    NotifierProvider<SubscriptionUpdateNotifier, SubscriptionUpdateState>(
      SubscriptionUpdateNotifier.new,
    );
