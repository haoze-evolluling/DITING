package com.haoze.diting.httpsinspection

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 直接读写 `dns_vpn_prefs` 与数据集容器中的 HTTPS 检查配置。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HttpsInspectionPrefsTest {
    private lateinit var context: Context
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var store: PrefsHttpsInspectionStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("dns_vpn_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("diting_settings", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("diting_express_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("diting_server_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = context.getSharedPreferences("dns_vpn_prefs", Context.MODE_PRIVATE)
        store = PrefsHttpsInspectionStore(context)
    }

    @Test
    fun defaultsMatchTheFlutterSettingsModel() {
        val settings = store.read()
        assertFalse(settings.httpInspectionEnabled)
        assertTrue(settings.packages.isEmpty())
        assertTrue(settings.bypassRules.isEmpty())
        assertTrue(settings.hostScopeRules.isEmpty())
        assertEquals("USER", settings.filterRaw)
        assertEquals("LABEL_ASC", settings.sortRaw)
        assertFalse(settings.http3Enabled)
        assertFalse(settings.encryptedDnsBlockingEnabled)
        assertTrue(settings.addressRulesEnabled)
        assertTrue(settings.domainRulesEnabled)
        assertFalse(settings.inspectionReady)
        assertEquals("", settings.caBackend)
    }

    @Test
    fun appsAndToggleWriteBackToPrefs() {
        store.setHttpInspectionApps(setOf("com.b", " ", " com.a "), true)
        val settings = store.read()
        assertTrue(settings.httpInspectionEnabled)
        assertEquals(setOf("com.b", " com.a "), settings.packages)
        store.writeHttpInspectionPackages(setOf("com.c"))
        assertTrue(store.read().httpInspectionEnabled)
        assertEquals(setOf("com.c"), store.read().packages)
    }

    @Test
    fun writingPackagesRemovesThemFromExclusionListsAndAllowlist() {
        prefs.edit()
            .putStringSet("excluded_app_packages", setOf("com.a", "com.b"))
            .putStringSet("blocked_app_packages", setOf("com.a", "com.c"))
            .putString(
                "app_allowlist_rules_json",
                """{"com.a":["a.com"],"com.b":["b.com"],"bad":[]}""",
            )
            .commit()
        store.writeHttpInspectionPackages(setOf("com.a", "", "  "))
        assertEquals(setOf("com.a"), store.read().packages)
        assertEquals(setOf("com.b"), prefs.getStringSet("excluded_app_packages", emptySet()))
        assertEquals(setOf("com.c"), prefs.getStringSet("blocked_app_packages", emptySet()))
        val allowlist = prefs.getString("app_allowlist_rules_json", "")!!
        assertFalse(allowlist.contains("com.a"))
        assertTrue(allowlist.contains("com.b"))
    }

    @Test
    fun legacyJsonStringSetIsAccepted() {
        prefs.edit()
            .putString("http_inspection_app_packages", """["com.a","","com.b"]""")
            .commit()
        assertEquals(setOf("com.a", "com.b"), store.read().packages)
    }

    @Test
    fun filterAndSortPersistWithLegacyFallback() {
        prefs.edit().putString("excluded_apps_filter", "SYSTEM").commit()
        assertEquals("SYSTEM", store.read().filterRaw)
        store.setFilterRaw("ALL")
        assertEquals("ALL", store.read().filterRaw)
        store.setSortRaw("PACKAGE_DESC")
        assertEquals("PACKAGE_DESC", store.read().sortRaw)
    }

    @Test
    fun hostScopeRulesAreTrimmedDedupedAndRenderedPerLine() {
        assertEquals(
            listOf("a.com", "!b.com"),
            PrefsHttpsInspectionStore.parseHostScope(" a.com \n\n!b.com\r\n"),
        )
        store.setHostScopeRules(listOf(" a.com ", "", "!b.com", "a.com", "*.c.com"))
        assertEquals(listOf("a.com", "!b.com", "*.c.com"), store.read().hostScopeRules)
        assertEquals("a.com\n!b.com\n*.c.com", prefs.getString("https_host_scope", null))
    }

    @Test
    fun bypassRulesAreTrimmedIntoASet() {
        store.setBypassRules(setOf(" example.com ", "", " ").filter { true }.toSet())
        assertEquals(setOf("example.com"), store.read().bypassRules)
    }

    @Test
    fun advancedTogglesAndReadinessWriteTheirOwnKeys() {
        store.setHttpInspectionToggles(http3 = true, encryptedDns = true, addressRules = false)
        val settings = store.read()
        assertTrue(settings.http3Enabled)
        assertTrue(settings.encryptedDnsBlockingEnabled)
        assertFalse(settings.addressRulesEnabled)

        store.setHttpsInspectionReady(true)
        assertEquals("go-v1", prefs.getString("https_inspection_ca_backend", null))
        assertTrue(store.read().inspectionReady)
        store.setHttpsInspectionReady(false)
        assertEquals("", prefs.getString("https_inspection_ca_backend", null))
        assertFalse(store.read().inspectionReady)
    }

    @Test
    fun readinessRequiresTheCurrentCaBackend() {
        prefs.edit()
            .putBoolean("https_inspection_ready", true)
            .putString("https_inspection_ca_backend", "old")
            .commit()
        val settings = store.read()
        assertFalse(settings.inspectionReady)
        assertEquals("old", settings.caBackend)
    }

    @Test
    fun domainRulesEnabledUsesTheActiveDatasetContainer() {
        assertEquals(true, store.read().domainRulesEnabled)
        store.setDomainRulesEnabled(false)
        assertFalse(store.read().domainRulesEnabled)
        assertFalse(prefs.getBoolean("domain_rules_enabled", true))

        context.getSharedPreferences("diting_settings", Context.MODE_PRIVATE)
            .edit().putString("app_work_mode", "express").commit()
        val express = PrefsHttpsInspectionStore(context)
        express.setDomainRulesEnabled(false)
        assertFalse(
            context.getSharedPreferences("diting_express_prefs", Context.MODE_PRIVATE)
                .getBoolean("domain_rules_enabled", true),
        )
        assertFalse(express.read().domainRulesEnabled)
        express.setDomainRulesEnabled(true)
        assertTrue(express.read().domainRulesEnabled)

        context.getSharedPreferences("diting_settings", Context.MODE_PRIVATE)
            .edit().putString("app_work_mode", "server").commit()
        val server = PrefsHttpsInspectionStore(context)
        server.setDomainRulesEnabled(false)
        assertFalse(
            context.getSharedPreferences("diting_server_prefs", Context.MODE_PRIVATE)
                .getBoolean("domain_rules_enabled", true),
        )
    }
}
