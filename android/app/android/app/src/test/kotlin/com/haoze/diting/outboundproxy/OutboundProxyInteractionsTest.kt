package com.haoze.diting.outboundproxy

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.proxy.ProxyConfig
import com.haoze.diting.proxy.ProxyProtocol
import com.haoze.diting.proxy.ProxyScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OutboundProxyInteractionsTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = OutboundProxyUiState.default().copy(
        topInset = 24f,
        listTopPadding = 96f,
        bottomInset = 16f,
        showBack = true,
    )

    private fun actions(
        onPickApp: () -> Unit = {},
        onOpenTargets: () -> Unit = {},
        onSave: () -> Unit = {},
        onReset: () -> Unit = {},
        onToggle: (Boolean) -> Unit = {},
        onScopeChange: (ProxyScope) -> Unit = {},
        onProtocolChange: (ProxyProtocol) -> Unit = {},
    ) = OutboundProxyMainActions(
        onBack = {},
        onHostChange = {},
        onPortChange = {},
        onUsernameChange = {},
        onPasswordChange = {},
        onToggle = onToggle,
        onPickApp = onPickApp,
        onScopeChange = onScopeChange,
        onProtocolChange = onProtocolChange,
        onOpenTargets = onOpenTargets,
        onSave = onSave,
        onReset = onReset,
        onHostHelper = {},
    )

    @Test
    fun clickingProxyAppOpensAppsPage() {
        var picked = false
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(),
                    appLabel = "",
                    host = "127.0.0.1",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = null,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onPickApp = { picked = true }),
                )
            }
        }
        rule.onNodeWithText("代理应用").performClick()
        assertEquals(true, picked)
    }

    @Test
    fun targetsRowOnlyAppearsInAppsScope() {
        var opened = false
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(scope = ProxyScope.APPS, targetPackages = setOf("com.a")),
                    appLabel = "Proxy",
                    host = "127.0.0.1",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = null,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onOpenTargets = { opened = true }),
                )
            }
        }
        rule.onNodeWithText("已选择 1 个应用").assertExists()
        rule.onNodeWithText("走代理的应用").performClick()
        assertEquals(true, opened)
    }

    @Test
    fun scopeOptionsMenuReportsSelection() {
        var selected: ProxyScope? = null
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(),
                    appLabel = "",
                    host = "127.0.0.1",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = null,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onScopeChange = { selected = it }),
                )
            }
        }
        rule.onNodeWithText("全部应用").performClick()
        rule.onNodeWithText("仅选中应用").performClick()
        assertEquals(ProxyScope.APPS, selected)
    }

    @Test
    fun resetMenuReportsReset() {
        var reset = false
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(),
                    appLabel = "",
                    host = "127.0.0.1",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = null,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onReset = { reset = true }),
                )
            }
        }
        rule.onNodeWithText(String(Character.toChars(ComposeGlyphs.DOTS)), useUnmergedTree = true)
            .performClick()
        rule.onNodeWithText("重置出站代理").performClick()
        assertEquals(true, reset)
    }

    @Test
    fun toggleRowReportsNewValue() {
        var toggled: Boolean? = null
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(),
                    appLabel = "",
                    host = "127.0.0.1",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = null,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onToggle = { toggled = it }),
                )
            }
        }
        rule.onNodeWithText("启用出站代理功能").performClick()
        assertEquals(true, toggled)
    }

    @Test
    fun saveButtonReportsSaveAndShowsValidation() {
        var saved = false
        rule.setContent {
            ComposePopupHost {
                OutboundProxyMainScreen(
                    state = state(),
                    config = ProxyConfig(enabled = true),
                    appLabel = "",
                    host = "bad",
                    port = "7890",
                    username = "",
                    password = "",
                    saving = false,
                    validation = "代理地址仅支持 127.0.0.1 或 ::1",
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions(onSave = { saved = true }),
                )
            }
        }
        rule.onNodeWithText("代理地址仅支持 127.0.0.1 或 ::1").assertExists()
        rule.onNodeWithText("保存").performClick()
        assertEquals(true, saved)
    }

    @Test
    fun appsPageReportsPickedPackage() {
        var picked: String? = null
        val apps = listOf(
            InstalledAppInfo("com.a", "App A", false),
            InstalledAppInfo("com.b", "App B", false),
        )
        rule.setContent {
            ComposePopupHost {
                OutboundProxyAppsScreen(
                    state = state(),
                    selectedPackage = "com.b",
                    apps = apps,
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    onBack = {},
                    onPick = { picked = it },
                )
            }
        }
        rule.onNodeWithText("App A").performClick()
        assertEquals("com.a", picked)
    }

    @Test
    fun targetsPageTogglesSelection() {
        var selected: Set<String>? = null
        val apps = listOf(
            InstalledAppInfo("com.a", "App A", false),
            InstalledAppInfo("com.b", "App B", false),
        )
        rule.setContent {
            ComposePopupHost {
                OutboundProxyTargetsScreen(
                    state = state(),
                    apps = apps,
                    selected = setOf("com.b"),
                    colors = state().colors,
                    styles = rememberComposeTextStyles(null, null),
                    onBack = {},
                    onSelectionChange = { selected = it },
                )
            }
        }
        rule.onNodeWithText("App A").performClick()
        assertEquals(setOf("com.a", "com.b"), selected)
        assertNull(null)
    }
}
