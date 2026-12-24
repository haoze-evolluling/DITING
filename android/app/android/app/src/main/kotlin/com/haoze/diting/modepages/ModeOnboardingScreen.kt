package com.haoze.diting.modepages

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTonalButtonBar
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.fillTemplate
import kotlinx.coroutines.launch

private val OnboardingEaseOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private val OnboardingEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private const val ONBOARDING_STEPS = 3

internal data class ModeOnboardingActions(
    val onBack: () -> Unit,
    val onSkip: () -> Unit,
    val onFinish: () -> Unit,
    val onRequestPermission: (ModePermission) -> Unit,
)

private data class PermissionSpec(
    val permission: ModePermission,
    val glyph: Int,
    val name: String,
    val level: String,
    val detail: String,
)

@Composable
internal fun ModeOnboardingScreen(
    state: ModeOnboardingUiState,
    modeKey: String,
    permissionStates: Map<ModePermission, Boolean>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ModeOnboardingActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val pagerState = rememberPagerState(pageCount = { ONBOARDING_STEPS })
        val page = pagerState.currentPage
        val scope = rememberCoroutineScope()
        fun goTo(index: Int) {
            if (index < 0 || index >= ONBOARDING_STEPS) return
            scope.launch {
                pagerState.animateScrollToPage(
                    page = index,
                    animationSpec = tween(300, easing = OnboardingEaseOutCubic),
                )
            }
        }
        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = state.listTopPadding.dp),
            ) {
                StepIndicator(steps = ONBOARDING_STEPS, current = page, colors = colors)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { index ->
                    when (index) {
                        0 -> ChooseModeStep(state, modeKey, colors, styles)
                        1 -> PermissionStep(state, modeKey, permissionStates, colors, styles, actions)
                        else -> FinishStep(state, modeKey, colors, styles)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (page > 0) {
                        ComposeTonalButtonBar(
                            label = state.strings.prev,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            onClick = { goTo(page - 1) },
                            modifier = Modifier.weight(1f),
                            glyph = ComposeGlyphs.CHEVRON_LEFT,
                        )
                    }
                    val last = page == ONBOARDING_STEPS - 1
                    ComposeTonalButtonBar(
                        label = if (last) state.strings.start else state.strings.next,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        onClick = {
                            if (last) actions.onFinish() else goTo(page + 1)
                        },
                        modifier = Modifier.weight(2f),
                        glyph = if (last) ComposeGlyphs.CHECK else ComposeGlyphs.CHEVRON_RIGHT,
                    )
                }
            }
            ComposeTopBar(
                title = state.strings.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.showBack,
                onBack = actions.onBack,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.X,
                        iconSize = com.haoze.diting.composeshared.ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.strings.skip,
                        onClick = actions.onSkip,
                    )
                },
            )
        }
    }
}

@Composable
private fun StepIndicator(steps: Int, current: Int, colors: ComposeColors) {
    val density = LocalDensity.current.density
    val shape = androidx.compose.runtime.remember(density) {
        val radius = 24f * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (index in 0 until steps) {
            val target = when {
                index == current -> colors.primary
                index < current -> colors.primary.copy(alpha = 0.4f)
                else -> colors.surfaceContainerHighest
            }
            val animated by animateColorAsState(
                targetValue = target,
                animationSpec = tween(200, easing = OnboardingEaseOut),
                label = "step-indicator-$index",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(shape)
                    .background(animated),
            )
        }
    }
}

