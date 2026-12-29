package com.haoze.diting.core.rule

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

data class RuleTestSnapshot(
    val snapshotJson: String,
    val rewriteJson: String,
)

object RuleSnapshotStore {
    private const val TAG = "RuleSnapshotStore"
    private const val STAMP_FILE = "stamp"

    private const val STAMP_VERSION = "3"
    private const val MAX_CACHED_TEST_SNAPSHOT_CHARS = 4 * 1024 * 1024
    private const val KEY_DOMAIN_RULES_ENABLED = "domain_rules_enabled"
    private const val ADDRESS_RULES_PREFS = "dns_vpn_prefs"
    private const val ADDRESS_RULES_KEY = "address_rules_enabled"
    private const val APP_ALLOWLIST_PREFS = "dns_vpn_prefs"
    private const val KEY_APP_ALLOWLIST_RULES = "app_allowlist_rules_json"

    fun buildSnapshotFile(context: Context, dataset: RuleDataset): File {
        val started = System.nanoTime()
        val prefs = context.getSharedPreferences(dataset.prefsName(), Context.MODE_PRIVATE)
        val filterEnabled = prefs.getBoolean(KEY_DOMAIN_RULES_ENABLED, true)
        val appAllowlist = readAppAllowlist(context)

        val indexDirectory = RuleIndexLayout.rootDirectory(context.filesDir, dataset)
        val cacheDirectory = context.cacheDir
        if (!cacheDirectory.exists()) cacheDirectory.mkdirs()
        val payloadFile = File.createTempFile("rule-snapshot-payload-", ".bin", cacheDirectory)
        var documentFile: File? = null
        try {
            val output = File.createTempFile("rule-snapshot-", ".json", cacheDirectory)
            documentFile = output
            val (triesFresh, compiled) = withDao(context, dataset) { dao ->
                val fingerprint = dao.ruleFingerprint()
                val triesFresh = isStampCurrent(indexDirectory, fingerprint)
                val block = loadIndexes(dao, indexDirectory, triesFresh, RuleSnapshotDao.RuleKind.BLOCK)
                val allow = loadIndexes(dao, indexDirectory, triesFresh, RuleSnapshotDao.RuleKind.ALLOW)
                val plan = RuleIndexNative.plan(block, allow)
                if (plan.settled && dao.ruleFingerprint() == fingerprint) {
                    writeStamp(indexDirectory, fingerprint)
                }
                val payload = RuleSnapshotPayloadWriter(
                    BufferedOutputStream(FileOutputStream(payloadFile)),
                )
                try {
                    payload.writeStart(
                        filterEnabled = filterEnabled,
                        blockIndexUsable = plan.block.normalUsable,
                        importantBlockUsable = plan.block.importantUsable,
                        allowIndexUsable = plan.allow.normalUsable,
                        importantAllowUsable = plan.allow.importantUsable,
                        triePaths = triePaths(indexDirectory),
                        appAllowlist = appAllowlist,
                    )
                    writeRules(
                        payload,
                        dao,
                        RuleSnapshotDao.RuleKind.BLOCK,
                        plan.block.specialRowsOnly,
                        subscription = false,
                    )
                    writeRules(
                        payload,
                        dao,
                        RuleSnapshotDao.RuleKind.BLOCK,
                        plan.block.specialRowsOnly,
                        subscription = true,
                    )
                    writeRules(
                        payload,
                        dao,
                        RuleSnapshotDao.RuleKind.ALLOW,
                        plan.allow.specialRowsOnly,
                        subscription = false,
                    )
                    writeRules(
                        payload,
                        dao,
                        RuleSnapshotDao.RuleKind.ALLOW,
                        plan.allow.specialRowsOnly,
                        subscription = true,
                    )
                } finally {
                    payload.close()
                }
                payload.patchCounts(payloadFile)
                triesFresh to plan.compiled
            } ?: throw IllegalStateException(
                "rule database ${dataset.rulesDatabase()} unavailable",
            )
            val built = RuleSnapshotNative.buildSnapshotFile(
                payloadFile.absolutePath,
                output.absolutePath,
            )
            check(built) { "native rule snapshot builder returned no document" }
            Log.i(
                TAG,
                "[${dataset.name}] snapshot ${output.length()}B in ${(System.nanoTime() - started) / 1_000_000}ms " +
                    "tries=${if (triesFresh) "fresh" else "stale"} compiled=$compiled",
            )
            return output
        } catch (error: Throwable) {
            documentFile?.let { runCatching { it.delete() } }
            throw error
        } finally {
            runCatching { payloadFile.delete() }
        }
    }

