package com.haoze.diting.composeshared

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
) {
    fun matches(query: String): Boolean {
        if (query.isEmpty()) return true
        val needle = query.lowercase(Locale.ROOT)
        return label.lowercase(Locale.ROOT).contains(needle) ||
            packageName.lowercase(Locale.ROOT).contains(needle)
    }
}

internal enum class AppFilter {
    ALL, SYSTEM, USER, SELECTED;

    fun accept(app: InstalledAppInfo, selected: Set<String>): Boolean = when (this) {
        ALL -> true
        SYSTEM -> app.isSystem
        USER -> !app.isSystem
        SELECTED -> app.packageName in selected
    }

    val storageValue: String get() = name

    fun label(labels: AppListLabels): String = when (this) {
        ALL -> labels.filterAll
        SYSTEM -> labels.filterSystem
        USER -> labels.filterUser
        SELECTED -> labels.filterSelected
    }

    companion object {
        fun fromStorageValue(value: String?): AppFilter =
            entries.firstOrNull { it.storageValue == value } ?: USER
    }
}

internal enum class AppSort {
    LABEL_ASC, LABEL_DESC, PACKAGE_ASC, PACKAGE_DESC;

    val storageValue: String get() = name

    fun label(labels: AppListLabels): String = when (this) {
        LABEL_ASC -> labels.sortLabelAsc
        LABEL_DESC -> labels.sortLabelDesc
        PACKAGE_ASC -> labels.sortPackageAsc
        PACKAGE_DESC -> labels.sortPackageDesc
    }

    fun compare(a: InstalledAppInfo, b: InstalledAppInfo): Int = when (this) {
        LABEL_ASC -> labelCompare(a, b, false)
        LABEL_DESC -> labelCompare(a, b, true)
        PACKAGE_ASC -> packageCompare(a, b, false)
        PACKAGE_DESC -> packageCompare(a, b, true)
    }

    private fun labelCompare(a: InstalledAppInfo, b: InstalledAppInfo, descending: Boolean): Int {
        val verdict = a.label.lowercase(Locale.ROOT).compareTo(b.label.lowercase(Locale.ROOT))
        if (verdict != 0) return if (descending) -verdict else verdict
        return a.packageName.compareTo(b.packageName)
    }

    private fun packageCompare(a: InstalledAppInfo, b: InstalledAppInfo, descending: Boolean): Int {
        val verdict = a.packageName.lowercase(Locale.ROOT)
            .compareTo(b.packageName.lowercase(Locale.ROOT))
        return if (descending) -verdict else verdict
    }

    companion object {
        fun fromStorageValue(value: String?): AppSort =
            entries.firstOrNull { it.storageValue == value } ?: LABEL_ASC
    }
}

internal data class AppListLabels(
    val filter: String = "过滤",
    val sort: String = "排序",
    val filterAll: String = "全部应用",
    val filterSystem: String = "系统应用",
    val filterUser: String = "用户应用",
    val filterSelected: String = "已勾选应用",
    val sortLabelAsc: String = "应用名称 A-Z",
    val sortLabelDesc: String = "应用名称 Z-A",
    val sortPackageAsc: String = "包名 A-Z",
    val sortPackageDesc: String = "包名 Z-A",
    val selectAll: String = "全选",
    val clear: String = "清除",
    val invert: String = "反选",
)

internal fun visibleInstalledApps(
    apps: List<InstalledAppInfo>,
    query: String,
    filter: AppFilter,
    sort: AppSort,
    selected: Set<String>,
): List<InstalledAppInfo> {
    val needle = query.trim().lowercase(Locale.ROOT)
    val visible = apps.filter { filter.accept(it, selected) && it.matches(needle) }
    return visible.sortedWith { a, b ->
        val aSelected = a.packageName in selected
        val bSelected = b.packageName in selected
        if (aSelected != bSelected) {
            return@sortedWith if (aSelected) -1 else 1
        }
        sort.compare(a, b)
    }
}

