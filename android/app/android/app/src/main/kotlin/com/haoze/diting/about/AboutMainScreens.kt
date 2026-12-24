package com.haoze.diting.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeProgressLine
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTonalButtonBar
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.fillTemplate

@Composable
internal fun AboutScreen(
    state: AboutUiState,
    update: AboutUpdateState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            AboutContent(state, update, colors, styles, actions)
            ComposeTopBar(
                title = state.strings.titleAbout,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.SETTINGS,
                        iconSize = 24f,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.strings.titleUpdateSettings,
                        onClick = actions.onOpenUpdateSettings,
                    )
                },
            )
        }
    }
}

@Composable
private fun AboutContent(
    state: AboutUiState,
    update: AboutUpdateState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    val strings = state.strings
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(top = state.listTopPadding.dp),
    ) {
        AboutHero(
            state = state,
            update = update,
            colors = colors,
            styles = styles,
            actions = actions,
        )
        Spacer(Modifier.height(8.dp))

        ComposeSectionHeader(
            title = strings.aboutMore,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> AboutLinkRow(
                        title = strings.aboutProject,
                        subtitle = state.projectRepositoryUrl.replaceFirst("https://", ""),
                        glyph = ComposeGlyphs.CODE,
                        onClick = {
                            actions.onOpenLink(
                                state.projectRepositoryUrl,
                                strings.linkCopyFallbackTemplate.fillTemplate(
                                    mapOf("url" to state.projectRepositoryUrl),
                                ),
                            )
                        },
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                    else -> AboutLinkRow(
                        title = strings.aboutJoinQq,
                        subtitle = strings.qqGroupLabel,
                        glyph = ComposeGlyphs.SEND,
                        onClick = {
                            actions.onOpenLink(
                                state.qqGroupUri,
                                strings.linkCopyFallbackTemplate.fillTemplate(
                                    mapOf("url" to state.qqGroupUri),
                                ),
                            )
                        },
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

        ComposeSectionHeader(
            title = strings.aboutSupport,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    AboutNavRow(
                        glyph = ComposeGlyphs.HEART,
                        title = strings.hubSponsor,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = actions.onOpenSponsor,
                    )
                } else {
                    AboutNavRow(
                        glyph = ComposeGlyphs.STAR,
                        title = strings.aboutSponsorList,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = actions.onOpenSponsorList,
                    )
                }
            }
        }

        ComposeSectionHeader(
            title = strings.aboutCreditsSection,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AboutNavRow(
                    glyph = ComposeGlyphs.CODE,
                    title = strings.titleCredits,
                    subtitle = strings.aboutCreditsEntry,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = actions.onOpenCredits,
                )
            }
        }

        ComposeSectionHeader(
            title = strings.aboutLegal,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AboutNavRow(
                    glyph = ComposeGlyphs.GAVEL,
                    title = strings.aboutDisclaimerEntry,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = actions.onOpenDisclaimer,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun AboutNavRow(
    glyph: Int,
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = glyph,
        trailing = {
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                size = 20f,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        },
        onClick = onClick,
        onPressedChange = onPressedChange,
    )
}

@Composable
private fun AboutHero(
    state: AboutUiState,
    update: AboutUpdateState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    val strings = state.strings
    val density = LocalDensity.current.density
    val logo = rememberAssetBitmap(
        if (colors.brightnessDark) {
            "flutter_assets/assets/images/icon_dark.webp"
        } else {
            "flutter_assets/assets/images/icon.webp"
        },
    )
    val shape = remember(density) {
        val radius = 24f * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, top = 16.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(96.dp)
                .clip(shape)
                .background(colors.card)
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) {
                Image(
                    bitmap = logo,
                    contentDescription = null,
                    modifier = Modifier.size(68.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        ComposeText(
            text = strings.appName,
            style = styles.sectionTitle(state.textScale, colors.onSurface),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AboutStatusPill(
                label = "v${state.version}",
                color = colors.primary,
                foregroundColor = colors.onPrimary,
                textScale = state.textScale,
                styles = styles,
                paddingH = 12f,
                paddingV = 4f,
                style = styles.badge(state.textScale, colors.onPrimary),
            )
            AboutStatusPill(
                label = "GPL-3.0",
                color = colors.card,
                foregroundColor = colors.onSurfaceVariant,
                textScale = state.textScale,
                styles = styles,
                paddingH = 12f,
                paddingV = 4f,
                style = styles.badge(state.textScale, colors.onSurfaceVariant),
            )
        }
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            ComposeText(
                text = strings.tagline,
                modifier = Modifier.widthIn(max = 420.dp),
                style = styles.body(state.textScale, colors.onSurfaceVariant)
                    .copy(textAlign = TextAlign.Center),
            )
        }
        Spacer(Modifier.height(20.dp))
        ComposeTonalButtonBar(
            label = if (update.stage == "checking") strings.aboutChecking else strings.aboutCheckUpdate,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
            onClick = if (update.isBusy) null else actions.onCheckUpdate,
            glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
        )
        if (update.stage == "downloading" || update.stage == "downloaded") {
            Spacer(Modifier.height(14.dp))
            ComposeProgressLine(
                progress = update.progress,
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 8f,
                fillColor = if (update.stage == "downloaded") colors.success else colors.primary,
            )
        }
        if (update.stage == "available" || update.stage == "downloading" || update.stage == "downloaded") {
            Spacer(Modifier.height(12.dp))
            val downloaded = update.stage == "downloaded"
            ComposeTonalButton(
                label = when (update.stage) {
                    "downloading" -> strings.aboutDownloading
                    "downloaded" -> strings.aboutInstall
                    else -> strings.aboutDownload
                },
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                onClick = if (downloaded) {
                    actions.onInstallUpdate
                } else if (update.isBusy) {
                    null
                } else {
                    actions.onDownloadUpdate
                },
                glyph = if (downloaded) ComposeGlyphs.CHECK else ComposeGlyphs.CLOUD_DOWNLOAD,
            )
        }
        val caption = heroCaption(state, update, colors)
        if (caption != null) {
            Spacer(Modifier.height(10.dp))
            ComposeText(
                text = caption.first,
                style = styles.supporting(state.textScale, caption.second)
                    .copy(textAlign = TextAlign.Center),
            )
        }
    }
}

private fun heroCaption(
    state: AboutUiState,
    update: AboutUpdateState,
    colors: ComposeColors,
): Pair<String, androidx.compose.ui.graphics.Color>? {
    val strings = state.strings
    val latest = update.infoVersion
    val current = update.currentVersion
    return when (update.stage) {
        "idle" -> update.error?.let { it to colors.error }
        "checking" -> strings.aboutCheckingRelease to colors.onSurfaceVariant
        "upToDate" -> {
            val suffix = current?.let {
                strings.versionSuffixTemplate.fillTemplate(mapOf("version" to it))
            } ?: ""
            strings.aboutUpToDateTemplate.fillTemplate(mapOf("version" to suffix)) to colors.success
        }
        "available" -> {
            val text = buildString {
                append(
                    strings.foundVersionTemplate.fillTemplate(
                        mapOf("version" to (latest ?: strings.aboutNew)),
                    ),
                )
                if (current != null) {
                    append(
                        strings.currentSuffixTemplate.fillTemplate(
                            mapOf("version" to current),
                        ),
                    )
                }
                if (update.error != null) {
                    append(" · ")
                    append(update.error)
                }
            }
            text to if (update.error == null) colors.primary else colors.error
        }
        "downloading", "downloaded" -> {
            strings.updatePackageTemplate.fillTemplate(
                mapOf("version" to (latest ?: strings.aboutNewVersion)),
            ) to colors.onSurfaceVariant
        }
        else -> null
    }
}

@Composable
internal fun UpdateSettingsScreen(
    state: AboutUiState,
    autoUpdate: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSectionHeader(
                    title = state.strings.aboutUpdateSection,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeSwitchRow(
                            title = state.strings.aboutAutoUpdate,
                            subtitle = if (autoUpdate) {
                                state.strings.aboutAutoUpdateOn
                            } else {
                                state.strings.aboutAutoUpdateOff
                            },
                            value = autoUpdate,
                            onChanged = actions.onToggleAutoUpdate,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                            leadingIconSize = 20f,
                            contentPaddingEnd = 8f,
                            rowClickable = false,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
            ComposeTopBar(
                title = state.strings.titleUpdateSettings,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
            )
        }
    }
}

@Composable
internal fun CreditsScreen(
    state: AboutUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            val scroll = rememberScrollState()
            val strings = state.strings
            val entries = listOf(
                Triple("FlClash", ComposeGlyphs.PALETTE to strings.aboutCreditsUi, state.flClashRepositoryUrl),
                Triple("BlockAds", ComposeGlyphs.SHIELD_LOCK to strings.aboutCreditsCore, state.blockAdsRepositoryUrl),
                Triple("Bettbox", ComposeGlyphs.PHOTO to strings.aboutCreditsBettbox, state.bettboxRepositoryUrl),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSectionHeader(
                    title = strings.aboutCreditsProjects,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = entries.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val (name, detail, url) = entries[index]
                        val (glyph, description) = detail
                        ComposeListRow(
                            title = name,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = glyph,
                            trailing = {
                                TablerIcon(
                                    glyph = ComposeGlyphs.EXTERNAL_LINK,
                                    size = 20f,
                                    color = colors.onSurfaceVariant,
                                    styles = styles,
                                )
                            },
                            onClick = {
                                actions.onOpenLink(
                                    url,
                                    strings.linkCopyFallbackTemplate.fillTemplate(mapOf("url" to url)),
                                )
                            },
                            onPressedChange = onPressedChange,
                            subtitleContent = {
                                Column(
                                    Modifier.padding(top = 0.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ComposeText(
                                        text = description,
                                        style = styles.supporting(
                                            state.textScale,
                                            colors.onSurfaceVariant,
                                        ),
                                    )
                                    ComposeMetaChip(
                                        label = "GPL-3.0",
                                        colors = colors,
                                        textScale = state.textScale,
                                        styles = styles,
                                    )
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
            ComposeTopBar(
                title = strings.titleCredits,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
            )
        }
    }
}

@Composable
internal fun DisclaimerScreen(
    state: AboutUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            val scroll = rememberScrollState()
            val strings = state.strings
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = state.listTopPadding.dp),
            ) {
                Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                    ComposeCard(
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                        padding = PaddingValues(16.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TablerIcon(
                                    glyph = ComposeGlyphs.GAVEL,
                                    size = 26f,
                                    color = colors.primary,
                                    styles = styles,
                                )
                                ComposeText(
                                    text = strings.disclaimerReadFirst,
                                    style = styles.sectionTitle(state.textScale, colors.onSurface),
                                )
                            }
                            ComposeText(
                                text = strings.disclaimerIntro,
                                style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                            )
                            ComposeInlineNotice(
                                message = strings.disclaimerLawful,
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                glyphSize = 18f,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ComposeSectionHeader(
                    title = strings.aboutDisclaimerEntry,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                Box(Modifier.padding(start = 16.dp, end = 16.dp)) {
                    ComposeCard(
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                        padding = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 16.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TablerIcon(
                                    glyph = ComposeGlyphs.CIRCLE_CHECK,
                                    size = 18f,
                                    color = colors.success,
                                    styles = styles,
                                )
                                ComposeText(
                                    text = strings.disclaimerFirstRun,
                                    modifier = Modifier.weight(1f),
                                    style = styles.caption(state.textScale, colors.onSurfaceVariant),
                                )
                                ComposeMetaChip(
                                    label = strings.disclaimerImmutable,
                                    colors = colors,
                                    textScale = state.textScale,
                                    styles = styles,
                                )
                            }
                            ComposeText(
                                text = strings.agreementMessage,
                                style = styles.legalText(state.textScale, colors.onSurfaceVariant),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ComposeSectionHeader(
                    title = strings.disclaimerTerms,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                for (term in state.disclaimerTerms) {
                    ComposeSectionCard(modifier = Modifier.padding(top = 6.dp)) {
                        ComposeCard(
                            colors = colors,
                            modifier = Modifier.fillMaxWidth(),
                            padding = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 16.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ComposeText(
                                    text = term.title,
                                    style = styles.body(state.textScale, colors.onSurface, strong = true),
                                )
                                ComposeText(
                                    text = term.content,
                                    style = styles.legalText(state.textScale, colors.onSurfaceVariant),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.GAVEL,
                        size = 16f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    ComposeText(
                        text = strings.disclaimerSource,
                        modifier = Modifier.weight(1f),
                        style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                    )
                }
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
            ComposeTopBar(
                title = strings.titleDisclaimer,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
            )
        }
    }
}
