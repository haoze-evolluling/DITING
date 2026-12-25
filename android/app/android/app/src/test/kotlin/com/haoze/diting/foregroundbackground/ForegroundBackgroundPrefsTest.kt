package com.haoze.diting.foregroundbackground

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.networkpages.EXPRESS_PREFS
import com.haoze.diting.networkpages.UI_PREFS
import com.haoze.diting.networkpages.WORK_MODE_PREFS
import com.haoze.diting.vpn.Ipv6Mode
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
class ForegroundBackgroundPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun reset() {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(EXPRESS_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun defaultsAndSettersMatchFlutter() {
        reset()
        val store = PrefsForegroundBehaviorStore(context)
        val initial = store.read()
        assertTrue(initial.tunnelMode)
        assertFalse(initial.autoStartOnBoot)
        assertFalse(initial.autoStartOnLaunch)
        assertTrue(initial.vpnWatchdog)
        assertFalse(initial.hideFromRecents)
        assertTrue(initial.bypassLan)
        assertEquals(Ipv6Mode.IPV4, initial.ipv6Mode)
        assertTrue(initial.routeAddress.isEmpty())
        assertTrue(initial.routeExcludeAddress.isEmpty())

        store.setAutoStartOnBoot(true)
        store.setAutoStartOnLaunch(true)
        store.setVpnWatchdog(false)
        store.setHideFromRecents(true)
        store.setBypassLan(false)
        store.setIpv6Mode(Ipv6Mode.AUTO)
        store.setRouteAddress(listOf("10.0.0.0/8", " 172.16.0.0/12 ", "10.0.0.0/8", ""))
        store.setRouteExcludeAddress(listOf("192.168.0.0/16"))

        val next = store.read()
        assertTrue(next.autoStartOnBoot)
        assertTrue(next.autoStartOnLaunch)
        assertFalse(next.vpnWatchdog)
        assertTrue(next.hideFromRecents)
        assertFalse(next.bypassLan)
        assertEquals(Ipv6Mode.AUTO, next.ipv6Mode)
        assertEquals(listOf("10.0.0.0/8", "172.16.0.0/12"), next.routeAddress)
        assertEquals(listOf("192.168.0.0/16"), next.routeExcludeAddress)

        val ui = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        assertEquals("auto", ui.getString(KEY_IPV6_MODE, null))
        assertEquals(setOf("10.0.0.0/8", "172.16.0.0/12"), ui.getStringSet(KEY_VPN_ROUTE_ADDRESS, emptySet()))
    }

    @Test
    fun workModeMapsDatasetContainerAndTunnelVisibility() {
        reset()
        val store = PrefsForegroundBehaviorStore(context)
        context.getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE).edit()
            .putString("app_work_mode", "express").commit()
        store.setIpv6Mode(Ipv6Mode.IPV6)
        assertFalse(store.read().tunnelMode)
        assertEquals(
            "ipv6",
            context.getSharedPreferences(EXPRESS_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_IPV6_MODE, null),
        )
        assertEquals(Ipv6Mode.IPV6, store.read().ipv6Mode)
    }

    @Test
    fun cidrValidationMatchesFlutterRules() {
        listOf(
            "10.0.0.0/8",
            "192.168.1.0/24",
            "0.0.0.0/0",
            "255.255.255.255/32",
            "2001:db8::/32",
            "::/0",
            "::1/128",
            " 10.0.0.0/8 ",
        ).forEach { assertTrue(it, isCidrText(it)) }

        listOf(
            "",
            "10.0.0.0",
            "10.0.0.0/33",
            "10.0.0.0/08",
            "10.0.0.0/-1",
            "10.0.0.0/",
            "10.0.0.0/8/9",
            "10.0.0/8",
            "01.0.0.0/8",
            "256.0.0.0/8",
            "2001:db8::/129",
            "fe80::1%wlan0/64",
            "2001:db8:: /32",
            "example.com/24",
            "2001:db8::/032",
        ).forEach { assertFalse(it, isCidrText(it)) }
    }

    @Test
    fun payloadParsesStringsAndInitialScreen() {
        val fallback = ForegroundBackgroundUiState.fromPayload(null)
        assertEquals("前后台行为", fallback.strings.title)
        assertEquals("已添加 3 条", fallback.strings.routeCidrCount(3))

        val state = ForegroundBackgroundUiState.fromPayload(
            mapOf(
                "initialScreen" to "routeInclude",
                "title" to "FG",
                "routeCidrCountTemplate" to "{count} added",
                "routeIncludeTitle" to "Custom",
                "textScale" to 1.2,
                "showBack" to true,
            ),
        )
        assertEquals("routeInclude", state.initialScreen)
        assertEquals("FG", state.strings.title)
        assertEquals("2 added", state.strings.routeCidrCount(2))
        assertEquals("Custom", state.strings.routeIncludeTitle)
        assertEquals("后台隐藏", state.strings.hideFromRecents)
        assertEquals(1.2f, state.textScale)
        assertTrue(state.showBack)
    }

    @Test
    fun bridgeContract() {
        assertEquals("com.haoze.diting/foreground_background", ForegroundBackgroundBridge.CHANNEL)
        assertEquals("open", ForegroundBackgroundBridge.METHOD_OPEN)
    }
}