    fun buildSnapshot(context: Context, dataset: RuleDataset): ByteArray {
        val file = buildSnapshotFile(context, dataset)
        return try {
            file.readBytes()
        } finally {
            runCatching { file.delete() }
        }
    }

    fun buildSnapshotJson(context: Context, dataset: RuleDataset): String {
        val file = buildSnapshotFile(context, dataset)
        return try {
            file.readText(Charsets.UTF_8)
        } finally {
            runCatching { file.delete() }
        }
    }

    fun testSnapshot(context: Context, dataset: RuleDataset): RuleTestSnapshot {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(dataset.prefsName(), Context.MODE_PRIVATE)
        val filterEnabled = prefs.getBoolean(KEY_DOMAIN_RULES_ENABLED, true)
        val appAllowlistRaw = app.getSharedPreferences(APP_ALLOWLIST_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_APP_ALLOWLIST_RULES, null)
        val indexSignatureBefore = indexSignature(app, dataset)
        val fingerprint = withDao(app, dataset) { it.ruleFingerprint() }
        if (fingerprint != null) {
            synchronized(testSnapshotCache) {
                testSnapshotCache[dataset]?.let { cached ->
                    if (cached.fingerprint == fingerprint &&
                        cached.filterEnabled == filterEnabled &&
                        cached.appAllowlistRaw == appAllowlistRaw &&
                        cached.indexSignature == indexSignatureBefore
                    ) {
                        return cached.value
                    }
                }
            }
        }
        val snapshot = buildSnapshotJson(app, dataset)
        val rewrite = buildRewriteRulesJson(app, dataset)
        val settled = fingerprint != null &&
            withDao(app, dataset) { it.ruleFingerprint() } == fingerprint
        val indexSignatureAfter = indexSignature(app, dataset)
        val value = RuleTestSnapshot(snapshot, rewrite)
        synchronized(testSnapshotCache) {
            if (settled && snapshot.length <= MAX_CACHED_TEST_SNAPSHOT_CHARS) {
                testSnapshotCache[dataset] = CachedTestSnapshot(
                    fingerprint = fingerprint!!,
                    filterEnabled = filterEnabled,
                    appAllowlistRaw = appAllowlistRaw,
                    indexSignature = indexSignatureAfter,
                    value = value,
                )
            } else {
                testSnapshotCache.remove(dataset)
            }
        }
        return value
    }

    private fun indexSignature(context: Context, dataset: RuleDataset): String {
        val directory = RuleIndexLayout.rootDirectory(context.filesDir, dataset)
        return listOf(
            RuleIndexLayout.blockIndex(directory),
            RuleIndexLayout.blockImportantIndex(directory),
            RuleIndexLayout.allowIndex(directory),
            RuleIndexLayout.allowImportantIndex(directory),
        ).joinToString("|") { file ->
            if (file.exists() && file.length() > 0) "${file.length()}" else "-"
        }
    }

    private data class CachedTestSnapshot(
        val fingerprint: String,
        val filterEnabled: Boolean,
        val appAllowlistRaw: String?,
        val indexSignature: String,
        val value: RuleTestSnapshot,
    )

    private val testSnapshotCache = HashMap<RuleDataset, CachedTestSnapshot>()

