package com.haoze.diting.networkpages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeStepperRow
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale

internal data class ConnectionRateLimitActions(
    val onBack: () -> Unit,
    val onEnabledChange: (Boolean) -> Unit,
    val onRateChange: (Int) -> Unit,
    val onBurstChange: (Int) -> Unit,
)

@Composable
internal fun ConnectionRateLimitScreen(
    state: ConnectionRateLimitUiState,
    settings: RateLimitSettings,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConnectionRateLimitActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            ConnectionRateLimitContent(state, settings, colors, styles, actions)
            ComposeTopBar(
                title = state.strings.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.showBack,
                onBack = actions.onBack,
            )
        }
    }
}

@Composable
private fun ConnectionRateLimitContent(
    state: ConnectionRateLimitUiState,
    settings: RateLimitSettings,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConnectionRateLimitActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        ComposeSectionHeader(
            title = state.strings.sectionSwitch,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                ComposeSwitchRow(
                    title = state.strings.enable,
                    value = settings.enabled,
                    onChanged = actions.onEnabledChange,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = ComposeGlyphs.GAUGE,
                    onPressedChange = onPressedChange,
                )
            }
        }
        ComposeSectionHeader(
            title = state.strings.sectionParameters,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> ComposeStepperRow(
                        glyph = ComposeGlyphs.GAUGE,
                        label = state.strings.rate,
                        value = settings.rate,
                        min = RateLimitSettings.MIN_RATE,
                        max = RateLimitSettings.MAX_RATE,
                        step = 5,
                        enabled = settings.enabled,
                        onChanged = actions.onRateChange,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                    else -> ComposeStepperRow(
                        glyph = ComposeGlyphs.TOPOLOGY_STAR,
                        label = state.strings.burst,
                        value = settings.burst,
                        min = RateLimitSettings.MIN_BURST,
                        max = RateLimitSettings.MAX_BURST,
                        step = 10,
                        enabled = settings.enabled,
                        onChanged = actions.onBurstChange,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}
