package com.haoze.diting.httpsinspection

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HttpsInspectionInteractionsTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = HttpsInspectionUiState.default().copy(
        chrome = HttpsInspectionUiState.default().chrome.copy(
            topInset = 24f,
            listTopPadding = 96f,
            bottomInset = 16f,
            showBack = true,
        ),
    )

    private fun glyph(glyph: Int) = String(Character.toChars(glyph))

    private fun mainActions(
        onToggleEnabled: (Boolean) -> Unit = {},
        onOpenCa: () -> Unit = {},
        onOpenApps: () -> Unit = {},
        onOpenHostScope: () -> Unit = {},
        onOpenBypass: () -> Unit = {},
        onOpenAdvanced: () -> Unit = {},
    ) = HttpsMainActions(
        onBack = {},
        onToggleEnabled = onToggleEnabled,
        onOpenCa = onOpenCa,
        onOpenApps = onOpenApps,
        onOpenHostScope = onOpenHostScope,
        onOpenBypass = onOpenBypass,
        onOpenAdvanced = onOpenAdvanced,
    )

    @Test
    fun mainRowsReportNavigationAndUntrustedHint() {
        var ca = false
        var apps = false
        var host = false
        var bypass = false
        var advanced = false
        var toggled: Boolean? = null
        val s = state()
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionMainScreen(
                    state = s,
                    settings = HttpsInspectionSettings(packages = setOf("com.a")),
                    ca = CaInfo(available = true, installed = false),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = mainActions(
                        onToggleEnabled = { toggled = it },
                        onOpenCa = { ca = true },
                        onOpenApps = { apps = true },
                        onOpenHostScope = { host = true },
                        onOpenBypass = { bypass = true },
                        onOpenAdvanced = { advanced = true },
                    ),
                )
            }
        }
        rule.onAllNodesWithText("证书已生成但未安装到系统信任存储").assertCountEquals(2)
        rule.onNodeWithText("未选择目标应用，仅保留 DNS 过滤").assertDoesNotExist()
        rule.onNodeWithText("未配置自定义绕过规则").assertExists()
        rule.onNodeWithText("沿用默认：检查白名单应用访问的公共 80/443 主机").assertExists()
        rule.onNodeWithText("启用 HTTPS 检查").performClick()
        assertEquals(true, toggled)
        rule.onNodeWithText("CA 证书").performClick()
        rule.onNodeWithText("目标应用").performClick()
        rule.onNodeWithText("域名范围").performClick()
        rule.onNodeWithText("绕过规则").performClick()
        rule.onNodeWithText("高级设置").performClick()
        assertTrue(ca && apps && host && bypass && advanced)
    }

    @Test
    fun mainEnabledShowsCountsAndAdvancedSummary() {
        val s = state()
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionMainScreen(
                    state = s,
                    settings = HttpsInspectionSettings(
                        httpInspectionEnabled = true,
                        packages = setOf("com.a", "com.b"),
                        hostScopeRules = listOf("a.com", "!b.com"),
                        bypassRules = setOf("x.com"),
                        addressRulesEnabled = true,
                        http3Enabled = true,
                    ),
                    ca = CaInfo(available = true, installed = true),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = mainActions(),
                )
            }
        }
        rule.onNodeWithText("已选 2 个应用，其余直接转发").assertExists()
        rule.onNodeWithText("已生成且已被系统信任").assertExists()
        rule.onNodeWithText("已选择 2 个应用").assertExists()
        rule.onNodeWithText("2 条规则").assertExists()
        rule.onNodeWithText("1 条规则").assertExists()
        rule.onNodeWithText("已启用 URL 规则 · HTTP/3 (QUIC)").assertExists()
    }

    @Test
    fun advancedDisabledIgnoresClicksAndEnabledToggles() {
        val s = state()
        var http3: Boolean? = null
        var dot: Boolean? = null
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionAdvancedScreen(
                    state = s,
                    settings = HttpsInspectionSettings(),
                    ca = CaInfo(available = true, installed = false),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsAdvancedActions(
                        onBack = {},
                        onToggleHttp3 = { http3 = it },
                        onToggleDot = { dot = it },
                    ),
                )
            }
        }
        rule.onAllNodesWithText("证书已生成但未安装到系统信任存储").assertCountEquals(2)
        rule.onNodeWithText("拦截 HTTP/3 (QUIC)").performClick()
        rule.onNodeWithText("阻断加密 DNS (DoT)").performClick()
        assertNull(http3)
        assertNull(dot)
    }

    @Test
    fun advancedEnabledTogglesReportValues() {
        val s = state()
        var http3: Boolean? = null
        var dot: Boolean? = null
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionAdvancedScreen(
                    state = s,
                    settings = HttpsInspectionSettings(httpInspectionEnabled = true),
                    ca = CaInfo(available = true, installed = true),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsAdvancedActions(
                        onBack = {},
                        onToggleHttp3 = { http3 = it },
                        onToggleDot = { dot = it },
                    ),
                )
            }
        }
        rule.onNodeWithText("阻断 QUIC 促使回退至 TCP 以便解密；若异常请关闭").assertExists()
        rule.onNodeWithText("阻断 TCP 853 端口，防止绕过域名规则").assertExists()
        rule.onNodeWithText("拦截 HTTP/3 (QUIC)").performClick()
        rule.onNodeWithText("阻断加密 DNS (DoT)").performClick()
        assertEquals(true, http3)
        assertEquals(true, dot)
    }

    @Test
    fun bypassPageAddsAndDeletesRules() {
        val s = state()
        var added = false
        var deleted: String? = null
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionBypassScreen(
                    state = s,
                    rules = setOf("a.com", "b.com"),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsBypassActions(
                        onBack = {},
                        onAdd = { added = true },
                        onDelete = { deleted = it },
                    ),
                )
            }
        }
        rule.onNodeWithText("HTTPS 绕过规则（2）").assertExists()
        rule.onNodeWithText("a.com").assertExists()
        rule.onNodeWithText("b.com").assertExists()
        rule.onNodeWithText(glyph(ComposeGlyphs.PLUS), useUnmergedTree = true).performClick()
        assertTrue(added)
        rule.onAllNodesWithText(glyph(ComposeGlyphs.TRASH), useUnmergedTree = true)[0].performClick()
        assertEquals("a.com", deleted)
    }

    @Test
    fun hostScopePageShowsRulesAndEmptyState() {
        val s = state()
        var added = false
        var deleted: String? = null
        var reordered: Pair<Int, Int>? = null
        val actions = HttpsHostScopeActions(
            onBack = {},
            onAdd = { added = true },
            onDelete = { deleted = it },
            onReorder = { from, to -> reordered = from to to },
        )
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionHostScopeScreen(
                    state = s,
                    rules = listOf("a.com", "!b.com"),
                    feedback = null,
                    applying = false,
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions,
                )
            }
        }
        rule.onNodeWithText("检查域名范围（2）").assertExists()
        rule.onNodeWithText("a.com").assertExists()
        rule.onNodeWithText("!b.com").assertExists()
        rule.onNodeWithText("命中此条目的主机才会被解密").assertExists()
        rule.onNodeWithText("排除项 · 命中后不再解密，直接透传").assertExists()
        rule.onNodeWithText(glyph(ComposeGlyphs.PLUS), useUnmergedTree = true).performClick()
        assertTrue(added)
        rule.onAllNodesWithText(glyph(ComposeGlyphs.TRASH), useUnmergedTree = true)[0].performClick()
        assertEquals("a.com", deleted)
        assertNull(reordered)
    }

    @Test
    fun hostScopeDragHandleReordersRules() {
        val s = state()
        var reordered: Pair<Int, Int>? = null
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionHostScopeScreen(
                    state = s,
                    rules = listOf("a.com", "!b.com", "c.com"),
                    feedback = null,
                    applying = false,
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsHostScopeActions(
                        onBack = {},
                        onAdd = {},
                        onDelete = {},
                        onReorder = { from, to -> reordered = from to to },
                    ),
                )
            }
        }
        // 400dp 宽：卡片 16..384，尾部拖拽手柄中心 x=356；首行中心 y=191，每行 60dp。
        rule.onRoot().performTouchInput {
            swipe(
                start = Offset(356f, 191f),
                end = Offset(356f, 320f),
                durationMillis = 400,
            )
        }
        rule.waitForIdle()
        assertEquals(0 to 2, reordered)
    }

    @Test
    fun hostScopeEmptyStateShowsDefaultHint() {
        val s = state()
        val actions = HttpsHostScopeActions({}, {}, {}, { _, _ -> })
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionHostScopeScreen(
                    state = s,
                    rules = emptyList(),
                    feedback = HttpsHostFeedback(
                        text = "隧道未运行，规则已保存，将在下次启动时下发",
                        tone = HttpsNoteTone.NEUTRAL,
                        glyph = ComposeGlyphs.PLUG_OFF,
                    ),
                    applying = false,
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions,
                )
            }
        }
        rule.onNodeWithText("检查域名范围（0）").assertExists()
        rule.onNodeWithText("未配置域名范围").assertExists()
        rule.onNodeWithText("沿用默认：检查白名单应用访问的公共 80/443 主机").assertExists()
        rule.onNodeWithText("隧道未运行，规则已保存，将在下次启动时下发").assertExists()
    }

    @Test
    fun appsPageTogglesSelectionAndSelectsVisible() {
        val s = state()
        val apps = listOf(
            InstalledAppInfo("com.b", "Beta", true),
            InstalledAppInfo("com.a", "Alpha", false),
        )
        var selected: Set<String>? = null
        var filter: AppFilter? = null
        var sort: AppSort? = null
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionAppsScreen(
                    state = s,
                    selected = setOf("com.a"),
                    apps = apps,
                    filter = AppFilter.ALL,
                    sort = AppSort.LABEL_ASC,
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsAppsActions(
                        onBack = {},
                        onFilterChange = { filter = it },
                        onSortChange = { sort = it },
                        onSelectionChange = { selected = it },
                    ),
                )
            }
        }
        rule.onNodeWithText("已选择 1 个应用（可见 2）").assertExists()
        rule.onNodeWithText("Alpha").performClick()
        assertEquals(emptySet<String>(), selected)
        selected = null
        rule.onNodeWithText(glyph(ComposeGlyphs.SELECT_ALL), useUnmergedTree = true).performClick()
        assertEquals(setOf("com.a", "com.b"), selected)
        selected = null
        rule.onNodeWithText(glyph(ComposeGlyphs.DESELECT), useUnmergedTree = true).performClick()
        assertEquals(emptySet<String>(), selected)

        rule.onNodeWithText(glyph(ComposeGlyphs.DOTS), useUnmergedTree = true).performClick()
        rule.onNodeWithText("全选").performClick()
        assertEquals(setOf("com.a", "com.b"), selected)
        assertNull(filter)
        assertNull(sort)
        rule.onNodeWithText(glyph(ComposeGlyphs.DOTS), useUnmergedTree = true).performClick()
        rule.onNodeWithText("过滤").performClick()
        rule.onNodeWithText("系统应用").performClick()
        assertEquals(AppFilter.SYSTEM, filter)
        rule.onNodeWithText(glyph(ComposeGlyphs.DOTS), useUnmergedTree = true).performClick()
        rule.onNodeWithText("排序").performClick()
        rule.onNodeWithText("包名 A-Z").performClick()
        assertEquals(AppSort.PACKAGE_ASC, sort)
    }

    @Test
    fun appsPageEmptyStates() {
        val s = state()
        val actions = HttpsAppsActions({}, {}, {}, {})
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionAppsScreen(
                    state = s,
                    selected = emptySet(),
                    apps = emptyList(),
                    filter = AppFilter.ALL,
                    sort = AppSort.LABEL_ASC,
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = actions,
                )
            }
        }
        rule.onNodeWithText("设备上没有可选的应用").assertExists()
        rule.onNodeWithText("已选择 0 个应用（可见 0）").assertDoesNotExist()
    }

    @Test
    fun hostDialogValidatesDuplicateAndReportsNewRule() {
        val s = state()
        var confirmed: String? = null
        rule.setContent {
            ComposePopupHost {
                ComposeTextInputDialog(
                    title = s.strings.hostScopeAddTitle,
                    label = s.strings.hostScopeField,
                    hint = "*.example.com",
                    helper = s.strings.hostScopeHelper,
                    helperMaxLines = 3,
                    confirmLabel = s.strings.hostScopeAdd,
                    cancelLabel = s.strings.cancel,
                    note = s.strings.hostScopeOrderHint,
                    colors = s.colors,
                    textScale = s.textScale,
                    styles = rememberComposeTextStyles(null, null),
                    validate = { if (it == "a.com") s.strings.hostScopeDuplicate else null },
                    onConfirm = { confirmed = it },
                    onDismiss = {},
                )
            }
        }
        rule.onNodeWithText("添加域名范围规则").assertExists()
        rule.onNodeWithText("规则按列表顺序求值，排除项需要写在更宽的包含项之前").assertExists()
        val field = rule.onNodeWithContentDescription("域名或匹配语法")
        field.performTextInput("a.com")
        rule.onNodeWithText("添加").performClick()
        rule.onNodeWithText("该规则已存在").assertExists()
        assertNull(confirmed)
        field.performTextReplacement("b.com")
        rule.onNodeWithText("该规则已存在").assertDoesNotExist()
        rule.onNodeWithText("添加").performClick()
        assertEquals("b.com", confirmed)
    }

    @Test
    fun caScreenShowsFingerprintDialogsAndActions() {
        val s = state()
        var fingerprint: String? = null
        var pem: String? = null
        var guide = false
        var download = false
        var regenerate = false
        rule.setContent {
            ComposePopupHost {
                HttpsInspectionCaScreen(
                    state = s,
                    ca = CaInfo(
                        available = true,
                        installed = true,
                        fingerprintSha256 = "AA:BB",
                        pem = "-----BEGIN CERTIFICATE-----",
                    ),
                    colors = s.colors,
                    styles = rememberComposeTextStyles(null, null),
                    actions = HttpsCaActions(
                        onBack = {},
                        onOpenGuide = { guide = true },
                        onShowFingerprint = { fingerprint = it },
                        onShowPem = { pem = it },
                        onDownload = { download = true },
                        onRegenerate = { regenerate = true },
                    ),
                )
            }
        }
        rule.onNodeWithText("CA 证书设置").assertExists()
        rule.onNodeWithText("已验证").assertExists()
        rule.onNodeWithText("SHA-256（点击查看完整指纹）").assertExists()
        rule.onNodeWithText("证书指纹").performClick()
        rule.onNodeWithText("查看证书内容").performClick()
        rule.onNodeWithText("安装与卸载指南").performClick()
        rule.onNodeWithText("下载根证书").performClick()
        rule.onNodeWithText("重新生成根证书").performClick()
        assertEquals("AA:BB", fingerprint)
        assertEquals("-----BEGIN CERTIFICATE-----", pem)
        assertTrue(guide && download && regenerate)
    }
}
