package com.haoze.diting.apprules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.ComposeAppListCardRow
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeDebouncedSearchField
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeOverflowMenuButton
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeTextButton
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.TonalIconButton
import kotlinx.coroutines.launch

@Composable
internal fun AppRulesMainHost(
    state: AppRulesUiState,
    styles: ComposeTextStyles,
    draft: AppRulesDraft,
    onDraftChange: (AppRulesDraft) -> Unit,
    selectedPackage: String?,
    onSelectPackage: (String?) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: AppFilter,
    onFilterChange: (AppFilter) -> Unit,
    sort: AppSort,
    onSortChange: (AppSort) -> Unit,
    apps: List<InstalledAppInfo>?,
    appsError: String?,
    onSave: () -> Unit,
    gateway: AppRulesRuleGateway,
    onOpenBlocked: () -> Unit,
    onOpenExcluded: () -> Unit,
    onRequestPermission: () -> Unit,
    showSnack: (String, Int) -> Unit,
    onFinish: () -> Unit,
) {
    val colors = state.colors
    val strings = state.strings
    val textScale = state.textScale
    val scope = rememberCoroutineScope()
    var addAllowDialog by remember { mutableStateOf(false) }
    var addRuleDialog by remember { mutableStateOf(false) }
    var newRuleKind by remember { mutableStateOf("block") }
    var deleteRule by remember { mutableStateOf<AppScopedRule?>(null) }
    var leaveDialog by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var scopedState by remember(selectedPackage) {
        mutableStateOf<ScopedRulesState>(ScopedRulesState.Loading)
    }

    LaunchedEffect(selectedPackage, reloadToken) {
        val packageName = selectedPackage ?: return@LaunchedEffect
        scopedState = ScopedRulesState.Loading
        scopedState = ScopedRulesState.Ready(gateway.load(packageName))
    }

    val app = selectedPackage?.let { packageName ->
        apps?.firstOrNull { it.packageName == packageName }
    }

    fun handleBack() {
        when {
            addAllowDialog -> addAllowDialog = false
            addRuleDialog -> addRuleDialog = false
            deleteRule != null -> deleteRule = null
            leaveDialog -> leaveDialog = false
            selectedPackage != null -> onSelectPackage(null)
            draft.dirty -> leaveDialog = true
            else -> onFinish()
        }
    }

    BackHandler { handleBack() }

    if (selectedPackage == null || app == null) {
        AppRulesMainList(
            state = state,
            styles = styles,
            draft = draft,
            onDraftChange = onDraftChange,
            query = query,
            onQueryChange = onQueryChange,
            filter = filter,
            onFilterChange = onFilterChange,
            sort = sort,
            onSortChange = onSortChange,
            apps = apps,
            appsError = appsError,
            onSave = onSave,
            onOpenBlocked = onOpenBlocked,
            onOpenExcluded = onOpenExcluded,
            onSelectPackage = onSelectPackage,
            onRequestPermission = onRequestPermission,
            onBack = ::handleBack,
        )
    } else {
        AppRulesDetailScreen(
            state = state,
            styles = styles,
            app = app,
            draft = draft,
            scopedState = scopedState,
            onAddDomain = { addAllowDialog = true },
            onDeleteDomain = { domain ->
                onDraftChange(draft.removeDomain(app.packageName, domain))
            },
            onAddRule = {
                newRuleKind = "block"
                addRuleDialog = true
            },
            onToggleRule = { rule ->
                scope.launch {
                    gateway.toggleRule(app.packageName, rule.kind, rule.id, !rule.enabled)
                    reloadToken += 1
                }
            },
            onDeleteRule = { deleteRule = it },
            onToggleFullBlock = { enabled ->
                scope.launch {
                    val next = gateway.setFullBlock(app.packageName, enabled)
                    reloadToken += 1
                    showSnack(
                        if (next) strings.fullBlockOn else strings.fullBlockOff,
                        ComposeBannerLevel.INFO,
                    )
                }
            },
            onBack = ::handleBack,
        )
    }

    if (addAllowDialog && app != null) {
        ComposeTextInputDialog(
            title = strings.addDomainTitle,
            label = strings.domainLabel,
            hint = strings.domainFieldHint,
            helper = strings.domainHint,
            confirmLabel = strings.add,
            cancelLabel = strings.appRulesCancel,
            colors = colors,
            textScale = textScale,
            styles = styles,
            bodyFieldStyle = true,
            onConfirm = { domain ->
                onDraftChange(draft.addDomain(app.packageName, domain))
                addAllowDialog = false
            },
            onDismiss = { addAllowDialog = false },
        )
    }

    if (addRuleDialog && app != null) {
        ComposeTextInputDialog(
            title = strings.addRuleTitle,
            label = strings.domainLabel,
            hint = strings.ruleFieldHint,
            helper = strings.ruleDomainHint,
            confirmLabel = strings.add,
            cancelLabel = strings.appRulesCancel,
            colors = colors,
            textScale = textScale,
            styles = styles,
            bodyFieldStyle = true,
            header = {
                ComposeSegmentedControl(
                    segments = listOf(
                        "block" to strings.blocklist,
                        "allow" to strings.allowlist,
                    ),
                    value = newRuleKind,
                    onChanged = { newRuleKind = it },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    track = colors.block,
                )
            },
            onConfirm = { pattern ->
                addRuleDialog = false
                val kind = newRuleKind
                scope.launch {
                    val ok = gateway.addRule(app.packageName, kind, pattern)
                    if (!ok) {
                        showSnack(strings.ruleExists, ComposeBannerLevel.INFO)
                        return@launch
                    }
                    reloadToken += 1
                    val kindLabel = if (kind == "allow") strings.ruleKindAllow else strings.ruleKindBlock
                    showSnack(strings.ruleAdded(kindLabel), ComposeBannerLevel.INFO)
                }
            },
            onDismiss = { addRuleDialog = false },
        )
    }

    deleteRule?.let { rule ->
        if (app != null) {
            AppRulesDeleteDialog(
                title = strings.deleteRuleTitle,
                message = rule.pattern,
                cancelLabel = strings.cancel,
                confirmLabel = strings.delete,
                colors = colors,
                textScale = textScale,
                styles = styles,
                onCancel = { deleteRule = null },
                onConfirm = {
                    deleteRule = null
                    scope.launch {
                        gateway.deleteRule(app.packageName, rule.kind, rule.id)
                        reloadToken += 1
                    }
                },
            )
        }
    }

    if (leaveDialog) {
        AppRulesUnsavedDialog(
            title = strings.saveChangesTitle,
            message = strings.saveChangesMessage,
            discardLabel = strings.discard,
            saveLabel = strings.save,
            colors = colors,
            textScale = textScale,
            styles = styles,
            onCancel = { leaveDialog = false },
            onDiscard = {
                leaveDialog = false
                onFinish()
            },
            onSave = {
                leaveDialog = false
                onSave()
                onFinish()
            },
        )
    }
}

