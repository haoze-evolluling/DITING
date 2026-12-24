package com.haoze.diting.modepages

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
class ModePagesStateTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun modeSelectDefaultsAndPayloadParsing() {
        val fallback = ModeSelectUiState.fromPayload(null)
        assertEquals("选择工作模式", fallback.strings.title)
        assertEquals("继续", fallback.strings.continueLabel)
        assertTrue(fallback.modes.isEmpty())

        val payload = mapOf(
            "title" to "Choose mode",
            "continueLabel" to "Continue",
            "modes" to """
                [
                  {
                    "key": "normal",
                    "title": "Normal",
                    "badge": "Recommended",
                    "summary": "All traffic",
                    "glyph": "stack2",
                    "features": [
                      {"glyph": "shieldLock", "title": "Tunnel", "detail": "Rust"}
                    ]
                  }
                ]
            """.trimIndent(),
            "onboardingPayload" to "{\"title\":\"Guide\"}",
        )
        val state = ModeSelectUiState.fromPayload(payload)
        assertEquals("Choose mode", state.strings.title)
        assertEquals("Continue", state.strings.continueLabel)
        assertEquals(1, state.modes.size)
        val mode = state.modes.single()
        assertEquals("normal", mode.key)
        assertEquals("Normal", mode.title)
        assertEquals("Recommended", mode.badge)
        assertEquals("stack2", mode.glyphName)
        assertEquals(1, mode.features.size)
        assertEquals("Tunnel", mode.features.single().title)
        assertEquals("{\"title\":\"Guide\"}", state.onboardingPayload)
    }

    @Test
    fun malformedModeJsonFallsBackToEmptyList() {
        val state = ModeSelectUiState.fromPayload(mapOf("modes" to "not json"))
        assertTrue(state.modes.isEmpty())
    }

    @Test
    fun onboardingPayloadParsesModesAndStrings() {
        val state = ModeOnboardingUiState.fromPayload(
            mapOf(
                "title" to "Guide",
                "skip" to "Skip",
                "permGrantedCountTemplate" to "{granted}/{total} granted",
                "modes" to """
                    [
                      {
                        "key": "express",
                        "title": "Express",
                        "chosenTitle": "You chose Express",
                        "summary": "DNS only",
                        "glyph": "bolt",
                        "tips": ["One", "Two", "Three"],
                        "vpnBody": "DNS tunnel",
                        "hasVpn": true
                      }
                    ]
                """.trimIndent(),
            ),
        )
        assertEquals("Guide", state.strings.title)
        assertEquals("Skip", state.strings.skip)
        assertEquals("{granted}/{total} granted", state.strings.permGrantedCountTemplate)
        val mode = state.modeData("express")
        assertEquals("You chose Express", mode.chosenTitle)
        assertEquals("bolt", mode.glyphName)
        assertEquals(listOf("One", "Two", "Three"), mode.tips)
        assertEquals("DNS tunnel", mode.vpnBody)
        assertTrue(mode.hasVpn)
        assertEquals("normal", state.modeData("missing").key)
    }

    @Test
    fun modePrefsReadAndWriteDitingSettings() {
        val prefs = context.getSharedPreferences(MODE_PREFS, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        ModePrefs.setWorkMode(context, "express")
        ModePrefs.setWorkModeSelected(context, true)
        ModePrefs.setOnboardingCompleted(context, true)
        assertEquals("express", ModePrefs.workMode(context))
        assertTrue(ModePrefs.isOnboardingCompleted(context))
        assertEquals(true, prefs.getBoolean(KEY_WORK_MODE_SELECTED, false))
        ModePrefs.setOnboardingCompleted(context, false)
        assertFalse(ModePrefs.isOnboardingCompleted(context))
    }

    @Test
    fun bridgeAndChannelContract() {
        assertEquals("com.haoze.diting/mode_pages", ModePagesBridge.CHANNEL)
        assertEquals("openModeSelect", ModePagesBridge.METHOD_OPEN_MODE_SELECT)
        assertEquals("openModeOnboarding", ModePagesBridge.METHOD_OPEN_MODE_ONBOARDING)
    }

    @Test
    fun permissionStatesIncludeAllFourPermissions() {
        val states = ModePermissions.readStates(context)
        assertEquals(ModePermission.values().toSet(), states.keys)
        assertTrue(states.containsKey(ModePermission.VPN))
        assertTrue(states.containsKey(ModePermission.NOTIFICATION))
        assertTrue(states.containsKey(ModePermission.APP_LIST))
        assertTrue(states.containsKey(ModePermission.BATTERY))
        assertEquals(
            ModePermissions.PERMISSION_POST_NOTIFICATIONS,
            "android.permission.POST_NOTIFICATIONS",
        )
        assertEquals(
            ModePermissions.PERMISSION_GET_INSTALLED_APPS,
            "com.android.permission.GET_INSTALLED_APPS",
        )
    }
}
