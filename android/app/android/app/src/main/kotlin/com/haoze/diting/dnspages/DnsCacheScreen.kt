package com.haoze.diting.dnspages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeGroupedCardItem
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSelectionCheck
import com.haoze.diting.composeshared.ComposeSlider
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import kotlin.math.roundToInt

@Composable
internal fun DnsCacheScreen(
    state: DnsCacheUiState,
    prefs: DnsPrefs,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        var revision by remember { mutableIntStateOf(0) }
        val enabled = remember(revision) { prefs.cacheEnabled() }
        val policy = remember(revision) { CachePolicy.read(prefs) }

        fun save(
            enabled: Boolean? = null,
            tier: CacheTier? = null,
            scalePercent: Int? = null,
        ) {
            val next = CachePolicy(
                tier = tier ?: policy.tier,
                scalePercent = scalePercent ?: policy.scalePercent,
            )
            next.write(prefs, enabled = enabled ?: prefs.cacheEnabled())
            revision += 1
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSectionHeader(
                    title = strings.section,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeSwitchRow(
                            title = strings.localDns,
                            subtitle = if (enabled) state.policySummary(policy) else null,
                            value = enabled,
                            onChanged = { save(enabled = it) },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.DATABASE,
                            contentPaddingEnd = 8f,
                            onPressedChange = onPressedChange,
                        )
                    }
                }

                if (enabled) {
                    ComposeSectionHeader(
                        title = strings.presetSection,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = CacheTier.entries.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val tier = CacheTier.entries[index]
                            val selected = policy.tier == tier
                            val percent = if (tier.isCustom) policy.scalePercent else tier.defaultScalePercent
                            ComposeGroupedCardItem(
                                colors = colors,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = { save(tier = tier) },
                                padding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 14.dp),
                                onPressedChange = onPressedChange,
                            ) {
                                CachePresetContent(
                                    state = state,
                                    colors = colors,
                                    styles = styles,
                                    tier = tier,
                                    selected = selected,
                                    percent = percent,
                                    onScaleChanged = { value -> save(scalePercent = value) },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }

            ComposeTopBar(
                title = strings.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = onBack,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CachePresetContent(
    state: DnsCacheUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    tier: CacheTier,
    selected: Boolean,
    percent: Int,
    onScaleChanged: (Int) -> Unit,
) {
    val strings = state.strings
    val textScale = state.textScale
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ComposeIconBadge(
                glyph = when (tier) {
                    CacheTier.CONSERVATIVE -> ComposeGlyphs.CLOCK
                    CacheTier.STANDARD -> ComposeGlyphs.DATABASE
                    CacheTier.AGGRESSIVE -> ComposeGlyphs.BOLT
                    CacheTier.CUSTOM -> ComposeGlyphs.ADJUSTMENTS
                },
                color = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainerHigh,
                foregroundColor = if (selected) colors.primary else colors.onSurfaceVariant,
                styles = styles,
                size = 40f,
                glyphSize = 22f,
            )
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    ComposeText(
                        text = state.tierName(tier),
                        style = styles.cardTitle(textScale, colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ComposeMetaChip(
                        label = state.multiplierText(percent),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    if (tier == CacheTier.STANDARD) {
                        ComposeTonalChip(
                            label = strings.recommended,
                            color = colors.primary.copy(alpha = 0.14f),
                            foregroundColor = colors.primary,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                }
                ComposeText(
                    text = state.tierSummary(tier),
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                )
            }
            Spacer(Modifier.width(12.dp))
            if (selected) {
                ComposeSelectionCheck(colors = colors, styles = styles)
            } else {
                Spacer(Modifier.width(24.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        ComposeText(
            text = state.exampleText(percent),
            style = styles.caption(textScale, colors.onSurfaceVariant),
        )
        AnimatedVisibility(
            visible = selected && tier.isCustom,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 300, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)),
                expandFrom = Alignment.Top,
            ),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 300, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)),
                shrinkTowards = Alignment.Top,
            ),
        ) {
            CacheScaleEditor(
                state = state,
                colors = colors,
                styles = styles,
                scalePercent = percent,
                onScaleChanged = onScaleChanged,
            )
        }
    }
}

@Composable
private fun CacheScaleEditor(
    state: DnsCacheUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    scalePercent: Int,
    onScaleChanged: (Int) -> Unit,
) {
    val strings = state.strings
    val textScale = state.textScale
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ComposeText(
                text = strings.customScaleLabel,
                modifier = Modifier.weight(1f),
                style = styles.rowTitle(textScale, colors.onSurface),
            )
            ComposeText(
                text = state.multiplierText(scalePercent),
                style = styles.rowTitle(textScale, colors.primary),
            )
        }
        ComposeSlider(
            value = scalePercent.toFloat(),
            onChanged = { value ->
                onScaleChanged(CachePolicy.clampScale(value.roundToInt()))
            },
            colors = colors,
            min = CachePolicy.MIN_SCALE_PERCENT.toFloat(),
            max = CachePolicy.MAX_SCALE_PERCENT.toFloat(),
            divisions = (CachePolicy.MAX_SCALE_PERCENT - CachePolicy.MIN_SCALE_PERCENT) /
                CachePolicy.SCALE_STEP_PERCENT,
        )
        ComposeText(
            text = strings.customScaleHint,
            style = styles.caption(textScale, colors.onSurfaceVariant),
        )
    }
}
