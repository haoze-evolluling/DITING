package com.haoze.diting.apprules

import android.content.Context
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class AppRulesPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun reset() {
        context.getSharedPreferences(APP_RULES_UI_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun allowlistRulesRoundTripAndIgnoreInvalidEntries() {
        val parsed = parseAllowlistRules(
            """{"pkg.a":[" api.example.com ","","api.example.com"],"pkg.b":[],"":["x"],"pkg.c":"bad"}""",
        )
        assertEquals(setOf("pkg.a"), parsed.keys)
        assertEquals(setOf("api.example.com"), parsed["pkg.a"])
        assertEquals("""{"pkg.a":["api.example.com"]}""", encodeAllowlistRules(parsed))
        assertTrue(parseAllowlistRules("not-json").isEmpty())
    }

    @Test
    fun draftTracksDirtyAndDomainEdits() {
        var draft = AppRulesDraft.load(
            AppRulesSettings(
                master = false,
                rules = mapOf("pkg.a" to setOf("api.example.com")),
            ),
        )
        assertFalse(draft.dirty)
        assertEquals(1, draft.configuredApps)
        assertEquals(1, draft.totalDomains)

        draft = draft.addDomain("pkg.a", " cdn.example.com ")
        assertTrue(draft.dirty)
        assertEquals(setOf("api.example.com", "cdn.example.com"), draft.domainsOf("pkg.a"))

        draft = draft.removeDomain("pkg.a", "api.example.com")
        draft = draft.removeDomain("pkg.a", "cdn.example.com")
        assertFalse(draft.isConfigured("pkg.a"))
        assertTrue(draft.rules.isEmpty())

        val committed = draft.commit()
        assertFalse(committed.dirty)
        assertTrue(committed.withMaster(true).dirty)
    }

    @Test
    fun visibleAppsPreferConfiguredThenSortAndFilter() {
        val apps = listOf(
            InstalledAppInfo("pkg.b", "Beta", isSystem = true),
            InstalledAppInfo("pkg.a", "Alpha", isSystem = false),
            InstalledAppInfo("pkg.c", "Gamma", isSystem = true),
        )
        val draft = AppRulesDraft.load(
            AppRulesSettings(master = true, rules = mapOf("pkg.c" to setOf("example.com"))),
        )
        val visible = appRulesVisibleApps(apps, "", AppFilter.ALL, AppSort.LABEL_ASC, draft)
        assertEquals(listOf("pkg.c", "pkg.a", "pkg.b"), visible.map { it.packageName })

        val userOnly = appRulesVisibleApps(apps, "", AppFilter.USER, AppSort.LABEL_ASC, draft)
        assertEquals(listOf("pkg.a"), userOnly.map { it.packageName })

        val configuredOnly = appRulesVisibleApps(apps, "", AppFilter.SELECTED, AppSort.LABEL_ASC, draft)
        assertEquals(listOf("pkg.c"), configuredOnly.map { it.packageName })

        val searched = appRulesVisibleApps(apps, "gam", AppFilter.ALL, AppSort.LABEL_ASC, draft)
        assertEquals(listOf("pkg.c"), searched.map { it.packageName })
    }

    @Test
    fun storeDefaultsFallbacksAndOverlapCleanup() {
        reset()
        val store = PrefsAppRulesStore(context)
        assertEquals("USER", store.appAllowlistFilterRaw())
        assertEquals("LABEL_ASC", store.appAllowlistSortRaw())
        assertEquals("USER", store.filterRaw(AppRulesSelectionKind.BLOCKED))
        assertEquals("LABEL_ASC", store.sortRaw(AppRulesSelectionKind.EXCLUDED))

        val prefs = context.getSharedPreferences(APP_RULES_UI_PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("excluded_apps_filter", "SYSTEM")
            .putString("excluded_apps_sort", "LABEL_DESC")
            .commit()
        assertEquals("SYSTEM", store.filterRaw(AppRulesSelectionKind.BLOCKED))
        assertEquals("LABEL_ASC", store.sortRaw(AppRulesSelectionKind.BLOCKED))
        assertEquals("LABEL_DESC", store.sortRaw(AppRulesSelectionKind.EXCLUDED))

        store.writeRules(AppRulesSettings(true, mapOf("pkg.a" to setOf("api.example.com"))))
        prefs.edit()
            .putStringSet("excluded_app_packages", setOf("pkg.a", "pkg.b"))
            .putStringSet("http_inspection_app_packages", setOf("pkg.a", "pkg.c"))
            .putBoolean("http_inspection_enabled", true)
            .commit()
        store.saveBlocked(setOf("pkg.a"), true)

        val rules = store.readRules()
        assertTrue(rules.master)
        assertTrue(rules.rules.isEmpty())
        assertEquals(setOf("pkg.b"), store.readSelection(AppRulesSelectionKind.EXCLUDED).packages)
        assertEquals(setOf("pkg.c"), prefs.getStringSet("http_inspection_app_packages", emptySet()))
        assertTrue(prefs.getBoolean("http_inspection_enabled", false))
        assertTrue(store.readSelection(AppRulesSelectionKind.BLOCKED).enabled)
    }

    @Test
    fun payloadParsesTemplatesAndDefaults() {
        val fallback = AppRulesUiState.fromPayload(null)
        assertEquals("应用规则", fallback.strings.titleMain)
        assertEquals("pkg.x · 2 个放行域名", fallback.strings.allowCount("pkg.x", 2))
        assertEquals("已配置 2 个应用 · 放行 3 个域名", fallback.strings.configuredSummary(2, 3))
        assertEquals("已添加白名单规则", fallback.strings.ruleAdded(fallback.strings.ruleKindAllow))

        val state = AppRulesUiState.fromPayload(
            mapOf(
                "initialScreen" to "blockedApps",
                "titleMain" to "应用规则+",
                "allowCount" to "{package} / {count}",
                "scopedCount" to "scope({count})",
                "textScale" to 1.2,
                "showBack" to true,
            ),
        )
        assertEquals("blockedApps", state.initialScreen)
        assertEquals("应用规则+", state.strings.titleMain)
        assertEquals("pkg.x / 2", state.strings.allowCount("pkg.x", 2))
        assertEquals("scope(4)", state.strings.scopedCount(4))
        assertEquals("排除应用", state.strings.titleExcluded)
        assertEquals(1.2f, state.textScale)
        assertTrue(state.showBack)
    }
}
