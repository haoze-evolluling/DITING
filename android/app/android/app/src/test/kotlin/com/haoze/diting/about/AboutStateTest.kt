package com.haoze.diting.about

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AboutStateTest {
    @Test
    fun emptyPayloadGivesFlutterDefaults() {
        val state = AboutUiState.fromPayload(null)
        assertEquals("关于", state.strings.titleAbout)
        assertEquals("赞助", state.strings.titleSponsor)
        assertEquals("开源项目致谢", state.strings.titleCredits)
        assertEquals("更新设置", state.strings.titleUpdateSettings)
        assertEquals("免责声明", state.strings.titleDisclaimer)
        assertEquals("赞助者名单", state.strings.titleSponsorList)
        assertEquals("请作者喝杯蜜雪 🧋", state.strings.sponsorBuyDrink)
        assertEquals("main", state.initialScreen)
        assertEquals("idle", state.update.stage)
        assertTrue(state.disclaimerTerms.isEmpty())
    }

    @Test
    fun payloadOverridesStringsUrlsAndUpdateState() {
        val payload = mapOf(
            "titleAbout" to "About",
            "titleSponsor" to "Sponsor",
            "tagline" to "A local DNS tool",
            "version" to "2.10.1",
            "userAgent" to "DITING-Test",
            "initialScreen" to "sponsorList",
            "projectRepositoryUrl" to "https://example.com/project",
            "qqGroupUri" to "https://example.com/qq",
            "sponsorReadmeUrl" to "https://example.com/sponsor",
            "flClashRepositoryUrl" to "https://example.com/flclash",
            "blockAdsRepositoryUrl" to "https://example.com/blockads",
            "bettboxRepositoryUrl" to "https://example.com/bettbox",
            "stage" to "downloading",
            "progress" to 0.42,
            "infoVersion" to "2.11.0",
            "currentVersion" to "2.10.1",
            "error" to "rate limited",
            "apkPath" to "/tmp/app.apk",
            "disclaimerTermsJson" to """[{"title":"一、总则","content":"正文"},{"title":"","content":""}]""",
        )
        val state = AboutUiState.fromPayload(payload)
        assertEquals("About", state.strings.titleAbout)
        assertEquals("Sponsor", state.strings.titleSponsor)
        assertEquals("A local DNS tool", state.strings.tagline)
        assertEquals("2.10.1", state.version)
        assertEquals("DITING-Test", state.userAgent)
        assertEquals("sponsorList", state.initialScreen)
        assertEquals("https://example.com/project", state.projectRepositoryUrl)
        assertEquals("https://example.com/qq", state.qqGroupUri)
        assertEquals("https://example.com/sponsor", state.sponsorReadmeUrl)
        assertEquals("https://example.com/flclash", state.flClashRepositoryUrl)
        assertEquals("https://example.com/blockads", state.blockAdsRepositoryUrl)
        assertEquals("https://example.com/bettbox", state.bettboxRepositoryUrl)
        assertEquals("downloading", state.update.stage)
        assertEquals(0.42f, state.update.progress)
        assertEquals("2.11.0", state.update.infoVersion)
        assertEquals("2.10.1", state.update.currentVersion)
        assertEquals("rate limited", state.update.error)
        assertEquals("/tmp/app.apk", state.update.apkPath)
        assertEquals(listOf(AboutDisclaimerTerm("一、总则", "正文")), state.disclaimerTerms)
    }

    @Test
    fun invalidDisclaimerTermsFallBackToEmptyList() {
        val state = AboutUiState.fromPayload(mapOf("disclaimerTermsJson" to "not-json"))
        assertTrue(state.disclaimerTerms.isEmpty())
    }

    @Test
    fun updateStateFromMapUsesSafeDefaults() {
        val state = AboutUpdateState.fromMap(null)
        assertEquals("idle", state.stage)
        assertEquals(0f, state.progress)
        assertFalse(state.isBusy)
        assertFalse(state.infoAvailable)

        val busy = AboutUpdateState.fromMap(mapOf("stage" to "checking"))
        assertTrue(busy.isBusy)

        val downloading = AboutUpdateState.fromMap(mapOf("stage" to "downloading", "progress" to 1L))
        assertTrue(downloading.isBusy)
        assertEquals(1f, downloading.progress)
    }

    @Test
    fun bridgeContractConstantsMatchFlutterSide() {
        assertEquals("com.haoze.diting/about", AboutBridge.CHANNEL)
        assertEquals("open", AboutBridge.METHOD_OPEN)
        assertEquals("updateState", AboutBridge.METHOD_UPDATE_STATE)
        assertEquals("checkUpdate", AboutBridge.METHOD_CHECK_UPDATE)
        assertEquals("downloadUpdate", AboutBridge.METHOD_DOWNLOAD_UPDATE)
        assertEquals("installUpdate", AboutBridge.METHOD_INSTALL_UPDATE)
    }

    @Test
    fun prefsReadWriteAutoUpdateInvertsDisableFlag() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("dns_vpn_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        assertFalse(AboutPrefs.readAutoUpdate(context))
        AboutPrefs.writeAutoUpdate(context, true)
        assertTrue(AboutPrefs.readAutoUpdate(context))
        assertEquals(
            false,
            prefs.getBoolean("disable_startup_update_check", true),
        )
        AboutPrefs.writeAutoUpdate(context, false)
        assertFalse(AboutPrefs.readAutoUpdate(context))
        assertEquals(
            true,
            prefs.getBoolean("disable_startup_update_check", false),
        )
    }
}
