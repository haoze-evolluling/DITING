package com.haoze.diting.appearance

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class AppearanceStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: AppearanceStore

    private val strings = mapOf(
        "taglineRunning" to "running",
        "taglineStopped" to "stopped",
        "fontSystemDefault" to "System",
        "notificationStatTotal" to "Total",
        "logPassed" to "Passed",
        "logFiltered" to "Filtered",
        "commonFailed" to "Failed",
        "logCacheHits" to "Cached",
        "commonRewrite" to "Rewritten",
        "notificationStatSpeed" to "Speed",
    )

    @Before
    fun setUp() {
        context.getSharedPreferences(APPEARANCE_UI_CONTAINER, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(APPEARANCE_NOTIFICATION_CONTAINER, Context.MODE_PRIVATE).edit().clear().commit()
        store = AppearanceStore(context)
    }

    @Test
    fun defaultsMatchFlutterSettings() {
        val data = store.load(strings)
        assertEquals(AppThemeMode.SYSTEM, data.themeMode)
        assertNull(data.selectedColor)
        assertEquals(DEFAULT_THEME_COLORS, data.themeColors)
        assertFalse(data.pureBlack)
        assertEquals(1f, data.textScale, 0f)
        assertEquals(BottomBarStyle.FLOATING, data.bottomBarStyle)
        assertEquals(TabTransition.SLIDE, data.tabTransition)
        assertEquals(LiquidGlassMode.NONE, data.liquidGlass)
        assertTrue(data.hapticEnabled)
        assertEquals("default", data.launcherIconStyle)
        assertEquals(1f, data.homeOpacityPowerButton, 0f)
        assertEquals(1f, data.homeOpacityPoem, 0f)
        assertEquals("running", data.homeSentenceRunning)
        assertEquals("stopped", data.homeSentenceStopped)
        assertEquals(BottomBarDestination.DEFAULT_IDS, data.bottomBarIds)
        assertTrue(data.notificationPersistent)
        assertTrue(data.notificationStats.isEmpty())
        assertEquals("", data.notificationRunningText)
        assertEquals("", data.notificationStoppedText)
        assertFalse(data.wallpaper.enabled)
        assertNull(data.fontFamily)
        assertTrue(data.importedFonts.isEmpty())
        assertTrue(data.isThemeColorDefault())
    }

    @Test
    fun appearancePrefsRoundTripAndSanitize() {
        store.setThemeMode(AppThemeMode.DARK)
        store.selectColor(0xFF1976D2.toInt())
        assertFalse(store.addColor(0xFF1976D2.toInt()))
        assertTrue(store.addColor(0xFF123456.toInt()))
        store.setPureBlack(true)
        store.setTextScale(9f)
        store.setBottomBarStyle(BottomBarStyle.DOCKED)
        store.setTabTransition(TabTransition.SCALE)
        store.setLiquidGlass(LiquidGlassMode.ULTRA)
        store.setHaptic(false)
        store.setLauncherIcon("adguard")
        store.setHomeOpacity(true, 0.01f)
        store.setHomeOpacity(false, 2f)
        store.setHomeSentence(running = "r", stopped = "s")

        val data = store.load(strings)
        assertEquals(AppThemeMode.DARK, data.themeMode)
        assertEquals(0xFF1976D2.toInt(), data.selectedColor)
        assertTrue(data.themeColors.contains(0xFF123456.toInt()))
        assertTrue(data.pureBlack)
        assertEquals(1.4f, data.textScale, 0f)
        assertEquals(BottomBarStyle.DOCKED, data.bottomBarStyle)
        assertEquals(TabTransition.SCALE, data.tabTransition)
        assertEquals(LiquidGlassMode.ULTRA, data.liquidGlass)
        assertFalse(data.hapticEnabled)
        assertEquals("adguard", data.launcherIconStyle)
        assertEquals(0.1f, data.homeOpacityPowerButton, 0f)
        assertEquals(1f, data.homeOpacityPoem, 0f)
        assertEquals("r", data.homeSentenceRunning)
        assertEquals("s", data.homeSentenceStopped)

        store.removeColor(0xFF1976D2.toInt())
        val removed = store.load(strings)
        assertNull(removed.selectedColor)
        assertFalse(removed.themeColors.contains(0xFF1976D2.toInt()))

        store.resetColors()
        assertTrue(store.load(strings).isThemeColorDefault())
    }

    @Test
    fun bottomBarIdsRequireTwoValidDistinctItems() {
        store.saveBottomBarIds(listOf("home", "invalid", "home"))
        assertEquals(BottomBarDestination.DEFAULT_IDS, store.load(strings).bottomBarIds)

        store.saveBottomBarIds(listOf("home", "settings", "settings", "bogus", "network_tools"))
        val ids = store.load(strings).bottomBarIds
        assertEquals(listOf("home", "settings", "network_tools"), ids)
    }

    @Test
    fun notificationSettingsRoundTrip() {
        store.setNotificationPersistent(false)
        store.saveNotificationStats(
            listOf(NotificationStatItem.SPEED, NotificationStatItem.TOTAL, NotificationStatItem.PASSED),
            strings,
        )
        store.setNotificationTexts(running = "a", stopped = "b")

        val data = store.load(strings)
        assertFalse(data.notificationPersistent)
        assertEquals(
            listOf(NotificationStatItem.SPEED, NotificationStatItem.TOTAL, NotificationStatItem.PASSED),
            data.notificationStats,
        )
        assertEquals("a", data.notificationRunningText)
        assertEquals("b", data.notificationStoppedText)
        val labels = context.getSharedPreferences(APPEARANCE_NOTIFICATION_CONTAINER, Context.MODE_PRIVATE)
            .getString("stats_labels", "")
        assertTrue(labels!!.contains("\"total\":\"Total\""))
        assertFalse(labels.contains("\"speed\":\"Speed\""))

        store.setNotificationTexts(running = "c")
        val updated = store.load(strings)
        assertEquals("c", updated.notificationRunningText)
        assertEquals("b", updated.notificationStoppedText)
    }

    @Test
    fun wallpaperSettingsAndHistory() {
        store.setWallpaperEnabled(true)
        assertFalse(store.load(strings).wallpaper.enabled)

        store.setWallpaperEffect(WallpaperEffect.BLUR)
        store.setWallpaperFade(0.4)
        store.setWallpaperBlur(12.0)
        store.setWallpaperTitle(0.6)
        store.setWallpaperOpacity(0.7)
        store.setWallpaperLegible(false)
        store.setWallpaperSeparate(true)
        store.setWallpaperFocus(0.2, 0.8)
        val data = store.load(strings).wallpaper
        assertEquals(WallpaperEffect.BLUR, data.effect)
        assertEquals(0.4, data.fade!!, 0.0)
        assertEquals(12.0, data.blur!!, 0.0)
        assertEquals(0.6, data.title!!, 0.0)
        assertEquals(0.7, data.opacity!!, 0.0)
        assertFalse(data.legible)
        assertTrue(data.separate)
        assertEquals(0.2, data.focusX, 0.0)
        assertEquals(0.8, data.focusY, 0.0)

        store.setWallpaperEffect(WallpaperEffect.ORIGINAL)
        assertNull(store.load(strings).wallpaper.fade)
        store.setWallpaperFade(null)
        store.setWallpaperBlur(null)
        store.setWallpaperTitle(null)
        store.setWallpaperOpacity(null)
        val cleared = store.load(strings).wallpaper
        assertNull(cleared.fade)
        assertNull(cleared.blur)
        assertNull(cleared.title)
        assertNull(cleared.opacity)
    }

    @Test
    fun fontsAndFontFamilyRoundTrip() {
        val fonts = listOf(
            ImportedFont("F1", "Foo", "/a.ttf"),
            ImportedFont("F2", "Bar", "/b.ttf"),
        )
        store.saveFonts(fonts)
        store.setFontFamily("F2")
        val data = store.load(strings)
        assertEquals(fonts, data.importedFonts)
        assertEquals("F2", data.fontFamily)
        assertEquals("Bar", data.fontLabel(strings))
        assertEquals("/b.ttf", data.fontPath())
        store.setFontFamily(null)
        assertNull(store.load(strings).fontFamily)
        assertEquals("System", store.load(strings).fontLabel(strings))
    }
}
