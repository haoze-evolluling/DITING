package com.haoze.diting.composeshared

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 原生 Compose 页面所需的主题色快照，由 Flutter 侧 `ColorScheme` 与 `SurfaceLevel`
 * 换算后下发，保证 Compose 渲染与原页面一致。
 */
@Immutable
internal data class ComposeColors(
    val page: Color = Color(0xFFF7F9FC),
    val card: Color = Color(0xFFFFFFFF),
    val inset: Color = Color(0xFFE6E9EE),
    val floating: Color = Color(0xFFFFFFFF),
    val block: Color = Color(0xFFEEF0F4),
    val onSurface: Color = Color(0xFF1A1C1E),
    val onSurfaceVariant: Color = Color(0xFF43474E),
    val primary: Color = Color(0xFF0061A4),
    val onPrimary: Color = Color(0xFFFFFFFF),
    val primaryContainer: Color = Color(0xFFD1E4FF),
    val secondary: Color = Color(0xFF625B71),
    val onSecondary: Color = Color(0xFFFFFFFF),
    val onPrimaryContainer: Color = Color(0xFF001D36),
    val secondaryContainer: Color = Color(0xFFD7E3F7),
    val onSecondaryContainer: Color = Color(0xFF101C2B),
    val tertiary: Color = Color(0xFF7D5260),
    val tertiaryContainer: Color = Color(0xFFFFD8E4),
    val error: Color = Color(0xFFBA1A1A),
    val onError: Color = Color(0xFFFFFFFF),
    val errorContainer: Color = Color(0xFFFFDAD6),
    val onErrorContainer: Color = Color(0xFF410002),
    val success: Color = Color(0xFF2E6C36),
    val successContainer: Color = Color(0xFFB1F0B7),
    val onSuccessContainer: Color = Color(0xFF002106),
    val warning: Color = Color(0xFF7D5700),
    val warningContainer: Color = Color(0xFFFFDEA6),
    val onWarningContainer: Color = Color(0xFF261900),
    val destructive: Color = Color(0xFFFF383C),
    val outline: Color = Color(0xFF73777F),
    val outlineVariant: Color = Color(0xFFC3C7CF),
    val surface: Color = Color(0xFFFFFBFF),
    val surfaceContainerLowest: Color = Color(0xFFFFFFFF),
    val inversePrimary: Color = Color(0xFF9ECAFF),
    val surfaceContainerHigh: Color = Color(0xFFE6E7EE),
    val surfaceContainerHighest: Color = Color(0xFFE1E2EC),
    val shadow: Color = Color(0xFF000000),
    val scrim: Color = Color(0xFF000000),
    val brightnessDark: Boolean = false,
) {
    /** `CommonDivider.colorOf` / `ListRowSeparator`。 */
    val divider: Color get() = onSurface.copy(alpha = ComposeTokens.DIVIDER_ALPHA)

    /** `BannerLevel` 填充色。 */
    fun bannerFill(level: Int): Color = when (level) {
        1 -> successContainer
        2 -> warningContainer
        3 -> errorContainer
        else -> floating
    }

    fun bannerContent(level: Int): Color = when (level) {
        1 -> onSuccessContainer
        2 -> onWarningContainer
        3 -> onErrorContainer
        else -> onSurface
    }

    fun bannerDuration(level: Int): Long = when (level) {
        2 -> 5000L
        3 -> 6000L
        else -> 3000L
    }
}

internal object ComposeBannerLevel {
    const val INFO = 0
    const val SUCCESS = 1
    const val WARNING = 2
    const val ERROR = 3
}
