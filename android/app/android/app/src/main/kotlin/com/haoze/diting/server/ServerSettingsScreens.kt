package com.haoze.diting.server

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.rootpages.RootScrollColumn
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.obj
import com.haoze.diting.rootpages.str
import com.haoze.diting.rootpages.strings

@Composable
internal fun ServerSettingsContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ServerActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    val loading = payload.bool("loading")
    RootScrollColumn(chrome) {
        if (loading) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                ComposeCircleLoading(color = colors.primary)
            }
        } else {
            val listen = payload.obj("listen")
            val launch = payload.obj("launch")
            val runtime = payload.obj("runtime")
            ComposeSectionHeader(strings["serverSettingsListen"] ?: "", colors, chrome.textScale, styles)
            SettingsList(
                rows = 5,
                chrome = chrome,
                styles = styles,
            ) { index, top, bottom, sep, onPressed ->
                when (index) {
                    0 -> ComposeSwitchRow(
                        title = strings["serverSettingsRoot"] ?: "",
                        subtitle = listen.str("rootSubtitle"),
                        value = listen.bool("root"),
                        onChanged = { value ->
                            actions.onAction(
                                "saveListen",
                                mapOf(
                                    "root" to value,
                                    "localTakeover" to if (value) listen.bool("localTakeover") else false,
                                ),
                            )
                        },
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.LOCK,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                    )
                    1 -> ComposeSwitchRow(
                        title = strings["serverSettingsLocalTakeover"] ?: "",
                        subtitle = listen.str("localSubtitle"),
                        value = listen.bool("localTakeover"),
                        onChanged = { value ->
                            actions.onAction(
                                "saveListen",
                                mapOf(
                                    "root" to if (value) true else null,
                                    "localTakeover" to value,
                                ),
                            )
                        },
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.SHIELD_LOCK,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                    )
                    2 -> ComposeSwitchRow(
                        title = strings["serverSettingsBlockDot"] ?: "",
                        value = listen.bool("blockDot"),
                        onChanged = if (listen.bool("localTakeover")) {
                            { value -> actions.onAction("saveListen", mapOf("blockDot" to value)) }
                        } else null,
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.LOCK,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                    )
                    3 -> ComposeListRow(
                        title = strings["serverPort"] ?: "",
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.ACTIVITY,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                        trailing = {
                            ValueLabel(listen.str("port"), chrome, styles)
                        },
                    )
                    else -> ComposeListRow(
                        title = strings["serverSettingsProbeRoot"] ?: "",
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.TARGET,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                        onClick = { actions.onAction("probeRoot", emptyMap()) },
                        trailing = {
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        },
                    )
                }
            }
            ComposeSectionHeader(strings["serverSettingsLaunch"] ?: "", colors, chrome.textScale, styles)
            SettingsList(rows = 2, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                if (index == 0) {
                    ComposeSwitchRow(
                        title = strings["serverSettingsBootAutoStart"] ?: "",
                        value = launch.bool("autoStart"),
                        onChanged = if (launch.bool("enabled")) {
                            { value -> actions.onAction("saveLaunch", mapOf("autoStart" to value)) }
                        } else null,
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.POWER,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                    )
                } else {
                    ComposeSwitchRow(
                        title = strings["serverSettingsAutoRestart"] ?: "",
                        value = launch.bool("autoRestart"),
                        onChanged = if (launch.bool("enabled")) {
                            { value -> actions.onAction("saveLaunch", mapOf("autoRestart" to value)) }
                        } else null,
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                    )
                }
            }
            ComposeSectionHeader(strings["serverSettingsRuntime"] ?: "", colors, chrome.textScale, styles)
            SettingsList(rows = 3, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                when (index) {
                    0 -> ComposeListRow(
                        title = strings["serverSettingsPid"] ?: "",
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.CPU,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                        trailing = { ValueLabel(runtime.str("pid"), chrome, styles) },
                    )
                    1 -> ComposeListRow(
                        title = strings["serverSettingsAddresses"] ?: "",
                        subtitle = runtime.str("addresses"),
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.NETWORK,
                        leadingSlotWidth = 24f,
                        subtitleMaxLines = 2,
                        onPressedChange = onPressed,
                    )
                    else -> ComposeListRow(
                        title = strings["serverSettingsStartedAt"] ?: "",
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        leadingGlyph = ComposeGlyphs.CLOCK,
                        leadingSlotWidth = 24f,
                        onPressedChange = onPressed,
                        trailing = { ValueLabel(runtime.str("startedAt"), chrome, styles) },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ValueLabel(label: String, chrome: ComposePageChrome, styles: ComposeTextStyles) {
    ComposeText(
        text = label,
        style = styles.supporting(chrome.textScale, chrome.colors.onSurfaceVariant).copy(
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
    )
}

@Composable
private fun SettingsList(
    rows: Int,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
    ) -> Unit,
) {
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(
            count = rows,
            colors = chrome.colors,
            row = { index, top, bottom, sep, onPressed -> row(index, top, bottom, sep, onPressed) },
        )
    }
}
