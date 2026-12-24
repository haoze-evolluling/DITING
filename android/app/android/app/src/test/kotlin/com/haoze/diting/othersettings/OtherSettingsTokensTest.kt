package com.haoze.diting.othersettings

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 设计令牌与 Flutter 侧 `metrics.dart` / `list_row.dart` / `listHeaderPaddingOf` 的公式对照。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class OtherSettingsTokensTest {
    @Test
    fun adaptiveScaleHalvesTheTextScaleIncrease() {
        assertEquals(1f, OtherSettingsTokens.adaptiveScale(1f))
        assertEquals(1f, OtherSettingsTokens.adaptiveScale(1.4f))
        assertEquals(0.9f, OtherSettingsTokens.adaptiveScale(0.8f))
    }

    @Test
    fun titleScaleIsClampedAt134() {
        assertEquals(1f, OtherSettingsTokens.titleScale(1f))
        assertEquals(1.2f, OtherSettingsTokens.titleScale(1.2f))
        assertEquals(1.34f, OtherSettingsTokens.titleScale(1.4f))
    }

    @Test
    fun headerPaddingFollowsListHeaderFormula() {
        val atOne = OtherSettingsTokens.headerPadding(1f)
        assertEquals(16f, atOne.left)
        assertEquals(15f, atOne.top)
        assertEquals(16f, atOne.right)
        assertEquals(6f, atOne.bottom)

        val scalled = OtherSettingsTokens.headerPadding(1.4f)
        assertEquals(16f, scalled.left)
        assertEquals(18.6f, scalled.top, 1e-3f)
        assertEquals(6f, scalled.bottom)
    }

    @Test
    fun rowHeightFollowsListRowExtent() {
        assertEquals(56f, OtherSettingsTokens.rowHeight(1f))
        assertEquals(56f, OtherSettingsTokens.rowHeight(1.4f))
    }

    @Test
    fun dividerThicknessIsOneDevicePixelWhenThin() {
        assertEquals(1f, OtherSettingsTokens.dividerThickness(1f))
        assertEquals(1f, OtherSettingsTokens.dividerThickness(2f))
        assertEquals(2f / 2.75f, OtherSettingsTokens.dividerThickness(2.75f), 1e-4f)
    }
}
