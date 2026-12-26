package com.haoze.diting.rulespages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon

@Composable
internal fun SheetField(
    label: String,
    env: RulesEnv,
    content: @Composable () -> Unit,
) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ComposeText(
                text = label,
                style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
            )
            content()
        }
    }
}

@Composable
internal fun MirrorCard(
    templates: List<MirrorTemplate>,
    selected: MirrorTemplate?,
    preview: String?,
    useMirror: Boolean,
    mirrorFallback: Boolean,
    env: RulesEnv,
    onUseMirrorChange: (Boolean) -> Unit,
    onTemplateChange: (String) -> Unit,
    onFallbackChange: (Boolean) -> Unit,
    onAddTemplate: () -> Unit,
) {
    RulesCardSection(title = env.text("subsMirrorTitle"), env = env) {
        if (templates.isEmpty()) {
            RulesNavRow(
                title = env.text("subsAddMirrorTemplate"),
                leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                leadingIconSize = 20f,
                topRadius = 0f,
                bottomRadius = 0f,
                separatorVisible = false,
                env = env,
                onPressedChange = {},
                onClick = onAddTemplate,
                contentPaddingStart = 16f,
                contentPaddingEnd = 16f,
                verticalPadding = 8f,
                backgroundColor = null,
                trailing = {
                    TablerIcon(
                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                        size = 18f,
                        color = env.colors.onSurfaceVariant,
                        styles = env.styles,
                    )
                },
            )
        } else {
            RulesSwitchRow(
                title = env.text("subsUseMirrorTemplate"),
                value = useMirror,
                onChanged = onUseMirrorChange,
                topRadius = 0f,
                bottomRadius = 0f,
                separatorVisible = false,
                env = env,
                leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                leadingIconSize = 20f,
                contentPaddingStart = 16f,
                contentPaddingEnd = 16f,
                verticalPadding = 8f,
                backgroundColor = null,
            )
            if (useMirror) {
                RulesOptionsRow(
                    title = env.text("subsMirrorTemplate"),
                    value = selected ?: templates.first(),
                    options = templates,
                    optionLabel = { it.name },
                    onSelected = { onTemplateChange(it.template) },
                    topRadius = 0f,
                    bottomRadius = 0f,
                    separatorVisible = false,
                    env = env,
                    subtitle = selected?.template,
                    subtitleContent = selected?.let { row ->
                        {
                            ComposeText(
                                text = row.template,
                                style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                                    .copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    contentPaddingStart = 16f,
                    contentPaddingEnd = 16f,
                    verticalPadding = 8f,
                    backgroundColor = null,
                )
                if (preview != null) {
                    PreviewBox(url = preview, env = env)
                }
                RulesSwitchRow(
                    title = env.text("subsMirrorFallback"),
                    value = mirrorFallback,
                    onChanged = onFallbackChange,
                    topRadius = 0f,
                    bottomRadius = 0f,
                    separatorVisible = false,
                    env = env,
                    leadingGlyph = ComposeGlyphs.ARROWS_EXCHANGE,
                    leadingIconSize = 20f,
                    contentPaddingStart = 16f,
                    contentPaddingEnd = 16f,
                    verticalPadding = 8f,
                    backgroundColor = null,
                )
            }
        }
    }
}

@Composable
internal fun PreviewBox(url: String, env: RulesEnv) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = com.haoze.diting.composeshared.ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(env.colors.block)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ComposeText(
                    text = env.text("subsEffectiveUrl"),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                )
                ComposeText(
                    text = url,
                    style = env.styles.supporting(env.textScale, env.colors.onSurface)
                        .copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
internal fun OtherModeImportSection(
    mode: OtherModeState?,
    loading: Boolean,
    selectedKeys: Set<String>,
    env: RulesEnv,
    onToggle: (String, Boolean) -> Unit,
    onSelectAll: (Boolean) -> Unit,
) {
    val modeLabel = env.text(
        when (mode?.mode) {
            "express" -> "workModeExpressTitle"
            "server" -> "workModeServerTitle"
            else -> "workModeNormalTitle"
        },
    )
    val entries = mode?.entries.orEmpty()
    val currentKeys = mode?.currentKeys.orEmpty()
    val available = entries.filter { it.url !in currentKeys }
    val allSelected = available.isNotEmpty() && available.all { it.url in selectedKeys }
    val selectedCount = available.count { it.url in selectedKeys }
    RulesCardSection(
        title = env.template("subsOtherModeFromMode", mapOf("mode" to modeLabel)),
        env = env,
    ) {
        RulesNavRow(
            title = env.template("subsOtherModeReady", mapOf("count" to available.size)),
            subtitle = env.template("subsOtherModeSelected", mapOf("count" to selectedCount)),
            leadingGlyph = ComposeGlyphs.FOLDER_SYMLINK,
            leadingIconSize = 20f,
            topRadius = 0f,
            bottomRadius = 0f,
            separatorVisible = false,
            env = env,
            onPressedChange = {},
            onClick = if (available.isEmpty()) null else ({ onSelectAll(!allSelected) }),
            contentPaddingStart = 16f,
            contentPaddingEnd = 16f,
            verticalPadding = 8f,
            backgroundColor = null,
            trailing = if (available.isEmpty()) {
                null
            } else {
                {
                    RulesTonalButton(
                        label = env.text(
                            if (allSelected) "subsOtherModeClearAll" else "subsOtherModeSelectAll",
                        ),
                        env = env,
                        onClick = { onSelectAll(!allSelected) },
                        compact = true,
                        background = env.colors.block,
                    )
                }
            },
        )
    }
    if (loading) {
        Box(
            Modifier.fillMaxWidth().padding(vertical = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            ComposeCircleLoading(color = env.colors.primary)
        }
    } else if (mode?.error != null) {
        RulesRowsSection(
            title = env.text("subsOtherModeList"),
            count = 1,
            env = env,
        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            RulesNavRow(
                title = env.text("subsOtherModeLoadFailed"),
                subtitle = mode.error,
                subtitleMaxLines = 2,
                leadingGlyph = ComposeGlyphs.ALERT_CIRCLE,
                leadingIconSize = 20f,
                leadingColor = env.colors.error,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                env = env,
                onPressedChange = onPressedChange,
                onClick = null,
            )
        }
    } else if (entries.isEmpty()) {
        RulesRowsSection(
            title = env.text("subsOtherModeList"),
            count = 1,
            env = env,
        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            RulesNavRow(
                title = env.template("subsOtherModeEmptyTitle", mapOf("mode" to modeLabel)),
                subtitle = env.template("subsOtherModeEmptyBody", mapOf("mode" to modeLabel)),
                leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                leadingIconSize = 20f,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                env = env,
                onPressedChange = onPressedChange,
                onClick = null,
            )
        }
    } else {
        val allImportedRow = available.isEmpty()
        RulesRowsSection(
            title = env.text("subsOtherModeList"),
            count = entries.size + if (allImportedRow) 1 else 0,
            env = env,
        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            if (allImportedRow && index == 0) {
                RulesNavRow(
                    title = env.text("subsOtherModeAllImported"),
                    leadingGlyph = ComposeGlyphs.CIRCLE_CHECK,
                    leadingIconSize = 20f,
                    leadingColor = env.colors.success,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    env = env,
                    onPressedChange = onPressedChange,
                    onClick = null,
                )
            } else {
                val entry = entries[index - if (allImportedRow) 1 else 0]
                val alreadyImported = entry.url in currentKeys
                val selected = entry.url in selectedKeys
                RulesCheckboxRow(
                    title = entry.name,
                    checked = selected,
                    onChanged = if (alreadyImported) {
                        null
                    } else {
                        { value -> onToggle(entry.url, value) }
                    },
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    env = env,
                    subtitle = "${entry.groupKey} · " + env.template(
                        "subsRuleCountValue",
                        mapOf("count" to entry.ruleCount),
                    ),
                    leadingGlyph = if (entry.isRemote) ComposeGlyphs.CLOUD_NETWORK else ComposeGlyphs.FILE_IMPORT,
                    leadingIconSize = 20f,
                    leadingColor = if (alreadyImported) env.colors.onSurfaceVariant else env.colors.primary,
                    titleContent = {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.weight(1f)) {
                                ComposeText(
                                    text = entry.name,
                                    style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (alreadyImported) {
                                RulesTonalChip(
                                    label = env.text("subsOtherModeAlready"),
                                    color = env.colors.block,
                                    foregroundColor = env.colors.onSurfaceVariant,
                                    env = env,
                                )
                            }
                        }
                    },
                    contentPaddingStart = 16f,
                    contentPaddingEnd = 8f,
                    verticalPadding = 10f,
                    onPressedChange = onPressedChange,
                    backgroundColor = null,
                )
            }
        }
    }
}
