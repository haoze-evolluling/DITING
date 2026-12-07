package com.haoze.diting.log

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AutoCleanupSettingsTest {
    @Test
    fun `defaults enable logs and traffic but leave sensitive files off`() {
        val settings = AutoCleanupSettings.defaults(
            logKeepDays = 14,
            trafficKeepDays = 60,
        )
        val dns = settings.policy(AutoCleanupCategory.dnsLogs)
        assertEquals(14, dns.keepDays)
        assertTrue(dns.enabled)
        assertEquals(60, settings.policy(AutoCleanupCategory.trafficStats).keepDays)
        assertFalse(settings.policy(AutoCleanupCategory.runtimeLogs).enabled)
        assertFalse(settings.policy(AutoCleanupCategory.crashLogs).enabled)
        assertFalse(settings.policy(AutoCleanupCategory.dnsCache).enabled)
    }

    @Test
    fun `stored values are clamped and missing categories fall back`() {
        val raw = """
            {"version":1,"categories":{
              "dnsLogs":{
                "enabled":true,"intervalDays":0,"timeMinutes":-5,
                "useDays":true,"keepDays":999,"useMaxRows":true,"maxRows":0
              }
            }}
        """.trimIndent()
        val parsed = AutoCleanupSettings.parse(raw, logDays = 9, trafficDays = 40)
        assertNotNull(parsed)
        val settings = parsed!!
        val dns = settings.policy(AutoCleanupCategory.dnsLogs)
        assertEquals(1, dns.intervalDays)
        assertEquals(0, dns.timeMinutes)
        assertEquals(365, dns.keepDays)
        assertEquals(1, dns.maxRows)
        assertEquals(9, settings.policy(AutoCleanupCategory.httpLogs).keepDays)
        assertEquals(40, settings.policy(AutoCleanupCategory.trafficStats).keepDays)
    }

    @Test
    fun `load migrates the legacy retention keys`() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(AutoCleanupSettings.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt("log_retention_days", 12)
            .putInt("traffic_stats_retention_days", 45)
            .commit()

        val settings = AutoCleanupSettings.load(context)
        assertEquals(12, settings.policy(AutoCleanupCategory.dnsLogs).keepDays)
        assertEquals(45, settings.policy(AutoCleanupCategory.trafficStats).keepDays)
    }
}
