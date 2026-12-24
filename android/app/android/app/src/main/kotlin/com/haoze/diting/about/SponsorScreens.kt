package com.haoze.diting.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeGroupedIconButtons
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.cjkRowTitleOffset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SponsorScreen(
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
                SponsorHero(state, colors, styles)
                ComposeSectionHeader(
                    title = strings.sponsorScan,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PaymentCard(
                            asset = "flutter_assets/assets/pay/alipay_code.webp",
                            label = strings.sponsorAlipay,
                            state = state,
                            colors = colors,
                            styles = styles,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                actions.onShowQr(
                                    "flutter_assets/assets/pay/alipay_code.webp",
                                    strings.sponsorAlipay,
                                )
                            },
                        )
                        PaymentCard(
                            asset = "flutter_assets/assets/pay/wechatpay_code.webp",
                            label = strings.sponsorWechat,
                            state = state,
                            colors = colors,
                            styles = styles,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                actions.onShowQr(
                                    "flutter_assets/assets/pay/wechatpay_code.webp",
                                    strings.sponsorWechat,
                                )
                            },
                        )
                    }
                }

                ComposeSectionHeader(
                    title = strings.sponsorGithub,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        AboutLinkRow(
                            title = strings.sponsorReadme,
                            subtitle = state.sponsorReadmeUrl.replaceFirst("https://", ""),
                            glyph = ComposeGlyphs.LINK,
                            onClick = {
                                actions.onOpenLink(state.sponsorReadmeUrl, strings.sponsorReadmeCopied)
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

                ComposeSectionHeader(
                    title = strings.sponsorUsage,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    val texts = listOf(
                        strings.sponsorUsageNewFeatures,
                        strings.sponsorUsageBugs,
                        strings.sponsorUsageTokens,
                    )
                    ComposeCardList(count = texts.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        BulletRow(
                            text = texts[index],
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

                ComposeSectionHeader(
                    title = strings.sponsorFreeWays,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    val texts = listOf(
                        strings.sponsorFreeStar,
                        strings.sponsorFreeIssue,
                        strings.sponsorFreePr,
                        strings.sponsorFreeShare,
                    )
                    ComposeCardList(count = texts.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        BulletRow(
                            text = texts[index],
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

                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
            ComposeTopBar(
                title = strings.titleSponsor,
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
private fun SponsorHero(
    state: AboutUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val strings = state.strings
    Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(18.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ComposeIconBadge(
                        glyph = ComposeGlyphs.HEART,
                        color = colors.primaryContainer,
                        foregroundColor = colors.onPrimaryContainer,
                        styles = styles,
                        size = 52f,
                        glyphSize = 28f,
                    )
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ComposeText(
                            text = strings.sponsorSupportKicker,
                            style = styles.micro(state.textScale, colors.primary)
                                .copy(fontFeatureSettings = "tnum"),
                        )
                        ComposeText(
                            text = strings.sponsorBuyDrink,
                            style = styles.sectionTitle(state.textScale, colors.onSurface),
                        )
                    }
                }
                ComposeText(
                    text = strings.sponsorNote,
                    style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ComposeMetaChip(
                        label = strings.sponsorAlipay,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                    ComposeMetaChip(
                        label = strings.sponsorWechat,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                    ComposeMetaChip(
                        label = strings.sponsorNickname,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentCard(
    asset: String,
    label: String,
    state: AboutUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ComposeCard(
        colors = colors,
        modifier = modifier,
        onClick = onClick,
    ) {
        Box(Modifier.padding(12.dp)) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val bitmap = rememberAssetBitmap(asset)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        TablerIcon(
                            glyph = ComposeGlyphs.QRCODE,
                            size = 32f,
                            color = colors.primary,
                            styles = styles,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.QRCODE,
                        size = 16f,
                        color = colors.primary,
                        styles = styles,
                    )
                    ComposeText(
                        text = label,
                        style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}

@Composable
private fun BulletRow(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    ComposeListRow(
        title = text,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingContent = {
            ComposeText(
                text = "•",
                style = styles.body(textScale, colors.primary),
            )
        },
        onPressedChange = onPressedChange,
    )
}

@Composable
internal fun SponsorQrDialogContent(
    state: AboutUiState,
    assetPath: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val bitmap = rememberAssetBitmap(assetPath)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else {
                TablerIcon(
                    glyph = ComposeGlyphs.QRCODE,
                    size = 32f,
                    color = colors.primary,
                    styles = styles,
                )
            }
        }
        ComposeText(
            text = state.strings.sponsorNoteShort,
            style = styles.supporting(state.textScale, colors.onSurfaceVariant)
                .copy(textAlign = TextAlign.Center),
        )
    }
}

@Composable
internal fun SponsorListScreen(
    state: AboutUiState,
    recognition: AboutRecognitionState,
    newestFirst: Boolean,
    repository: AboutRecognitionRepository,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: AboutActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            val scroll = rememberScrollState()
            val strings = state.strings
            val members = recognition.members
            val listed = members ?: emptyList()
            val visible = if (newestFirst) listed.asReversed() else listed
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = state.listTopPadding.dp),
            ) {
                if (!recognition.hasMembers && recognition.isRefreshing) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeCircleLoading(color = colors.primary)
                    }
                } else if (!recognition.hasMembers) {
                    AboutNullStatus(
                        label = if (recognition.error == null) {
                            strings.recognitionEmpty
                        } else {
                            strings.recognitionLoadFailed
                        },
                        description = recognition.error ?: strings.recognitionEmptyBody,
                        actionLabel = if (recognition.error == null) {
                            strings.recognitionLoad
                        } else {
                            strings.recognitionRetry
                        },
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        onAction = actions.onRefreshRecognition,
                        isError = recognition.error != null,
                        minHeight = 320f,
                    )
                } else if (visible.isEmpty()) {
                    AboutNullStatus(
                        label = strings.recognitionNoMembers,
                        description = strings.recognitionNoMembersBody,
                        actionLabel = strings.recognitionRefreshShort,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        onAction = actions.onRefreshRecognition,
                        minHeight = 280f,
                    )
                } else {
                    ComposeSectionHeader(
                        title = "${strings.recognitionSponsorSection}（${visible.size}）",
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = visible.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val member = visible[index]
                            ComposeListRow(
                                title = member.name,
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingContent = {
                                    AboutAvatar(
                                        member = member,
                                        repository = repository,
                                        colors = colors,
                                        textScale = state.textScale,
                                        styles = styles,
                                    )
                                },
                                leadingSlotWidth = 48f,
                                titleContent = {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ComposeText(
                                            text = member.name,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .offset(y = cjkRowTitleOffset(member.name, state.textScale)),
                                            style = styles.rowTitle(
                                                state.textScale,
                                                colors.onSurface,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (member.count > 1) {
                                            Spacer(Modifier.width(8.dp))
                                            AboutStatusPill(
                                                label = "× ${member.count}",
                                                color = colors.primary.copy(alpha = 0.12f),
                                                foregroundColor = colors.primary,
                                                textScale = state.textScale,
                                                styles = styles,
                                                paddingH = 6f,
                                                paddingV = 1f,
                                                style = styles.micro(
                                                    state.textScale,
                                                    colors.primary,
                                                ).copy(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                },
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
                if (recognition.hasMembers) {
                    RecognitionFooter(
                        state = state,
                        recognition = recognition,
                        colors = colors,
                        styles = styles,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
            ComposeTopBar(
                title = strings.titleSponsorList,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
                actions = {
                    ComposeGroupedIconButtons(
                        actions = listOf(
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.REFRESH,
                                tooltip = strings.recognitionRefresh,
                                loading = recognition.isRefreshing,
                                onClick = actions.onRefreshRecognition,
                            ),
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.SORT_ASCENDING,
                                tooltip = if (newestFirst) {
                                    strings.recognitionSortAsc
                                } else {
                                    strings.recognitionSortDesc
                                },
                                selected = newestFirst,
                                onClick = actions.onToggleRecognitionSort,
                            ),
                        ),
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                },
            )
        }
    }
}

@Composable
private fun RecognitionFooter(
    state: AboutUiState,
    recognition: AboutRecognitionState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val strings = state.strings
    val parts = ArrayList<String>()
    if (recognition.error != null) {
        parts.add(recognition.error)
    } else if (recognition.fromCache) {
        parts.add(strings.recognitionCached)
    }
    val updatedAt = recognition.updatedAt
    if (updatedAt != null) {
        val formatted = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(updatedAt))
        parts.add(strings.recognitionLastUpdateTemplate.replace("{time}", formatted))
    }
    if (parts.isEmpty()) parts.add(strings.recognitionCloudNote)
    val hasError = recognition.error != null
    ComposeSectionNote(
        text = parts.joinToString(" · "),
        colors = colors,
        textScale = state.textScale,
        styles = styles,
        glyph = if (hasError) ComposeGlyphs.ALERT_CIRCLE else ComposeGlyphs.INFO_CIRCLE,
        accent = if (hasError) colors.error else colors.primary,
    )
}