    private fun writeRules(
        writer: RuleSnapshotPayloadWriter,
        dao: RuleSnapshotDao,
        kind: RuleSnapshotDao.RuleKind,
        specialRowsOnly: Boolean,
        subscription: Boolean,
    ) {
        writer.beginRows()
        if (subscription) {
            if (specialRowsOnly) {
                dao.forEachSpecialSubscriptionRule(kind) { writer.writeRow(it) }
            } else {
                when (kind) {
                    RuleSnapshotDao.RuleKind.BLOCK -> {
                        dao.forEachSubscriptionRulePage(kind, important = false) {
                            writer.writeRow(it)
                        }
                        dao.forEachSubscriptionRulePage(kind, important = true) {
                            writer.writeRow(it)
                        }
                    }
                    RuleSnapshotDao.RuleKind.ALLOW ->
                        dao.forEachSubscriptionRulePage(kind) { writer.writeRow(it) }
                }
            }
        } else {
            dao.forEachCustomRule(kind) { writer.writeRow(it) }
        }
        writer.endRows()
    }

    fun buildRewriteRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val targets = JSONObject()
            for ((pattern, target) in RuleIndexNative.rewriteRules(dao.rewriteRules())) {
                targets.put(pattern, target)
            }
            if (targets.length() == 0) "" else targets.toString()
        } ?: ""

    fun addressRulesEnabled(context: Context): Boolean =
        context.getSharedPreferences(ADDRESS_RULES_PREFS, Context.MODE_PRIVATE)
            .getBoolean(ADDRESS_RULES_KEY, true)

    fun domainRulesEnabled(context: Context, dataset: RuleDataset): Boolean =
        context.getSharedPreferences(dataset.prefsName(), Context.MODE_PRIVATE)
            .getBoolean(KEY_DOMAIN_RULES_ENABLED, true)

    fun buildCosmeticRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val globalHide = ArrayList<String>()
            val globalException = ArrayList<String>()
            val domains = LinkedHashMap<String, CosmeticDomainEntry>()
            dao.forEachCosmeticRule { rule ->
                if (rule.domain.isEmpty()) {
                    (if (rule.isException) globalException else globalHide).add(rule.selector)
                } else {
                    val entry = domains.getOrPut(rule.domain) { CosmeticDomainEntry() }
                    (if (rule.isException) entry.exception else entry.hide).add(rule.selector)
                }
            }
            if (globalHide.isEmpty() && globalException.isEmpty() && domains.isEmpty()) {
                ""
            } else {
                val out = StringBuilder()
                out.append("{\"globalHide\":")
                RuleSnapshotJson.appendStringArray(out, globalHide)
                out.append(",\"globalException\":")
                RuleSnapshotJson.appendStringArray(out, globalException)
                out.append(",\"domains\":{")
                var firstDomain = true
                for ((domain, entry) in domains) {
                    if (!firstDomain) out.append(',')
                    firstDomain = false
                    RuleSnapshotJson.appendString(out, domain)
                    out.append(":{")
                    var firstField = true
                    if (entry.hide.isNotEmpty()) {
                        out.append("\"hide\":")
                        RuleSnapshotJson.appendStringArray(out, entry.hide)
                        firstField = false
                    }
                    if (entry.exception.isNotEmpty()) {
                        if (!firstField) out.append(',')
                        out.append("\"exception\":")
                        RuleSnapshotJson.appendStringArray(out, entry.exception)
                    }
                    out.append('}')
                }
                out.append("}}")
                out.toString()
            }
        } ?: ""

    private class CosmeticDomainEntry {
        val hide = ArrayList<String>()
        val exception = ArrayList<String>()
    }

    fun buildScriptletRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val grouped = LinkedHashMap<String, ScriptletGroup>()
            dao.forEachScriptletRule { rule ->
                val key = "${rule.isException}\u0000${rule.name}\u0000${rule.argsJson}"
                val entry = grouped.getOrPut(key) {
                    ScriptletGroup(rule.name, rule.argsJson, rule.isException)
                }
                entry.domains.add(rule.domain)
            }
            if (grouped.isEmpty()) {
                ""
            } else {
                val out = StringBuilder()
                out.append('[')
                var first = true
                for (group in grouped.values) {
                    if (!first) out.append(',')
                    first = false
                    out.append("{\"name\":")
                    RuleSnapshotJson.appendString(out, group.name)
                    out.append(",\"args\":")
                    out.append(parseArgsJson(group.argsJson))
                    out.append(",\"isException\":")
                    RuleSnapshotJson.appendBoolean(out, group.isException)
                    out.append(",\"domains\":")
                    RuleSnapshotJson.appendStringArray(out, group.domains)
                    out.append('}')
                }
                out.append(']')
                out.toString()
            }
        } ?: ""

    private class ScriptletGroup(
        val name: String,
        val argsJson: String,
        val isException: Boolean,
    ) {
        val domains = ArrayList<String>()
    }

    private fun parseArgsJson(argsJson: String): String = runCatching {
        JSONArray(argsJson).toString()
    }.getOrDefault("[]")

    fun buildRemoveParamRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val out = StringBuilder()
            var count = 0
            dao.forEachRemoveParamRule { rule ->
                if (count == 0) out.append('[') else out.append(',')
                out.append("{\"pattern\":")
                RuleSnapshotJson.appendString(out, rule.pattern)
                out.append(",\"param\":")
                RuleSnapshotJson.appendString(out, rule.param)
                out.append('}')
                count++
            }
            if (count == 0) "" else {
                out.append(']')
                out.toString()
            }
        } ?: ""

    fun buildIpRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val out = StringBuilder()
            var count = 0
            dao.forEachIpRule { rule ->
                if (count == 0) out.append('[') else out.append(',')
                out.append("{\"cidr\":")
                RuleSnapshotJson.appendString(out, rule.cidr)
                out.append(",\"isAllow\":")
                RuleSnapshotJson.appendBoolean(out, rule.isAllow)
                out.append('}')
                count++
            }
            if (count == 0) "" else {
                out.append(']')
                out.toString()
            }
        } ?: ""

    fun buildRequestRulesJson(context: Context, dataset: RuleDataset): String =
        withDao(context, dataset) { dao ->
            val out = StringBuilder()
            var count = 0
            dao.forEachUrlRule { pattern, kind ->
                if (count == 0) out.append('[') else out.append(',')
                out.append("{\"pattern\":")
                RuleSnapshotJson.appendString(out, pattern)
                out.append(",\"kind\":")
                RuleSnapshotJson.appendString(out, kind)
                out.append('}')
                count++
            }
            if (count == 0) "" else {
                out.append(']')
                out.toString()
            }
        } ?: ""

    fun refreshIndexes(context: Context, dataset: RuleDataset) {
        val indexDirectory = RuleIndexLayout.rootDirectory(context.filesDir, dataset)
        withDao(context, dataset) { dao ->
            val fingerprint = dao.ruleFingerprint()
            val triesFresh = isStampCurrent(indexDirectory, fingerprint)
            val block = loadIndexes(dao, indexDirectory, triesFresh, RuleSnapshotDao.RuleKind.BLOCK)
            val allow = loadIndexes(dao, indexDirectory, triesFresh, RuleSnapshotDao.RuleKind.ALLOW)
            if (RuleIndexNative.plan(block, allow).settled &&
                dao.ruleFingerprint() == fingerprint
            ) {
                writeStamp(indexDirectory, fingerprint)
            }
        }
    }

    private inline fun <T> withDao(
        context: Context,
        dataset: RuleDataset,
        block: (RuleSnapshotDao) -> T,
    ): T? {
        val dao = RuleSnapshotDao.open(context, dataset.rulesDatabase()) ?: return null
        return try {
            block(dao)
        } finally {
            dao.close()
        }
    }

    private fun loadIndexes(
        dao: RuleSnapshotDao,
        indexDirectory: File,
        triesFresh: Boolean,
        kind: RuleSnapshotDao.RuleKind,
    ): RuleIndexHalf {
        val isBlock = kind == RuleSnapshotDao.RuleKind.BLOCK
        val normalFile = if (isBlock) {
            RuleIndexLayout.blockIndex(indexDirectory)
        } else {
            RuleIndexLayout.allowIndex(indexDirectory)
        }
        val importantFile = if (isBlock) {
            RuleIndexLayout.blockImportantIndex(indexDirectory)
        } else {
            RuleIndexLayout.allowImportantIndex(indexDirectory)
        }
        val normal = ensureIndex(normalFile, triesFresh, isBlock) { consume ->
            val importantFilter = if (isBlock) false else null
            dao.forEachSubscriptionRulePage(kind, importantFilter) { rule ->
                if (!rule.important) consume(rule)
            }
        }
        val important = ensureIndex(importantFile, triesFresh, isBlock) { consume ->
            dao.forEachSubscriptionRulePage(kind, important = true) { rule ->
                if (rule.important) consume(rule)
            }
        }
        return RuleIndexHalf(normal, important)
    }

    private fun ensureIndex(
        file: File,
        triesFresh: Boolean,
        dedupeHierarchy: Boolean,
        compile: ((EnabledRule) -> Unit) -> Unit,
    ): IndexOutcome {
        if (triesFresh && file.exists() && file.length() > 0) {
            val loaded = runCatching { MappedSubscriptionRuleIndex.load(file) }
                .onFailure { Log.w(TAG, "Existing subscription index invalid, will recompile", it) }
                .getOrNull()
            if (loaded != null) {
                loaded.close()
                return IndexOutcome.LOADED
            }
        }
        val compiled = runCatching {
            MappedSubscriptionRuleIndex.compileAndLoad(file, dedupeHierarchy, compile)
        }
            .onFailure { error -> Log.e(TAG, "Failed to compile subscription index (${file.name})", error) }
            .getOrNull()
        compiled?.close()
        return if (compiled != null) IndexOutcome.COMPILED else IndexOutcome.FAILED
    }

    private fun triePaths(indexDirectory: File): List<String?> {
        val files = listOf(
            RuleIndexLayout.blockIndex(indexDirectory),
            RuleIndexLayout.blockImportantIndex(indexDirectory),
            RuleIndexLayout.allowIndex(indexDirectory),
            RuleIndexLayout.allowImportantIndex(indexDirectory),
        ).map { file -> file.absolutePath to (file.exists() to file.length()) }
        return RuleIndexNative.triePaths(
            indexDirectoryOk = indexDirectory.isDirectory,
            files = files,
        )
    }

    private fun readAppAllowlist(context: Context): Map<String, Set<String>> {
        val raw = runCatching {
            context.getSharedPreferences(APP_ALLOWLIST_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_APP_ALLOWLIST_RULES, null)
        }.getOrNull() ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        val parsed = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val packages = ArrayList<Pair<String, List<String>>>(parsed.length())
        for (key in parsed.keys()) {
            val arr = parsed.optJSONArray(key) ?: continue
            packages += key to List(arr.length()) { arr.optString(it) }
        }
        val result = LinkedHashMap<String, Set<String>>()
        for ((packageName, domains) in RuleIndexNative.appAllowlist(packages)) {
            result[packageName] = domains.toSet()
        }
        return result
    }



    private fun stampFile(indexDirectory: File) = File(indexDirectory, STAMP_FILE)

    private fun isStampCurrent(indexDirectory: File, fingerprint: String): Boolean {
        val stamp = runCatching { stampFile(indexDirectory).readText().trim() }.getOrNull() ?: return false
        return stamp == stampValue(fingerprint)
    }

    private fun writeStamp(indexDirectory: File, fingerprint: String) {
        runCatching {
            indexDirectory.mkdirs()
            stampFile(indexDirectory).writeText(stampValue(fingerprint))
        }.onFailure { Log.w(TAG, "Unable to write rule index stamp", it) }
    }

    private fun stampValue(fingerprint: String) = "$STAMP_VERSION:$fingerprint"
}

object StorageContract {
    const val NORMAL_RULES = "diting_normal_rules_v2"
    const val NORMAL_LOGS = "diting_normal_logs_v2"
    const val EXPRESS_RULES = "diting_express_rules_v2"
    const val EXPRESS_LOGS = "diting_express_logs_v2"
    const val SERVER_RULES = "diting_server_rules_v2"
    const val SERVER_LOGS = "diting_server_logs_v2"
    const val GLOBAL = "diting_global_v2"
}

internal enum class IndexOutcome(val tag: Int) {
    NOT_INDEXED(0),
    LOADED(1),
    COMPILED(2),
    FAILED(3),
}
