package com.haoze.diting.outboundproxy

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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

    fun label(strings: OutboundProxyUiState.Strings): String = when (this) {
        ALL -> strings.filterAll
        SYSTEM -> strings.filterSystem
        USER -> strings.filterUser
        SELECTED -> strings.filterSelected
    }
}

internal enum class AppSort {
    LABEL_ASC, LABEL_DESC, PACKAGE_ASC, PACKAGE_DESC;

    fun label(strings: OutboundProxyUiState.Strings): String = when (this) {
        LABEL_ASC -> strings.sortLabelAsc
        LABEL_DESC -> strings.sortLabelDesc
        PACKAGE_ASC -> strings.sortPackageAsc
        PACKAGE_DESC -> strings.sortPackageDesc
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
}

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