@Composable
private fun AppRulesMainList(
    state: AppRulesUiState,
    styles: ComposeTextStyles,
    draft: AppRulesDraft,
    onDraftChange: (AppRulesDraft) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: AppFilter,
    onFilterChange: (AppFilter) -> Unit,
    sort: AppSort,
    onSortChange: (AppSort) -> Unit,
    apps: List<InstalledAppInfo>?,
    appsError: String?,
    onSave: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenExcluded: () -> Unit,
    onSelectPackage: (String?) -> Unit,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = state.colors
    val strings = state.strings
    val textScale = state.textScale
    val loading = apps == null && appsError == null
    val visible = appRulesVisibleApps(
        apps = apps.orEmpty(),
        query = query,
        filter = filter,
        sort = sort,
        draft = draft,
    )
    val labels = strings.appListLabels
    val menuItems = listOf(
        ComposeMenuItem(
            label = strings.filter,
            glyph = ComposeGlyphs.FILTER,
            subItems = AppFilter.entries.map { option ->
                ComposeMenuItem(
                    label = option.label(labels),
                    checked = option == filter,
                    onPressed = { onFilterChange(option) },
                )
            },
        ),
        ComposeMenuItem(
            label = strings.uiSort,
            glyph = ComposeGlyphs.SORT_ASCENDING,
            subItems = AppSort.entries.map { option ->
                ComposeMenuItem(
                    label = option.label(labels),
                    checked = option == sort,
                    onPressed = { onSortChange(option) },
                )
            },
        ),
        ComposeMenuItem(
            label = strings.save,
            glyph = ComposeGlyphs.CIRCLE_CHECK,
            onPressed = if (draft.dirty) onSave else null,
        ),
    )
    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = state.listTopPadding.dp),
        ) {
            item(key = "header") {
                Column {
                    ComposeSectionHeader(
                        title = strings.masterSection,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            ComposeSwitchRow(
                                title = strings.masterToggle,
                                subtitle = if (draft.configuredApps == 0) {
                                    strings.noConfigured
                                } else {
                                    strings.configuredSummary(draft.configuredApps, draft.totalDomains)
                                },
                                value = draft.master,
                                onChanged = { onDraftChange(draft.withMaster(it)) },
                                leadingGlyph = ComposeGlyphs.ROSETTE_DISCOUNT_CHECK,
                                leadingSlotWidth = ComposeTokens.APP_ICON_TILE_SIZE,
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
                    ComposeSectionHeader(
                        title = strings.moduleMore,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                ComposeListRow(
                                    title = strings.blockedApps,
                                    leadingGlyph = ComposeGlyphs.WIFI_OFF,
                                    leadingSlotWidth = ComposeTokens.APP_ICON_TILE_SIZE,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onClick = onOpenBlocked,
                                    onPressedChange = onPressedChange,
                                )
                            } else {
                                ComposeListRow(
                                    title = strings.excludedApps,
                                    leadingGlyph = ComposeGlyphs.LIST,
                                    leadingSlotWidth = ComposeTokens.APP_ICON_TILE_SIZE,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onClick = onOpenExcluded,
                                    onPressedChange = onPressedChange,
                                )
                            }
                        }
                    }
                    if (!loading && appsError == null && visible.isNotEmpty()) {
                        ComposeSectionHeader(
                            title = strings.appsCount(visible.size),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                    ComposeDebouncedSearchField(
                        hint = strings.search,
                        clearTooltip = strings.clearSearch,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        padding = PaddingValues(
                            start = 16.dp,
                            top = ComposeTokens.SEARCH_PADDING_TOP.dp,
                            end = 16.dp,
                            bottom = 12.dp,
                        ),
                        onChanged = onQueryChange,
                    )
                    if (loading) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ComposeCircleLoading(color = colors.primary)
                        }
                    } else if (appsError != null) {
                        ComposeNullStatus(
                            label = strings.appListUnavailable,
                            description = appsError,
                            illustration = ComposeEmptyIllustration.APPS,
                            minHeight = 280f,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            action = {
                                ComposeTextButton(
                                    label = strings.grantPermission,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    onClick = onRequestPermission,
                                )
                            },
                        )
                    }
                }
            }
            if (apps != null && appsError == null) {
                if (visible.isEmpty()) {
                    item(key = "empty") {
                        ComposeNullStatus(
                            label = if (apps.isEmpty()) strings.noConfigurableApps else strings.noMatch,
                            illustration = if (apps.isEmpty()) {
                                ComposeEmptyIllustration.APPS
                            } else {
                                ComposeEmptyIllustration.SEARCH
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                } else {
                    itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                        Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                            val configured = draft.isConfigured(app.packageName)
                            val domainCount = draft.domainsOf(app.packageName).size
                            ComposeAppListCardRow(
                                app = app,
                                colors = colors,
                                styles = styles,
                                textScale = textScale,
                                isFirst = index == 0,
                                isLast = index == visible.lastIndex,
                                separatorVisible = index != visible.lastIndex,
                                subtitle = strings.allowCount(app.packageName, domainCount),
                                trailing = if (configured || app.isSystem) {
                                    {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (configured) {
                                                ComposeMetaChip(
                                                    label = strings.configuredChip,
                                                    colors = colors,
                                                    textScale = textScale,
                                                    styles = styles,
                                                )
                                            }
                                            if (app.isSystem) {
                                                ComposeMetaChip(
                                                    label = strings.systemChip,
                                                    colors = colors,
                                                    textScale = textScale,
                                                    styles = styles,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                                onClick = { onSelectPackage(app.packageName) },
                            )
                        }
                    }
                }
            }
            item(key = "save") {
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeTonalButton(
                            label = strings.save,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            onClick = if (draft.dirty) onSave else null,
                        )
                    }
                    Spacer(Modifier.height(state.bottomInset.dp))
                }
            }
        }
        ComposeTopBar(
            title = strings.titleMain,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = onBack,
            actions = {
                ComposeOverflowMenuButton(
                    items = menuItems,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            },
        )
    }
}

@Composable
private fun AppRulesDetailScreen(
    state: AppRulesUiState,
    styles: ComposeTextStyles,
    app: InstalledAppInfo,
    draft: AppRulesDraft,
    scopedState: ScopedRulesState,
    onAddDomain: () -> Unit,
    onDeleteDomain: (String) -> Unit,
    onAddRule: () -> Unit,
    onToggleRule: (AppScopedRule) -> Unit,
    onDeleteRule: (AppScopedRule) -> Unit,
    onToggleFullBlock: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val colors = state.colors
    val strings = state.strings
    val textScale = state.textScale
    val domains = draft.domainsOf(app.packageName).sorted()
    val scopedResult = (scopedState as? ScopedRulesState.Ready)?.value
    val fullBlock = scopedResult?.fullBlock ?: false
    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = state.listTopPadding.dp),
        ) {
            item(key = "allow") {
                if (domains.isEmpty()) {
                    ComposeSectionHeader(
                        title = strings.allowDomainTitle(0),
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
                                tooltip = strings.addAllowDomain,
                                buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                                onClick = onAddDomain,
                            )
                        },
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, _ ->
                            ComposeListRow(
                                title = strings.noAllowDomains,
                                subtitle = strings.noAllowDomainsSubtitle,
                                leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = null,
                            )
                        }
                    }
                } else {
                    ComposeSectionHeader(
                        title = strings.allowDomainTitle(domains.size),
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
                                tooltip = strings.addAllowDomain,
                                buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                                onClick = onAddDomain,
                            )
                        },
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = domains.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val domain = domains[index]
                            ComposeListRow(
                                title = domain,
                                leadingGlyph = ComposeGlyphs.ROSETTE_DISCOUNT_CHECK,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                trailing = {
                                    ComposePlainIconButton(
                                        glyph = ComposeGlyphs.TRASH,
                                        colors = colors,
                                        textScale = textScale,
                                        styles = styles,
                                        tooltip = strings.deleteTooltip,
                                        onClick = { onDeleteDomain(domain) },
                                    )
                                },
                            )
                        }
                    }
                }
            }
            item(key = "scoped") {
                val scopedRules: List<AppScopedRule>? = scopedResult
                    ?.takeIf { it.available && it.all.isNotEmpty() }
                    ?.all
                val noticeTitle: String
                val noticeSubtitle: String
                if (scopedRules == null) {
                    when (scopedState) {
                        ScopedRulesState.Loading -> {
                            noticeTitle = strings.readingRules
                            noticeSubtitle = strings.wait
                        }
                        is ScopedRulesState.Ready -> {
                            val value = scopedState.value
                            when {
                                !value.available -> {
                                    noticeTitle = strings.ruleDbUnreadable
                                    noticeSubtitle = value.error.ifEmpty { strings.ruleDbUnavailable }
                                }
                                else -> {
                                    noticeTitle = strings.noScopedRules
                                    noticeSubtitle = strings.noScopedRulesSubtitle
                                }
                            }
                        }
                    }
                    ComposeSectionHeader(
                        title = strings.dnsScopeSection,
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
                                tooltip = strings.addDnsRule,
                                buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                                onClick = onAddRule,
                            )
                        },
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, _ ->
                            ComposeListRow(
                                title = noticeTitle,
                                subtitle = noticeSubtitle,
                                leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onClick = null,
                            )
                        }
                    }
                } else {
                    ComposeSectionHeader(
                        title = strings.scopedCount(scopedRules.size),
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
                                tooltip = strings.addDnsRule,
                                buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                                onClick = onAddRule,
                            )
                        },
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = scopedRules.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val rule = scopedRules[index]
                            val isAllow = rule.kind == "allow"
                            ComposeListRow(
                                title = rule.pattern,
                                subtitle = if (isAllow) strings.allowlistRow else strings.blocklistRow,
                                leadingGlyph = if (isAllow) ComposeGlyphs.ROSETTE_DISCOUNT_CHECK else ComposeGlyphs.SHIELD,
                                leadingColor = if (isAllow) colors.primary else colors.error,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (rule.important) {
                                            ComposeMetaChip(
                                                label = strings.important,
                                                colors = colors,
                                                textScale = textScale,
                                                styles = styles,
                                            )
                                        }
                                        ComposePlainIconButton(
                                            glyph = if (rule.enabled) ComposeGlyphs.CHECK else ComposeGlyphs.X,
                                            colors = colors,
                                            textScale = textScale,
                                            styles = styles,
                                            tooltip = if (rule.enabled) strings.disable else strings.enable,
                                            onClick = { onToggleRule(rule) },
                                        )
                                        ComposePlainIconButton(
                                            glyph = ComposeGlyphs.TRASH,
                                            colors = colors,
                                            textScale = textScale,
                                            styles = styles,
                                            tooltip = strings.deleteTooltip,
                                            onClick = { onDeleteRule(rule) },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
            item(key = "isolation") {
                Column {
                    ComposeSectionHeader(
                        title = strings.isolationSection,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = if (fullBlock) 2 else 1, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                ComposeSwitchRow(
                                    title = strings.fullBlockToggle,
                                    value = fullBlock,
                                    onChanged = onToggleFullBlock,
                                    leadingGlyph = ComposeGlyphs.WIFI_OFF,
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
                                    title = strings.fullBlockOnTitle,
                                    subtitle = strings.fullBlockOnBody,
                                    leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onClick = null,
                                )
                            }
                        }
                    }
                }
            }
            item(key = "bottom") {
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(24.dp))
                    Spacer(Modifier.height(state.bottomInset.dp))
                }
            }
        }
        ComposeTopBar(
            title = app.label,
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
