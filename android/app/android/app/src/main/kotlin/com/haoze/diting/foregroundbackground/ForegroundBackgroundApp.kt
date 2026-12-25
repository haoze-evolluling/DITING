package com.haoze.diting.foregroundbackground

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.rememberComposeTextStyles

private enum class ForegroundScreen { MAIN, IPV6, ROUTE_INCLUDE, ROUTE_EXCLUDE }

/** 「前后台行为」及其子页面（IPv6、自定义路由、排除路由）的 Compose 导航宿主。 */
@Composable
internal fun ForegroundBackgroundApp(
    state: ForegroundBackgroundUiState,
    store: ForegroundBehaviorStore,
    onRequestIgnoreBattery: () -> Unit,
    onFinish: () -> Unit,
) {
    val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
    val colors = state.colors
    val strings = state.strings
    var settings by remember { mutableStateOf(store.read()) }
    val stack = remember {
        mutableStateListOf<ForegroundScreen>().apply {
            add(ForegroundScreen.MAIN)
            when (state.initialScreen) {
                "ipv6" -> add(ForegroundScreen.IPV6)
                "routeInclude" -> add(ForegroundScreen.ROUTE_INCLUDE)
                "routeExclude" -> add(ForegroundScreen.ROUTE_EXCLUDE)
            }
        }
    }
    var addDialogOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    fun push(screen: ForegroundScreen) {
        stack.add(screen)
    }

    fun back() {
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            else -> onFinish()
        }
    }

    fun refresh(block: () -> Unit) {
        block()
        settings = store.read()
    }

    val routeKind = when (stack.last()) {
        ForegroundScreen.ROUTE_INCLUDE -> ForegroundRouteKind.INCLUDE
        ForegroundScreen.ROUTE_EXCLUDE -> ForegroundRouteKind.EXCLUDE
        else -> null
    }
    val currentRoutes = when (routeKind) {
        ForegroundRouteKind.INCLUDE -> settings.routeAddress
        ForegroundRouteKind.EXCLUDE -> settings.routeExcludeAddress
        null -> emptyList()
    }

    BackHandler(enabled = true) {
        when {
            addDialogOpen -> addDialogOpen = false
            deleteTarget != null -> deleteTarget = null
            else -> back()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {
        when (stack.last()) {
            ForegroundScreen.MAIN -> ForegroundBackgroundMainScreen(
                state = state,
                settings = settings,
                colors = colors,
                styles = styles,
                actions = ForegroundMainActions(
                    onBack = { back() },
                    onToggleAutoStartOnBoot = { value ->
                        refresh { store.setAutoStartOnBoot(value) }
                    },
                    onToggleAutoStartOnLaunch = { value ->
                        refresh { store.setAutoStartOnLaunch(value) }
                    },
                    onToggleVpnWatchdog = { value ->
                        refresh { store.setVpnWatchdog(value) }
                    },
                    onToggleBypassLan = { value ->
                        refresh { store.setBypassLan(value) }
                    },
                    onToggleHideFromRecents = { value ->
                        refresh { store.setHideFromRecents(value) }
                    },
                    onOpenIpv6 = { push(ForegroundScreen.IPV6) },
                    onOpenRouteInclude = { push(ForegroundScreen.ROUTE_INCLUDE) },
                    onOpenRouteExclude = { push(ForegroundScreen.ROUTE_EXCLUDE) },
                    onRequestIgnoreBattery = onRequestIgnoreBattery,
                ),
            )
            ForegroundScreen.IPV6 -> ForegroundBackgroundIpv6Screen(
                state = state,
                selected = settings.ipv6Mode,
                colors = colors,
                styles = styles,
                actions = ForegroundIpv6Actions(
                    onBack = { back() },
                    onSelect = { mode -> refresh { store.setIpv6Mode(mode) } },
                ),
            )
            ForegroundScreen.ROUTE_INCLUDE, ForegroundScreen.ROUTE_EXCLUDE -> {
                val kind = if (stack.last() == ForegroundScreen.ROUTE_INCLUDE) {
                    ForegroundRouteKind.INCLUDE
                } else {
                    ForegroundRouteKind.EXCLUDE
                }
                ForegroundBackgroundRouteScreen(
                    state = state,
                    kind = kind,
                    routes = currentRoutes,
                    colors = colors,
                    styles = styles,
                    actions = ForegroundRouteActions(
                        onBack = { back() },
                        onAdd = { addDialogOpen = true },
                        onDelete = { route -> deleteTarget = route },
                    ),
                )
            }
        }

        if (addDialogOpen && routeKind != null) {
            val existing = currentRoutes.toSet()
            ComposeTextInputDialog(
                title = strings.routeCidrAddTitle,
                label = strings.routeCidrLabel,
                hint = strings.routeCidrHint,
                helper = "",
                confirmLabel = strings.commonSave,
                cancelLabel = strings.configCancel,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                maxLength = 64,
                bodyFieldStyle = true,
                clearErrorOnEdit = true,
                validate = { raw ->
                    if (!isCidrText(raw)) {
                        strings.routeCidrInvalid
                    } else if (raw in existing) {
                        strings.routeCidrDuplicate
                    } else {
                        null
                    }
                },
                onConfirm = { value ->
                    addDialogOpen = false
                    refresh {
                        val next = currentRoutes + value
                        if (routeKind == ForegroundRouteKind.INCLUDE) {
                            store.setRouteAddress(next)
                        } else {
                            store.setRouteExcludeAddress(next)
                        }
                    }
                },
                onDismiss = { addDialogOpen = false },
            )
        }

        deleteTarget?.let { target ->
            if (routeKind != null) {
                ComposeAlertDialog(
                    dialog = ComposeNoticeDialog(
                        title = strings.commonDelete,
                        body = target,
                        confirmLabel = strings.commonDelete,
                        cancelLabel = strings.commonCancel,
                        destructive = true,
                        onConfirm = {
                            refresh {
                                val kind = routeKind
                                val next = currentRoutes.filterNot { it == target }
                                if (kind == ForegroundRouteKind.INCLUDE) {
                                    store.setRouteAddress(next)
                                } else {
                                    store.setRouteExcludeAddress(next)
                                }
                            }
                        },
                    ),
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onDismiss = { deleteTarget = null },
                )
            }
        }
    }
}
