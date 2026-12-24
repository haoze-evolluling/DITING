package com.haoze.diting.hiddenfeatures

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
class HiddenFeaturesPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val uiPrefs get() = context.getSharedPreferences(HIDDEN_FEATURES_PREFS, Context.MODE_PRIVATE)
    private val modePrefs get() = context.getSharedPreferences("diting_settings", Context.MODE_PRIVATE)

    private fun setMode(value: String) {
        modePrefs.edit().putString("app_work_mode", value).commit()
    }

    @Test
    fun normalModeReadsAndWritesNormalKey() {
        setMode("normal")
        val store = PrefsHiddenFeaturesStore(context, setOf("flow_view", "logs"))
        assertTrue(store.read().isEmpty())
        assertEquals(setOf("appearance"), store.setVisible("appearance", false))
        assertEquals(setOf("appearance"), uiPrefs.getStringSet(KEY_HIDDEN_FEATURES, null))
        assertEquals(null, uiPrefs.getStringSet(KEY_HIDDEN_FEATURES_SIMPLE, null))
        assertFalse(uiPrefs.getBoolean(KEY_SIMPLE_SEEDED, false))
        assertEquals(emptySet<String>(), store.setVisible("appearance", true))
        assertTrue(store.read().isEmpty())
        assertEquals(setOf("logs"), store.setVisible("logs", false))
        assertEquals(setOf("logs"), uiPrefs.getStringSet(KEY_HIDDEN_FEATURES, null))
    }

    @Test
    fun expressModeSeedsDefaultsOnceAndMergesStored() {
        setMode("express")
        uiPrefs.edit().putStringSet(KEY_HIDDEN_FEATURES_SIMPLE, setOf("appearance")).commit()
        val seed = setOf("flow_view", "logs")
        val store = PrefsHiddenFeaturesStore(context, seed)
        assertEquals(setOf("appearance", "flow_view", "logs"), store.read())
        assertTrue(uiPrefs.getBoolean(KEY_SIMPLE_SEEDED, false))
        assertEquals(setOf("appearance", "flow_view", "logs"), uiPrefs.getStringSet(KEY_HIDDEN_FEATURES_SIMPLE, null))

        assertEquals(emptySet<String>(), store.resetAll())
        assertTrue(store.read().isEmpty())
        // 迁移标记已置位：重建 store 不应再次写入默认隐藏项。
        val reopened = PrefsHiddenFeaturesStore(context, seed)
        assertTrue(reopened.read().isEmpty())
        assertTrue(uiPrefs.getStringSet(KEY_HIDDEN_FEATURES_SIMPLE, null)?.isEmpty() == true)
    }

    @Test
    fun serverModeUsesNormalKey() {
        setMode("server")
        val store = PrefsHiddenFeaturesStore(context, setOf("flow_view"))
        store.setVisible("server_settings", false)
        assertEquals(setOf("server_settings"), uiPrefs.getStringSet(KEY_HIDDEN_FEATURES, null))
        assertFalse(uiPrefs.getBoolean(KEY_SIMPLE_SEEDED, false))
    }
}
