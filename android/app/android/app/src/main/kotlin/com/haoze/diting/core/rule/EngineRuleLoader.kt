package com.haoze.diting.core.rule

import android.content.Context
import com.haoze.diting.engine.TunnelEngine

object EngineRuleLoader {
    fun apply(context: Context, engine: TunnelEngine, dataset: RuleDataset, tag: String) {
        val snapshot = RuleSnapshotStore.buildSnapshotFile(context, dataset)
        val snapshotError = try {
            engine.applyRuleSnapshotFile(snapshot.absolutePath)
        } finally {
            runCatching { snapshot.delete() }
        }
        check(snapshotError.isBlank()) { "$tag: applyRuleSnapshot failed: $snapshotError" }
        val rewriteRules = RuleSnapshotStore.buildRewriteRulesJson(context, dataset)
        if (rewriteRules.isNotBlank()) {
            engine.setRewriteRules(rewriteRules)
        }
        if (RuleSnapshotStore.domainRulesEnabled(context, dataset)) {
            engine.setIpRules(RuleSnapshotStore.buildIpRulesJson(context, dataset))
        } else {
            engine.setIpRules("")
        }
        if (RuleSnapshotStore.addressRulesEnabled(context)) {
            engine.setRequestRules(RuleSnapshotStore.buildRequestRulesJson(context, dataset))
            engine.setCosmeticRules(RuleSnapshotStore.buildCosmeticRulesJson(context, dataset))
            engine.setScriptletRules(RuleSnapshotStore.buildScriptletRulesJson(context, dataset))
            engine.setRemoveParamRules(
                RuleSnapshotStore.buildRemoveParamRulesJson(context, dataset),
            )
        } else {
            engine.setRequestRules("")
            engine.setCosmeticRules("")
            engine.setScriptletRules("")
            engine.setRemoveParamRules("")
        }
    }
}