/** 原生读取已安装应用列表（与 `AppsBridge.listInstalled` 的过滤与排序一致）。 */
internal object InstalledAppsLoader {
    fun list(context: Context): List<InstalledAppInfo> {
        val packageManager = context.packageManager
        @Suppress("DEPRECATION")
        val installed = packageManager.getInstalledApplications(0)
        val self = context.packageName
        return installed.asSequence()
            .filter { it.packageName != self }
            .map { info ->
                val label = runCatching { info.loadLabel(packageManager).toString() }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: info.packageName
                InstalledAppInfo(
                    packageName = info.packageName,
                    label = label,
                    isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedWith(
                compareBy<InstalledAppInfo> { it.label.lowercase(Locale.ROOT) }
                    .thenBy { it.packageName },
            )
            .toList()
    }

    fun packageNames(context: Context): Set<String>? = runCatching {
        val packageManager = context.packageManager
        @Suppress("DEPRECATION")
        packageManager.getInstalledApplications(0)
            .map { it.packageName }
            .toSet()
    }.getOrNull()
}

private object AppIconCache {
    private val cache = object : LruCache<String, ImageBitmap>(240) {}

    fun get(key: String): ImageBitmap? = cache.get(key)

    fun put(key: String, value: ImageBitmap) {
        cache.put(key, value)
    }
}

/** 加载应用图标（192px PNG 渲染，与 Flutter `AppsBridge.loadIcons` 对齐）。 */
@Composable
internal fun rememberAppIcon(packageName: String, context: Context): ImageBitmap? {
    val appContext = context.applicationContext
    val state by produceState<ImageBitmap?>(initialValue = AppIconCache.get(packageName), packageName) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            AppIconCache.get(packageName) ?: runCatching {
                val drawable = appContext.packageManager.getApplicationIcon(packageName)
                val side = 192
                val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).let { canvas ->
                    drawable.setBounds(0, 0, side, side)
                    drawable.draw(canvas)
                }
                val image = bitmap.asImageBitmap()
                AppIconCache.put(packageName, image)
                image
            }.getOrNull()
        }
    }
    return state
}

/** 应用列表卡片行：40dp 图标 + 两行名称/包名 + 尾部插槽（单选或复选框）。 */
@Composable
internal fun ComposeAppListCardRow(
    app: InstalledAppInfo,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    isFirst: Boolean,
    isLast: Boolean,
    separatorVisible: Boolean,
    trailing: (@Composable () -> Unit)?,
    onClick: () -> Unit,
    subtitle: String = app.packageName,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val rowHeight = ComposeTokens.twoLineRowHeight(textScale)
    val icon = rememberAppIcon(app.packageName, context)
    ComposeListRowContainer(
        colors = colors,
        topRadius = if (isFirst) ComposeTokens.CORNER_STANDARD else 0f,
        bottomRadius = if (isLast) ComposeTokens.CORNER_STANDARD else 0f,
        separatorVisible = separatorVisible,
        density = density.density,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComposeAppIcon(
                icon = icon,
                colors = colors,
                styles = styles,
            )
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            Column(Modifier.weight(1f)) {
                ComposeText(
                    text = app.label,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    lineHeight = ComposeTokens.ROW_TITLE_LEADING * textScale,
                )
                ComposeText(
                    text = subtitle,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    lineHeight = ComposeTokens.SUPPORTING_LEADING * textScale,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
                trailing()
            }
        }
    }
}

/** 应用列表「更多」菜单：可选的 全选/清除/反选 + 过滤 + 排序子菜单。 */
@Composable
internal fun ComposeAppListMenuButton(
    labels: AppListLabels,
    filter: AppFilter,
    sort: AppSort,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onFilterChanged: (AppFilter) -> Unit,
    onSortChanged: (AppSort) -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onInvert: (() -> Unit)? = null,
) {
    val items = buildList {
        if (onSelectAll != null) {
            add(ComposeMenuItem(label = labels.selectAll, glyph = ComposeGlyphs.CHECKS, onPressed = onSelectAll))
        }
        if (onClear != null) {
            add(ComposeMenuItem(label = labels.clear, glyph = ComposeGlyphs.TRASH, onPressed = onClear))
        }
        if (onInvert != null) {
            add(
                ComposeMenuItem(
                    label = labels.invert,
                    glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                    onPressed = onInvert,
                ),
            )
        }
        add(
            ComposeMenuItem(
                label = labels.filter,
                glyph = ComposeGlyphs.FILTER,
                subItems = AppFilter.entries.map { option ->
                    ComposeMenuItem(
                        label = option.label(labels),
                        checked = option == filter,
                        onPressed = { onFilterChanged(option) },
                    )
                },
            ),
        )
        add(
            ComposeMenuItem(
                label = labels.sort,
                glyph = ComposeGlyphs.SORT_ASCENDING,
                subItems = AppSort.entries.map { option ->
                    ComposeMenuItem(
                        label = option.label(labels),
                        checked = option == sort,
                        onPressed = { onSortChanged(option) },
                    )
                },
            ),
        )
    }
    ComposeOverflowMenuButton(
        items = items,
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
}

/** 顶栏「更多」按钮与弹出菜单：统一复用圆角胶囊按钮与菜单动画。 */
@Composable
internal fun ComposeOverflowMenuButton(
    items: List<ComposeMenuItem>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposePopupMenuBox(
        items = items,
        colors = colors,
        textScale = textScale,
        styles = styles,
    ) { open ->
        TonalIconButton(
            glyph = ComposeGlyphs.DOTS,
            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
            colors = colors,
            textScale = textScale,
            styles = styles,
            tooltip = null,
            onClick = open,
        )
    }
}
