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
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.rememberComposeTextStyles

internal data class PrivacySuiteActions(
    val onBack: () -> Unit,
    val onBlockHttpsSvcbChange: (Boolean) -> Unit,
    val onRebindingChange: (Boolean) -> Unit,
)

@Composable
internal fun PrivacySuiteScreen(
    state: PrivacySuiteUiState,
    settings: PrivacySettings,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: PrivacySuiteActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            PrivacySuiteContent(state, settings, colors, styles, actions)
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
private fun PrivacySuiteContent(
    state: PrivacySuiteUiState,
    settings: PrivacySettings,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: PrivacySuiteActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        ComposeSectionHeader(
            title = state.strings.section,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> ComposeSwitchRow(
                        title = state.strings.blockHttpsSvcb,
                        value = settings.blockHttpsSvcb,
                        onChanged = actions.onBlockHttpsSvcbChange,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.EYE_OFF,
                        onPressedChange = onPressedChange,
                    )
                    else -> ComposeSwitchRow(
                        title = state.strings.rebinding,
                        value = settings.rebindingProtection,
                        onChanged = actions.onRebindingChange,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.LOCK,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}
