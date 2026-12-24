package com.haoze.diting.httpsinspection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton

internal data class CaInfo(
    val available: Boolean = false,
    val installed: Boolean = false,
    val fingerprintSha256: String? = null,
    val pem: String? = null,
    val error: String? = null,
) {
    val ready: Boolean get() = available && installed

    companion object {
        fun fromMap(map: Map<*, *>?, errorText: String): CaInfo? {
            if (map == null) return null
            val rawError = map["error"]
            return CaInfo(
                available = map["available"] == true,
                installed = map["installed"] == true,
                fingerprintSha256 = map["fingerprintSha256"] as? String,
                pem = map["pem"] as? String,
                error = if (rawError is String) errorText else null,
            )
        }
    }
}

internal data class HttpsMainActions(
    val onBack: () -> Unit,
    val onToggleEnabled: (Boolean) -> Unit,
    val onOpenCa: () -> Unit,
    val onOpenApps: () -> Unit,
    val onOpenHostScope: () -> Unit,
    val onOpenBypass: () -> Unit,
    val onOpenAdvanced: () -> Unit,
)

internal data class HttpsAdvancedActions(
    val onBack: () -> Unit,
    val onToggleHttp3: (Boolean) -> Unit,
    val onToggleDot: (Boolean) -> Unit,
)

internal data class HttpsBypassActions(
    val onBack: () -> Unit,
    val onAdd: () -> Unit,
    val onDelete: (String) -> Unit,
)

internal data class HttpsCaActions(
    val onBack: () -> Unit,
    val onOpenGuide: () -> Unit,
    val onShowFingerprint: (String) -> Unit,
    val onShowPem: (String) -> Unit,
    val onDownload: () -> Unit,
    val onRegenerate: () -> Unit,
)

internal fun caProblem(strings: HttpsInspectionUiState.Strings, ca: CaInfo?): String = when {
    ca == null -> strings.checkingCa
    !ca.available -> strings.caMissing
    !ca.installed -> strings.caNotInstalled
    else -> strings.caReadyShort
}

internal fun caStatusText(strings: HttpsInspectionUiState.Strings, ca: CaInfo?): String = when {
    ca == null -> strings.checkingCa
    !ca.available -> strings.caStatusMissing
    !ca.installed -> strings.caStatusUntrusted
    else -> strings.caStatusTrusted
}

