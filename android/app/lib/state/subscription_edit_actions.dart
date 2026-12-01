part of 'subscription_providers.dart';


sealed class EditSubscriptionResult {
  const EditSubscriptionResult();
}

class EditSubscriptionOk extends EditSubscriptionResult {
  const EditSubscriptionOk({required this.needsReimport});
  final bool needsReimport;
}

class EditSubscriptionFailure extends EditSubscriptionResult {
  const EditSubscriptionFailure(this.message);
  final String message;
}

extension SubscriptionEditActions on SubscriptionActions {
  Future<EditSubscriptionResult> edit(
    int id, {
    required String name,
    required String url,
    int? groupId,
    String? mirrorTemplate,
    bool mirrorFallback = true,
  }) async {
    final repository = await _ref.read(subscriptionRepositoryProvider.future);
    final record = await repository?.byId(id);
    if (repository == null || record == null) {
      return EditSubscriptionFailure(currentL10n.subscriptionNotFound);
    }
    final prepared = RustSubscriptionCore.instance.call({
      'op': 'prepare.edit',
      'existing': {
        'url': record.url,
        'name': record.name,
        'kind': subscriptionRuleKind,
        'sourceType': record.sourceType.storageValue,
      },
      'name': name,
      'url': url,
      'kind': subscriptionRuleKind,
      'groupId': groupId,
      'mirrorTemplate': mirrorTemplate,
      'mirrorFallback': mirrorFallback,
      'urlParts': uriParts(Uri.tryParse(url.trim())),
    });
    final error = prepared['error'] as String?;
    if (error != null) {
      return EditSubscriptionFailure(subscriptionFormErrorText(error));
    }
    final values = (prepared['values'] as Map).cast<String, Object?>();
    final existing = await repository.byUrl(values['url']! as String);
    if (existing != null && existing.id != id) {
      return EditSubscriptionFailure(
        currentL10n.subscriptionAlreadyExistsNamed(
          record.isRemote
              ? currentL10n.subscriptionThisLink
              : currentL10n.subscriptionThisFile,
          existing.name,
        ),
      );
    }
    await repository.updateConfig(
      id,
      name: values['name']! as String,
      url: values['url']! as String,
      groupId: (values['groupId'] as num?)?.toInt(),
      mirrorTemplate: values['mirrorTemplate'] as String?,
      mirrorFallback: values['mirrorFallback'] as bool? ?? true,
      resetValidators: values['resetValidators'] as bool? ?? false,
    );
    return EditSubscriptionOk(
      needsReimport: prepared['needsReimport'] as bool? ?? false,
    );
  }
}
