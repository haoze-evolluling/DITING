package com.haoze.diting.developersettings

import android.content.Context
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class DeveloperSettingsPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun developerModePreferenceRoundTrips() {
        context.getSharedPreferences(DEVELOPER_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(DeveloperPrefs.read(context))
        DeveloperPrefs.write(context, true)
        assertTrue(DeveloperPrefs.read(context))
        assertEquals(
            true,
            context.getSharedPreferences(DEVELOPER_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DEVELOPER_MODE, false),
        )
        DeveloperPrefs.write(context, false)
        assertFalse(DeveloperPrefs.read(context))
    }

    @Test
    fun databaseBytesSumsSevenDatabasesAndSidecars() {
        val before = developerDatabaseBytes(context)
        val file = context.getDatabasePath("diting_global_v2")
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(128))
        val wal = File(file.path + "-wal")
        wal.writeBytes(ByteArray(32))
        assertEquals(before + 160, developerDatabaseBytes(context))
        file.delete()
        wal.delete()
        assertEquals(before, developerDatabaseBytes(context))
    }

    @Test
    fun payloadParsesStringsAndActions() {
        val fallback = DeveloperUiState.fromPayload(null)
        assertEquals("开发者选项", fallback.strings.title)
        assertEquals("开发者模式", fallback.strings.warningTitle)
        assertEquals("{count} 个数据库共 {kb} KB", fallback.strings.storageFilesTemplate)
        assertTrue(fallback.actions.isEmpty())

        val state = DeveloperUiState.fromPayload(
            mapOf(
                "title" to "Developer options",
                "warningTitle" to "Developer mode",
                "storageFilesTemplate" to "{count} files {kb} KB",
                "actions" to """
                    [
                      {"key":"stressLogs","glyph":"logs","destructive":false,"title":"Stress","subtitle":"Write rows"},
                      {"key":"clearAllData","glyph":"clearAll","destructive":true,"title":"Clear","subtitle":"Wipe"}
                    ]
                """.trimIndent(),
                "textScale" to 1.2,
                "showBack" to true,
            ),
        )
        assertEquals("Developer options", state.strings.title)
        assertEquals("Developer mode", state.strings.warningTitle)
        assertEquals("{count} files {kb} KB", state.strings.storageFilesTemplate)
        assertEquals(2, state.actions.size)
        assertEquals("stressLogs", state.actions[0].key)
        assertFalse(state.actions[0].destructive)
        assertTrue(state.actions[1].destructive)
        assertEquals(1.2f, state.textScale)
        assertTrue(state.showBack)
    }

    @Test
    fun bridgeContract() {
        assertEquals("com.haoze.diting/developer_settings", DeveloperSettingsBridge.CHANNEL)
        assertEquals("open", DeveloperSettingsBridge.METHOD_OPEN)
        assertEquals("perform", DeveloperSettingsBridge.METHOD_PERFORM)
        assertEquals("action", DeveloperSettingsBridge.KEY_ACTION)
        assertEquals(7, DATABASE_COUNT)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w450dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeveloperScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = DeveloperUiState.fromPayload(
        mapOf(
            "textScale" to 1.0,
            "topInset" to 24,
            "listTopPadding" to 96,
            "bottomInset" to 0,
            "showBack" to true,
            "warning" to "这里的动作会真的改写本机数据（日志库、prefs、数据库文件），其中「清空全部数据」不可撤销，不要在生产环境打开。",
            "footerWarning" to "这些动作直接作用于本机的数据库、prefs 与 native 通道：日志压测会真的写入 1000 条日志，压缩数据库执行的是 SQLite VACUUM，清空全部数据会删除所有本地数据并要求重启。",
            "actions" to """
                [
                  {"key":"stressLogs","glyph":"logs","destructive":false,"title":"日志压测","subtitle":"向当前模式的日志库真实写入 1000 条 DNS 日志"},
                  {"key":"reportError","glyph":"error","destructive":false,"title":"错误上报自检","subtitle":"通过 FlutterError 上报一条测试异常，验证错误链路"},
                  {"key":"clearAllData","glyph":"clearAll","destructive":true,"title":"清空全部数据","subtitle":"删除配置、规则与日志，恢复出厂状态"},
                  {"key":"vacuum","glyph":"memory","destructive":false,"title":"压缩数据库","subtitle":"对七个本地库执行 VACUUM，回收已删除记录占用的空间"}
                ]
            """.trimIndent(),
        ),
    )

    @Test
    fun geometryAndActionCallbacksMatchFlutter() {
        val clicked = mutableListOf<String>()
        val state = state()
        rule.setContent {
            val styles = rememberComposeTextStyles(null, null)
            DeveloperScreen(
                state = state,
                developerMode = true,
                runningAction = null,
                storageBytes = 1097L * 1024,
                colors = state.colors,
                styles = styles,
                actions = DeveloperActions(
                    onBack = {},
                    onToggleDeveloperMode = {},
                    onAction = { clicked.add(it.key) },
                ),
            )
        }
        assertCenterY(
            60f,
            rule.onNodeWithText("开发者选项", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            "title",
        )
        assertCenterY(
            290f,
            rule.onNodeWithText("存储状态", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            "storage title",
        )
        assertCenterY(
            416f,
            rule.onNodeWithText("日志压测", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            "first action",
        )

        rule.onNodeWithText("日志压测").performClick()
        rule.waitForIdle()
        assertEquals(listOf("stressLogs"), clicked)
    }

    private fun assertCenterY(expected: Float, bounds: DpRect, label: String) {
        val center = (bounds.top.value + bounds.bottom.value) / 2
        assertEquals(label, expected, center, 1.5f)
    }
}