@Composable
internal fun HttpsInspectionMainScreen(
    state: HttpsInspectionUiState,
    settings: HttpsInspectionSettings,
    ca: CaInfo?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsMainActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val caReady = ca?.ready == true
    val enabled = caReady && settings.httpInspectionEnabled
    val caHint = if (!caReady) {
        caProblem(strings, ca)
    } else if (settings.packages.isEmpty()) {
        strings.noAppsHint
    } else {
        strings.selectedHint(settings.packages.size)
    }
    val appsHint = when {
        !caReady -> caHint
        settings.packages.isEmpty() -> strings.noApps
        else -> strings.selectedApps(settings.packages.size)
    }
    val hostSubtitle = if (settings.hostScopeRules.isEmpty()) {
        strings.hostScopeEmptySubtitle
    } else {
        strings.ruleCount(settings.hostScopeRules.size)
    }
    val bypassSubtitle = if (settings.bypassRules.isEmpty()) {
        strings.bypassEmpty
    } else {
        strings.ruleCount(settings.bypassRules.size)
    }
    val advancedSubtitle = if (!enabled) {
        strings.needEnable
    } else {
        val parts = buildList {
            if (settings.addressRulesEnabled) add(strings.advancedUrlShort)
            if (settings.http3Enabled) add(strings.advancedHttp3Short)
            if (settings.encryptedDnsBlockingEnabled) add(strings.advancedDotShort)
        }
        if (parts.isEmpty()) strings.advancedNone else strings.advancedSummary(parts.joinToString(" · "))
    }
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.groupStatus,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeSwitchRow(
                            title = strings.enable,
                            subtitle = caHint,
                            value = enabled,
                            onChanged = actions.onToggleEnabled,
                            leadingGlyph = ComposeGlyphs.LOCK,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        ComposeListRow(
                            title = strings.caCert,
                            subtitle = caStatusText(strings, ca),
                            leadingGlyph = ComposeGlyphs.ROSETTE_DISCOUNT_CHECK,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onClick = actions.onOpenCa,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
            ComposeSectionHeader(
                title = strings.groupSettings,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 4, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> ComposeListRow(
                            title = strings.targetApps,
                            subtitle = appsHint,
                            leadingGlyph = ComposeGlyphs.LIST,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onClick = actions.onOpenApps,
                            onPressedChange = onPressedChange,
                        )
                        1 -> ComposeListRow(
                            title = strings.hostScopePageTitle,
                            subtitle = hostSubtitle,
                            leadingGlyph = ComposeGlyphs.ROUTE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onClick = actions.onOpenHostScope,
                            onPressedChange = onPressedChange,
                        )
                        2 -> ComposeListRow(
                            title = strings.bypassPageTitle,
                            subtitle = bypassSubtitle,
                            leadingGlyph = ComposeGlyphs.ARROWS_SPLIT,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onClick = actions.onOpenBypass,
                            onPressedChange = onPressedChange,
                        )
                        else -> ComposeListRow(
                            title = strings.advancedTitle,
                            subtitle = advancedSubtitle,
                            leadingGlyph = ComposeGlyphs.ADJUSTMENTS,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onClick = actions.onOpenAdvanced,
                            onPressedChange = onPressedChange,
                        )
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
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun HttpsInspectionAdvancedScreen(
    state: HttpsInspectionUiState,
    settings: HttpsInspectionSettings,
    ca: CaInfo?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsAdvancedActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val caReady = ca?.ready == true
    val enabled = caReady && settings.httpInspectionEnabled
    val blockedHint = if (!caReady) caProblem(strings, ca) else strings.needEnable
    val http3 = enabled && settings.http3Enabled
    val dot = enabled && settings.encryptedDnsBlockingEnabled
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.protocolSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeSwitchRow(
                            title = strings.blockHttp3,
                            subtitle = if (!enabled) blockedHint else strings.blockHttp3Subtitle,
                            value = http3,
                            onChanged = if (enabled) actions.onToggleHttp3 else null,
                            leadingGlyph = ComposeGlyphs.BAN,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            subtitleMaxLines = 2,
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        ComposeSwitchRow(
                            title = strings.blockDot,
                            subtitle = if (!enabled) blockedHint else strings.blockDotSubtitle,
                            value = dot,
                            onChanged = if (enabled) actions.onToggleDot else null,
                            leadingGlyph = ComposeGlyphs.LOCK,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            subtitleMaxLines = 2,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.advancedTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun HttpsInspectionBypassScreen(
    state: HttpsInspectionUiState,
    rules: Set<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsBypassActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val sorted = rules.sorted()
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            if (sorted.isEmpty()) {
                ComposeSectionHeader(
                    title = strings.bypassTitle(0),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    actions = {
                        TonalIconButton(
                            glyph = ComposeGlyphs.PLUS,
                            iconSize = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.bypassAddTitle,
                            onClick = actions.onAdd,
                            buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                        )
                    },
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.bypassEmpty,
                            leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                ComposeSectionHeader(
                    title = strings.bypassTitle(sorted.size),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    actions = {
                        TonalIconButton(
                            glyph = ComposeGlyphs.PLUS,
                            iconSize = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.bypassAddTitle,
                            onClick = actions.onAdd,
                            buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                        )
                    },
                )
                Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                    ComposeCardList(count = sorted.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val rule = sorted[index]
                        ComposeListRow(
                            title = rule,
                            leadingGlyph = ComposeGlyphs.ARROWS_SPLIT,
                            leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            titleMaxLines = 1,
                            onPressedChange = onPressedChange,
                            trailing = {
                                ComposePlainIconButton(
                                    glyph = ComposeGlyphs.TRASH,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    tooltip = strings.delete,
                                    iconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                                    onClick = { actions.onDelete(rule) },
                                )
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.bypassPageTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun HttpsInspectionCaScreen(
    state: HttpsInspectionUiState,
    ca: CaInfo?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsCaActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    Box(Modifier.fillMaxSize().background(colors.page)) {
        if (ca == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ComposeCircleLoading(color = colors.primary)
            }
        } else {
            val statusTitle = when {
                !ca.available -> strings.caStatusMissing
                !ca.installed -> strings.caStatusUntrusted
                else -> strings.caStatusTrusted
            }
            val scrollState = rememberScrollState()
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSectionHeader(
                    title = strings.caSectionStatus,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    val fingerprint = ca.fingerprintSha256
                    val pem = ca.pem
                    val total = 3 + (if (ca.error != null) 1 else 0)
                    ComposeCardList(count = total, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        when {
                            index == 0 -> ComposeListRow(
                                title = strings.caRootStatus,
                                subtitle = statusTitle,
                                leadingGlyph = if (ca.ready) {
                                    ComposeGlyphs.ROSETTE_DISCOUNT_CHECK
                                } else {
                                    ComposeGlyphs.ALERT_TRIANGLE
                                },
                                leadingColor = if (ca.ready) colors.onSurfaceVariant else colors.warning,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                trailing = {
                                    HttpsStatusPill(
                                        label = if (ca.ready) strings.caVerified else strings.caUnverified,
                                        color = if (ca.ready) colors.success else colors.warning,
                                        colors = colors,
                                        textScale = textScale,
                                        styles = styles,
                                    )
                                },
                            )
                            ca.error != null && index == 1 -> ComposeListRow(
                                title = strings.caReadFailed,
                                subtitle = ca.error,
                                leadingGlyph = ComposeGlyphs.ALERT_TRIANGLE,
                                leadingColor = colors.error,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                subtitleMaxLines = 3,
                                onPressedChange = onPressedChange,
                            )
                            index == total - 2 -> ComposeListRow(
                                title = strings.caFingerprint,
                                subtitle = if (fingerprint == null) strings.caNoFingerprint else strings.caFingerprintSubtitle,
                                leadingGlyph = ComposeGlyphs.KEY,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = if (fingerprint == null) null else ({ actions.onShowFingerprint(fingerprint) }),
                                onPressedChange = onPressedChange,
                            )
                            else -> ComposeListRow(
                                title = strings.caViewPem,
                                leadingGlyph = ComposeGlyphs.COPY,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = if (pem == null) null else ({ actions.onShowPem(pem) }),
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
                ComposeSectionHeader(
                    title = strings.caSectionActions,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 3, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        when (index) {
                            0 -> ComposeListRow(
                                title = strings.caGuide,
                                leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = actions.onOpenGuide,
                                onPressedChange = onPressedChange,
                            )
                            1 -> ComposeListRow(
                                title = strings.caDownload,
                                leadingGlyph = ComposeGlyphs.DOWNLOAD,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = actions.onDownload,
                                onPressedChange = onPressedChange,
                                trailing = {
                                    ComposeText(
                                        text = if (ca.installed) strings.caInstalled else strings.caNotInstalledLabel,
                                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                                        maxLines = 1,
                                    )
                                },
                            )
                            else -> ComposeListRow(
                                title = strings.caRegenerate,
                                leadingGlyph = ComposeGlyphs.REFRESH,
                                leadingColor = colors.error,
                                titleColor = colors.error,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = actions.onRegenerate,
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
        }
        ComposeTopBar(
            title = strings.caTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun HttpsInspectionCaGuideScreen(
    state: HttpsInspectionUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            GuideSection(title = strings.caWhyTitle, colors = colors, textScale = textScale, styles = styles) {
                GuideItem(strings.caWhyBody, colors, textScale, styles)
            }
            GuideSection(title = strings.caStepsTitle, colors = colors, textScale = textScale, styles = styles) {
                GuideItem(strings.caStep1, colors, textScale, styles)
                GuideItem(strings.caStep2, colors, textScale, styles)
                GuideItem(strings.caStep3, colors, textScale, styles)
                GuideItem(strings.caStep4, colors, textScale, styles)
            }
            GuideSection(title = strings.caWhichAppsTitle, colors = colors, textScale = textScale, styles = styles) {
                GuideItem(strings.caWhichAppsBody, colors, textScale, styles)
                GuideWarning(strings.caWhichAppsWarning, colors, textScale, styles)
            }
            GuideSection(title = strings.caRiskTitle, colors = colors, textScale = textScale, styles = styles) {
                GuideWarning(strings.caRiskWarning, colors, textScale, styles)
                GuideItem(strings.caRiskPinning, colors, textScale, styles)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.caGuideTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = onBack,
        )
    }
}

@Composable
private fun GuideSection(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    content: @Composable () -> Unit,
) {
    ComposeSectionHeader(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
    ) {
        content()
    }
}

@Composable
private fun GuideItem(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    Box(Modifier.padding(bottom = 8.dp)) {
        ComposeText(
            text = text,
            style = styles.bodyReading(textScale, colors.onSurface),
        )
    }
}

@Composable
private fun GuideWarning(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    Box(Modifier.padding(vertical = 8.dp)) {
        ComposeCard(
            colors = colors,
            padding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ComposeText(
                text = text,
                style = styles.legalText(textScale, colors.error),
            )
        }
    }
}

@Composable
internal fun HttpsStatusPill(
    label: String,
    color: Color,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.badge(textScale, color),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
