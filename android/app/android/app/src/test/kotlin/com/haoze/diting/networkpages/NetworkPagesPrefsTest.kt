package com.haoze.diting.networkpages

import android.content.Context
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
class NetworkPagesPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun rateLimitStoreDefaultsAndClamps() {
        val store = PrefsRateLimitStore(context)
        assertEquals(RateLimitSettings(false, 50, 100), store.read())

        store.setEnabled(true)
        store.setRate(5000)
        store.setBurst(1)
        assertEquals(RateLimitSettings(true, 1000, 10), store.read())
        store.setRate(1)
        store.setBurst(99999)
        assertEquals(RateLimitSettings(true, 5, 2000), store.read())
    }

    @Test
    fun privacyStorePersistsBothKeys() {
        val store = PrefsPrivacyStore(context)
        assertEquals(PrivacySettings(false, false), store.read())
        store.setBlockHttpsSvcb(true)
        store.setRebindingProtection(true)
        assertEquals(PrivacySettings(true, true), store.read())
    }

    @Test
    fun workModeMapsDatasetContainerAndRunningState() {
        context.getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE)
            .edit().putString("app_work_mode", "normal").commit()
        assertEquals(UI_PREFS, WorkModePrefs.datasetContainer(context))
        assertFalse(WorkModePrefs.isExpress(context))

        context.getSharedPreferences(RUNTIME_STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("vpn_running", true).commit()
        assertTrue(WorkModePrefs.isRunning(context, express = false))

        context.getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE)
            .edit().putString("app_work_mode", "express").commit()
        assertEquals(EXPRESS_PREFS, WorkModePrefs.datasetContainer(context))
        assertTrue(WorkModePrefs.isExpress(context))
        assertFalse(WorkModePrefs.isRunning(context, express = true))
    }

    @Test
    fun packerUsesPrefsAndPresetRows() {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RATE_LIMIT_ENABLED, true)
            .putInt(KEY_RATE_LIMIT_RATE, 80)
            .putInt(KEY_RATE_LIMIT_BURST, 160)
            .putBoolean(KEY_BLOCK_HTTPS_SVCB, true)
            .commit()
        context.getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE).edit()
            .putString("app_work_mode", "normal")
            .commit()
        val dataset = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        val ui = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        val packed = DnsConfigPacker(
            dataset,
            ui,
            listOf(PresetProvider("p1", "Ali", "DOH", "https://a", "", 853)),
            listOf(PresetBootstrap("b1", "Ali", "1.1.1.1")),
        ).pack()
        val text = String(packed, Charsets.ISO_8859_1)
        assertTrue(text.contains("single"))
        assertTrue(text.contains("preset_alidns_dns"))
        assertTrue(text.contains("p1"))
        assertTrue(text.contains("b1"))
        // flags: bootstrap(1)+cache(2)+dynamic(0x10)+blockHttps(0x20) = 0x33
        assertEquals(0x33, packed[0].toInt() and 0xFF)
        // connection flags: enabled
        assertEquals(0x01, packed[1].toInt() and 0xFF)
    }

    @Test
    fun runningNotificationTextMatchesFlutter() {
        val strings = NotificationStrings(
            modeSingle = "单一服务",
            modeSmart = "智能选择",
            modeParallel = "最快响应",
            modeBackup = "依次尝试",
            runningModeTemplate = "运行中 · [{mode}] {count} 个服务商",
            runningProviderTemplate = "运行中 · {name}",
            stateRunning = "运行中",
        )
        val providers = listOf(
            DnsProviderRow("a", "阿里云", "DNS", "", "223.5.5.5", 53),
            DnsProviderRow("b", "腾讯", "DNS", "", "119.29.29.29", 53),
        )
        assertEquals(
            "运行中 · [智能选择] 2 个服务商",
            runningNotificationText(
                DnsConfigResult("smart_prediction", "{}", providers),
                strings,
            ),
        )
        assertEquals(
            "运行中 · 阿里云",
            runningNotificationText(DnsConfigResult("single", "{}", providers.take(1)), strings),
        )
        assertEquals(
            "运行中",
            runningNotificationText(DnsConfigResult("single", "{}", emptyList()), strings),
        )
    }
}
