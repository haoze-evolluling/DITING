package com.haoze.diting.appearance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class AppearanceModelsTest {
    @Test
    fun colorParsingHandlesHexAndRgbForms() {
        assertEquals(0xFFFF0000.toInt(), parseColorInput("#ff0000"))
        assertEquals(0xFFFF0000.toInt(), parseColorInput("FF0000"))
        assertEquals(0x80123456.toInt(), parseColorInput("#80123456"))
        assertEquals(0xFFFF8000.toInt(), parseColorInput("rgb(255, 128, 0)"))
        assertEquals(0x80FF0080.toInt(), parseColorInput("rgba(255,0,128,0.5)"))
        assertEquals(0xFFFFFF00.toInt(), parseColorInput("rgb(300,299,0)"))

        assertNull(parseColorInput("#fff"))
        assertNull(parseColorInput("not-a-color"))
        assertNull(parseColorInput("rgb(1,2)"))
    }

    @Test
    fun themeColorEncodingRoundTrips() {
        assertEquals("#1E293B", themeColorHex(0xFF1E293B.toInt()))
        assertEquals("#801E293B", themeColorHex(0x801E293B.toInt()))
        assertEquals(0xFF1E293B.toInt(), decodeThemeColor("#FF1E293B"))
        assertEquals(0xFFAF52DE.toInt(), decodeThemeColor("purple"))
        assertNull(decodeThemeColor("system"))
        assertNull(decodeThemeColor("dynamic"))
        assertNull(decodeThemeColor(""))
        assertEquals("system", encodeThemeColor(null))
        assertEquals("#FF1E293B", encodeThemeColor(0xFF1E293B.toInt()))
        assertTrue(isLegacyThemeColor("purple"))
        assertFalse(isLegacyThemeColor("#1E293B"))
        assertFalse(isLegacyThemeColor("system"))
    }

    @Test
    fun clampingAndTemplateFormatting() {
        assertEquals(0.8f, clampTextScale(0.2f), 0f)
        assertEquals(1.4f, clampTextScale(9f), 0f)
        assertEquals(1.3f, clampTextScale(1.3f), 0f)
        assertEquals(0.1f, normalizeOpacity(-1.0), 0f)
        assertEquals(1.0f, normalizeOpacity(2.0), 0f)
        assertEquals(0.75f, normalizeOpacity(0.75), 0f)
        assertEquals(
            "已添加 3 张，最多 12 张",
            formatTemplate("已添加 {count} 张，最多 {max} 张", mapOf("count" to 3, "max" to 12)),
        )
    }

    @Test
    fun wallpaperPropsCopyWithClearFlagsAndSerialization() {
        val base = WallpaperProps(
            file = "a.jpg",
            enabled = true,
            effect = WallpaperEffect.BLUR,
            fade = 0.4,
            blur = 12.0,
            title = 0.3,
            opacity = 0.8,
            focusX = 0.2,
            focusY = 0.7,
            separate = true,
        )
        val cleared = base.copyWith(clearFade = true, clearBlur = true, clearTitle = true, clearOpacity = true)
        assertNull(cleared.fade)
        assertNull(cleared.blur)
        assertNull(cleared.title)
        assertNull(cleared.opacity)
        assertEquals(0.2, cleared.focusX, 0.0)
        assertEquals(0.7, cleared.focusY, 0.0)

        val restored = WallpaperProps.fromJson(base.toJson())
        assertEquals(base.file, restored.file)
        assertTrue(restored.enabled)
        assertEquals(base.effect, restored.effect)
        assertEquals(base.fade, restored.fade)
        assertEquals(base.blur, restored.blur)
        assertEquals(base.title, restored.title)
        assertEquals(base.opacity, restored.opacity)
        assertEquals(base.focusX, restored.focusX, 0.0)
        assertEquals(base.focusY, restored.focusY, 0.0)
        assertTrue(restored.separate)
        assertNull(WallpaperProps.fromJson("bad").file)
        assertEquals(0.5, WallpaperProps.fromJson(null).focusX, 0.0)
    }

    @Test
    fun fontsParsingSkipsInvalidEntries() {
        val raw = """[{"family":"F1","label":"Foo","path":"/a.ttf"},{"family":"","path":"/b.ttf"},{"family":"F2","path":""},{"family":"F3","path":"/c.ttf"}]"""
        val fonts = parseFonts(raw)
        assertEquals(2, fonts.size)
        assertEquals(ImportedFont("F1", "Foo", "/a.ttf"), fonts[0])
        assertEquals(ImportedFont("F3", "F3", "/c.ttf"), fonts[1])
        assertTrue(parseFonts("bad").isEmpty())
    }

    @Test
    fun notificationStatsAndBottomBarIdsResolve() {
        assertEquals(
            listOf("total", "passed", "filtered", "failed", "cached", "rewritten", "speed"),
            NotificationStatItem.entries.map { it.id },
        )
        assertEquals(NotificationStatItem.CACHED, NotificationStatItem.fromId("cached"))
        assertNull(NotificationStatItem.fromId("unknown"))
        assertEquals("home", BottomBarDestination.DEFAULT_IDS.first())
        assertEquals("settings", BottomBarDestination.fromId("settings")?.id)
        assertNull(BottomBarDestination.fromId("missing"))
    }
}