@Composable
private fun ChooseModeStep(
    state: ModeOnboardingUiState,
    modeKey: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val mode = state.modeData(modeKey)
    StepScaffold(
        glyph = ComposeGlyphs.byName(mode.glyphName),
        title = mode.chosenTitle,
        description = mode.summary,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
    ) {
        TipCard(
            glyph = ComposeGlyphs.INFO_CIRCLE,
            title = state.strings.changeable,
            detail = state.strings.changeableBody,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        TipCard(
            glyph = ComposeGlyphs.STACK_2,
            title = state.strings.sharedRules,
            detail = state.strings.sharedRulesBody,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        TipCard(
            glyph = ComposeGlyphs.ARROWS_EXCHANGE,
            title = state.strings.exclusive,
            detail = state.strings.exclusiveBody,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
    }
}

@Composable
private fun PermissionStep(
    state: ModeOnboardingUiState,
    modeKey: String,
    permissionStates: Map<ModePermission, Boolean>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ModeOnboardingActions,
) {
    val strings = state.strings
    val mode = state.modeData(modeKey)
    val specs = buildList {
        if (mode.hasVpn) {
            add(
                PermissionSpec(
                    permission = ModePermission.VPN,
                    glyph = ComposeGlyphs.SHIELD_LOCK,
                    name = strings.permVpn,
                    level = strings.permRequired,
                    detail = if (modeKey == "express") {
                        strings.permVpnExpressBody
                    } else {
                        strings.permVpnNormalBody
                    },
                ),
            )
        }
        add(
            PermissionSpec(
                permission = ModePermission.NOTIFICATION,
                glyph = ComposeGlyphs.INFO_CIRCLE,
                name = strings.permNotification,
                level = strings.permRequired,
                detail = strings.permNotificationBody,
            ),
        )
        add(
            PermissionSpec(
                permission = ModePermission.APP_LIST,
                glyph = ComposeGlyphs.LIST,
                name = strings.permAppList,
                level = strings.permOptional,
                detail = strings.permAppListBody,
            ),
        )
        add(
            PermissionSpec(
                permission = ModePermission.BATTERY,
                glyph = ComposeGlyphs.BOLT,
                name = strings.permBattery,
                level = strings.permOptional,
                detail = strings.permBatteryBody,
            ),
        )
    }
    val loaded = permissionStates.isNotEmpty()
    val grantedCount = specs.count { permissionStates[it.permission] == true }
    val description = if (!loaded) {
        strings.permAllLocal
    } else {
        strings.permGrantedCountTemplate.fillTemplate(
            mapOf(
                "granted" to grantedCount.toString(),
                "total" to specs.size.toString(),
            ),
        )
    }
    StepScaffold(
        glyph = ComposeGlyphs.LOCK,
        title = strings.permNeeded,
        description = description,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
    ) {
        for (spec in specs) {
            PermissionRow(
                spec = spec,
                state = permissionStates[spec.permission],
                strings = strings,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                onRequest = { actions.onRequestPermission(spec.permission) },
            )
        }
    }
}

@Composable
private fun FinishStep(
    state: ModeOnboardingUiState,
    modeKey: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val mode = state.modeData(modeKey)
    StepScaffold(
        glyph = ComposeGlyphs.CIRCLE_CHECK,
        title = state.strings.ready,
        description = state.strings.readyBody,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
    ) {
        for ((index, tip) in mode.tips.withIndex()) {
            TipCard(
                glyph = ComposeGlyphs.CHECK,
                title = state.strings.tipIndexTemplate.fillTemplate(
                    mapOf("index" to (index + 1).toString()),
                ),
                detail = tip,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
            )
        }
    }
}

@Composable
private fun StepScaffold(
    glyph: Int,
    title: String,
    description: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minHeight = maxHeight
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minHeight)
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ComposeIconBadge(
                glyph = glyph,
                color = colors.primary.copy(alpha = 0.12f),
                foregroundColor = colors.primary,
                styles = styles,
                size = 88f,
                glyphSize = 40f,
            )
            Spacer(Modifier.height(16.dp))
            ComposeText(
                text = title,
                modifier = Modifier.fillMaxWidth(),
                style = styles.pageTitle(textScale, colors.onSurface).copy(
                    textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(6.dp))
            ComposeText(
                text = description,
                modifier = Modifier.fillMaxWidth(),
                style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                    textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(18.dp))
            content()
        }
    }
}

@Composable
private fun TipCard(
    glyph: Int,
    title: String,
    detail: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        padding = PaddingValues(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            TablerIcon(
                glyph = glyph,
                size = 20f,
                color = colors.primary,
                styles = styles,
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ComposeText(
                    text = title,
                    style = styles.body(textScale, colors.onSurface, strong = true),
                )
                ComposeText(
                    text = detail,
                    style = styles.caption(textScale, colors.onSurfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    spec: PermissionSpec,
    state: Boolean?,
    strings: ModeOnboardingUiState.Strings,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onRequest: () -> Unit,
) {
    val granted = state == true
    val required = spec.level == strings.permRequired
    val statusLabel = when (state) {
        true -> strings.permGranted
        false -> strings.permDenied
        null -> strings.permUnknown
    }
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        padding = PaddingValues(14.dp),
        onClick = if (granted) null else onRequest,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ComposeIconBadge(
                glyph = if (granted) ComposeGlyphs.CIRCLE_CHECK else spec.glyph,
                size = 44f,
                glyphSize = 22f,
                color = if (granted) colors.primaryContainer else colors.surfaceContainerHigh,
                foregroundColor = if (granted) colors.onPrimaryContainer else colors.primary,
                styles = styles,
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ComposeText(
                        text = spec.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = styles.body(textScale, colors.onSurface, strong = true),
                        maxLines = 1,
                    )
                    ComposeTonalChip(
                        label = spec.level,
                        color = if (required) colors.errorContainer else colors.secondaryContainer,
                        foregroundColor = if (required) {
                            colors.onErrorContainer
                        } else {
                            colors.onSecondaryContainer
                        },
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeTonalChip(
                        label = statusLabel,
                        color = if (granted) colors.secondaryContainer else colors.surfaceContainerHighest,
                        foregroundColor = if (granted) {
                            colors.onSecondaryContainer
                        } else {
                            colors.onSurfaceVariant
                        },
                        textScale = textScale,
                        styles = styles,
                    )
                }
                ComposeText(
                    text = spec.detail,
                    style = styles.caption(textScale, colors.onSurfaceVariant),
                )
            }
            if (!granted) {
                Box(Modifier.padding(top = 2.dp)) {
                    ComposeTonalButtonBar(
                        label = strings.permGrant,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = onRequest,
                    )
                }
            }
        }
    }
}
