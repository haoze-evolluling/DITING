package com.haoze.diting.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeSlider
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.resolveFontFamily
import kotlin.math.roundToInt

@Composable
private fun FontPreviewHero(env: AppearanceScreenEnv) {
    val colors = env.colors
    val label = env.data.fontLabel(env.ui.strings)
    ComposeCard(colors = colors, padding = PaddingValues(16.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.Start) {
                ComposeText(
                    text = env.ui.text("appearancePoem"),
                    style = env.styles.sectionTitle(env.textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                ComposeText(
                    text = "The quick brown fox jumps over the lazy dog · 0123456789",
                    style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                ComposeMetaChip(
                    label = label,
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                )
            }
        }
    }
}

@Composable
internal fun FontFamilyScreen(
    env: AppearanceScreenEnv,
    isImporting: Boolean,
    onPickFont: () -> Unit,
    onDeleteFont: (ImportedFont) -> Unit,
) {
    val colors = env.colors
    val strings = env.ui.strings
    val data = env.data
    fun select(family: String?) {
        env.update(false) { env.store.setFontFamily(family) }
    }
    AppearancePage(
        title = env.ui.text("fontFamilyTitle"),
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = 24f,
        onBack = env.back,
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(colors = colors, padding = PaddingValues(0.dp)) {
                ComposeListRow(
                    title = env.ui.text("appearanceFontSizeLabel"),
                    subtitle = env.ui.template(
                        "appearanceFontSizeCurrent",
                        mapOf("percent" to (data.textScale * 100).roundToInt()),
                    ),
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = 0f,
                    bottomRadius = 0f,
                    separatorVisible = false,
                    leadingGlyph = ComposeGlyphs.TEXT_SIZE,
                    leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                    onClick = { env.navigate("fontSize") },
                    trailing = {
                        TablerIcon(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            size = ComposeTokens.LIST_CHEVRON_SIZE,
                            color = colors.onSurfaceVariant,
                            styles = env.styles,
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            FontPreviewHero(env)
        }
        Spacer(Modifier.height(12.dp))
        AppearanceSection(
            title = env.ui.text("appearanceFontSection"),
            colors = colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1 + data.importedFonts.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    FontRow(
                        label = env.ui.text("fontSystemDefault"),
                        family = null,
                        path = null,
                        selected = data.fontFamily == null,
                        colors = colors,
                        env = env,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onTap = { select(null) },
                        onDelete = null,
                    )
                } else {
                    val font = data.importedFonts[index - 1]
                    FontRow(
                        label = font.label,
                        family = font.family,
                        path = font.path,
                        selected = data.fontFamily == font.family,
                        colors = colors,
                        env = env,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onTap = { select(font.family) },
                        onDelete = { onDeleteFont(font) },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(
                colors = colors,
                padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onClick = if (isImporting) null else onPickFont,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.FILE_IMPORT,
                        size = 20f,
                        color = colors.primary,
                        styles = env.styles,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        ComposeText(
                            text = env.ui.text("fontFamilyImport"),
                            style = env.styles.rowTitle(env.textScale, colors.onSurface),
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        ComposeText(
                            text = if (isImporting) env.ui.text("fontFamilyReading") else env.ui.text("fontFamilyPickFile"),
                            style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                            maxLines = 2,
                        )
                    }
                    if (isImporting) {
                        ComposeCircleLoading(color = colors.primary, size = 20f)
                    } else {
                        TablerIcon(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            size = 20f,
                            color = colors.onSurfaceVariant,
                            styles = env.styles,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FontRow(
    label: String,
    family: String?,
    path: String?,
    selected: Boolean,
    colors: ComposeColors,
    env: AppearanceScreenEnv,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onTap: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val density = LocalDensity.current.density
    val rowFamily = remember(family, path) {
        if (family == null) null else resolveFontFamily(family, path)
    }
    val badgeShape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    ComposeListRow(
        title = label,
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
        onClick = onTap,
        leadingSlotWidth = 34f,
        leadingContent = {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(badgeShape)
                    .background(colors.block),
                contentAlignment = Alignment.Center,
            ) {
                ComposeText(
                    text = "Aa",
                    modifier = Modifier.offset(y = (-1.5f).dp),
                    style = env.styles.body(env.textScale, colors.onSurfaceVariant, strong = true)
                        .let { if (rowFamily != null) it.copy(fontFamily = rowFamily) else it },
                    maxLines = 1,
                )
            }
        },
        titleContent = {
            ComposeText(
                text = label,
                style = env.styles.rowTitle(env.textScale, colors.onSurface)
                    .let { if (rowFamily != null) it.copy(fontFamily = rowFamily) else it },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    ComposePlainIconButton(
                        glyph = ComposeGlyphs.TRASH,
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.ui.text("commonDelete"),
                        onClick = onDelete,
                        iconSize = 20f,
                        buttonSize = 44f,
                    )
                }
                if (selected) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        TablerIcon(
                            glyph = ComposeGlyphs.CHECK,
                            size = 24f,
                            color = colors.primary,
                            styles = env.styles,
                        )
                    }
                } else {
                    Spacer(Modifier.width(24.dp))
                }
            }
        },
    )
}

@Composable
internal fun FontSizeScreen(env: AppearanceScreenEnv) {
    val colors = env.colors
    val scale = env.data.textScale
    val isDefault = kotlin.math.abs(scale - 1f) < 0.001f
    val density = LocalDensity.current.density
    val badgeShape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    fun setScale(value: Float) {
        env.update(false) { env.store.setTextScale(value) }
    }
    AppearancePage(
        title = env.ui.text("appearanceFontSizeLabel"),
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
        actions = {
            TonalIconButton(
                glyph = ComposeGlyphs.RESTORE,
                iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                colors = colors,
                textScale = env.textScale,
                styles = env.styles,
                tooltip = env.ui.text("fontSizeRestoreDefaults"),
                enabled = !isDefault,
                onClick = { setScale(1f) },
            )
        },
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(colors = colors, padding = PaddingValues(16.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposeText(
                            text = env.ui.text("fontSizePreview"),
                            modifier = Modifier.weight(1f),
                            style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                        Box(
                            Modifier
                                .clip(badgeShape)
                                .background(colors.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ComposeText(
                                text = "${(scale * 100).roundToInt()}%",
                                style = env.styles.badge(env.textScale, colors.onPrimaryContainer),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ComposeText(
                        text = env.ui.text("appearancePoem"),
                        style = env.styles.sectionTitle(env.textScale, colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    ComposeText(
                        text = env.ui.text("appearancePoemBody"),
                        style = env.styles.body(env.textScale, colors.onSurface),
                    )
                    Spacer(Modifier.height(6.dp))
                    ComposeText(
                        text = "The quick brown fox jumps over the lazy dog · 0123456789",
                        style = env.styles.supporting(env.textScale, colors.onSurfaceVariant)
                            .copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(colors = colors, padding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TablerIcon(
                            glyph = ComposeGlyphs.TEXT_SIZE,
                            size = 20f,
                            color = colors.onSurfaceVariant,
                            styles = env.styles,
                        )
                        Spacer(Modifier.width(10.dp))
                        ComposeText(
                            text = env.ui.text("appearanceFontSizeLabel"),
                            modifier = Modifier.weight(1f),
                            style = env.styles.rowTitle(env.textScale, colors.onSurface),
                            maxLines = 1,
                        )
                        ComposeText(
                            text = "${(scale * 100).roundToInt()}%",
                            style = env.styles.supporting(env.textScale, colors.primary)
                                .copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }
                    ComposeSlider(
                        value = scale,
                        min = MIN_TEXT_SCALE,
                        max = MAX_TEXT_SCALE,
                        divisions = ((MAX_TEXT_SCALE - MIN_TEXT_SCALE) / 0.05f).roundToInt(),
                        onChanged = { setScale(it) },
                        colors = colors,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposeText(
                            text = "${(MIN_TEXT_SCALE * 100).roundToInt()}%",
                            style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                        Spacer(Modifier.weight(1f))
                        ComposeText(
                            text = "${(MAX_TEXT_SCALE * 100).roundToInt()}%",
                            style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AppearanceSection(
            title = env.ui.text("fontSizePresets"),
            colors = colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val presets = listOf(0.85f, 1.0f, 1.2f, 1.4f)
                val nearest = presets.firstOrNull { kotlin.math.abs(scale - it) < 0.001f } ?: -1f
                fun presetLabel(value: Float): String = when {
                    value == 0.85f -> env.ui.text("fontSizeSmall")
                    value == 1.0f -> env.ui.text("fontSizeStandard")
                    value == 1.2f -> env.ui.text("fontSizeLarge")
                    value == 1.4f -> env.ui.text("fontSizeExtraLarge")
                    else -> "${(scale * 100).roundToInt()}%"
                }
                AppearanceChoiceRow(
                    title = env.ui.text("appearanceFontSizeLabel"),
                    glyph = ComposeGlyphs.TEXT_SIZE,
                    options = presets,
                    value = nearest,
                    optionLabel = { presetLabel(it) },
                    onSelected = { setScale(it) },
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }
    }
}
