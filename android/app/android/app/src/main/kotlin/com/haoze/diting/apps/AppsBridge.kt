package com.haoze.diting.apps

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.LinkedHashMap
import java.util.Locale

class AppsBridge(private val context: Context) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/apps"

        private val worker = singleThreadExecutor("diting-apps")

        private const val DEFAULT_ICON_SIZE = 192

        private const val MAX_ICON_PACKAGES = 64

        private const val MAX_CACHED_ICONS = 240

        private val iconCache = object : LinkedHashMap<String, ByteArray>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>) =
                size > MAX_CACHED_ICONS
        }

        private const val DISK_CACHE_VERSION = 1

        private const val LABEL_CACHE_VERSION = 1

        private const val LABEL_CACHE_FILE = "labels.json"
    }

    private val diskCacheRoot by lazy {
        File(context.filesDir, "app_icons/v$DISK_CACHE_VERSION")
    }

    private val labelCacheRoot by lazy {
        File(context.filesDir, "app_labels/v$LABEL_CACHE_VERSION")
    }

    private val labelCacheFile by lazy {
        File(labelCacheRoot, LABEL_CACHE_FILE)
    }

    private data class CachedLabel(val label: String, val stamp: Long)

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "listInstalled" -> worker.execute { listInstalledChecked().ship(result) }
            "resolveUids" -> {
                val packages = call.argument<List<String>>("packages").orEmpty()
                worker.execute { runCatching { resolveUids(packages) }.ship(result) }
            }
            "loadIcons" -> {
                val packages = call.argument<List<String>>("packages").orEmpty()
                val size = call.argument<Int>("size") ?: DEFAULT_ICON_SIZE
                worker.execute {
                    runCatching { loadIcons(packages, size) }.ship(result)
                }
            }
            "isSelf" -> result.success(isSelf(call.argument<String>("packageName").orEmpty()))
            else -> result.notImplemented()
        }
    }

    private fun listInstalledChecked(): Result<List<Map<String, Any?>>> = runCatching {
        val apps = listInstalled()
        if (apps.isEmpty()) {
            throw IllegalStateException("未能读取已安装应用列表，请在系统权限中允许“读取应用列表”")
        }
        apps
    }

    private fun listInstalled(): List<Map<String, Any?>> {
        val packageManager = context.packageManager
        @Suppress("DEPRECATION")
        val installed = packageManager.getInstalledApplications(0)
        val self = context.packageName
        val cached = readLabelCache()
        val next = HashMap<String, CachedLabel>(installed.size)
        val apps = installed.asSequence()
            .filter { it.packageName != self }
            .map { info ->
                val stamp = lastUpdateOf(info.packageName) ?: 0L
                val hit = cached[info.packageName]
                val label = if (hit != null && hit.stamp == stamp) {
                    hit.label
                } else {
                    runCatching { info.loadLabel(packageManager).toString() }
                        .getOrNull()?.takeIf { it.isNotBlank() } ?: info.packageName
                }
                next[info.packageName] = CachedLabel(label, stamp)
                mapOf(
                    "packageName" to info.packageName,
                    "label" to label,
                    "isSystem" to isSystemApp(info),
                    "uid" to info.uid,
                )
            }
            .sortedWith(
                compareBy<Map<String, Any?>> {
                    (it["label"] as? String).orEmpty().lowercase(Locale.ROOT)
                }.thenBy { it["packageName"] as? String },
            )
            .toList()
        if (next != cached) writeLabelCache(next)
        return apps
    }

    private fun readLabelCache(): Map<String, CachedLabel> = runCatching {
        val file = labelCacheFile
        if (!file.isFile || file.length() == 0L) return emptyMap()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        if (root.optInt("version") != LABEL_CACHE_VERSION) return emptyMap()
        val entries = root.optJSONObject("apps") ?: return emptyMap()
        val output = HashMap<String, CachedLabel>(entries.length())
        val keys = entries.keys()
        while (keys.hasNext()) {
            val packageName = keys.next()
            val item = entries.optJSONObject(packageName) ?: continue
            val label = item.optString("label")
            if (label.isBlank()) continue
            output[packageName] = CachedLabel(label, item.optLong("stamp", 0L))
        }
        output
    }.getOrDefault(emptyMap())

    private fun writeLabelCache(entries: Map<String, CachedLabel>) {
        runCatching {
            val dir = labelCacheRoot
            if (!dir.isDirectory && !dir.mkdirs()) return
            val apps = JSONObject()
            for ((packageName, entry) in entries) {
                apps.put(
                    packageName,
                    JSONObject()
                        .put("label", entry.label)
                        .put("stamp", entry.stamp),
                )
            }
            val root = JSONObject()
                .put("version", LABEL_CACHE_VERSION)
                .put("apps", apps)
            val temp = File(dir, "$LABEL_CACHE_FILE.tmp")
            temp.writeText(root.toString(), Charsets.UTF_8)
            if (!temp.renameTo(labelCacheFile)) temp.delete()
        }
    }

    private fun resolveUids(packages: List<String>): Map<String, Int> {
        if (packages.isEmpty()) return emptyMap()
        val output = HashMap<String, Int>(packages.size)
        for (packageName in packages.distinct()) {
            if (packageName.isBlank()) continue
            val uid = uidOf(packageName)
            if (uid >= 0) output[packageName] = uid
        }
        return output
    }

    private fun isSelf(packageName: String): Boolean =
        packageName.isNotEmpty() && packageName == context.packageName

    private fun loadIcons(packages: List<String>, size: Int): Map<String, ByteArray> {
        if (packages.isEmpty()) return emptyMap()
        val side = size.coerceIn(48, 512)
        val dir = File(diskCacheRoot, side.toString())
        val output = HashMap<String, ByteArray>(packages.size)
        for (packageName in packages.distinct().take(MAX_ICON_PACKAGES)) {
            if (packageName.isBlank() || packageName == context.packageName) continue
            val stamp = lastUpdateOf(packageName) ?: continue
            val key = "$side:$packageName@$stamp"
            val cached = iconCache.get(key)
            if (cached != null) {
                output[packageName] = cached
                continue
            }
            val file = File(dir, "$packageName@$stamp.png")
            val bytes = readCached(file) ?: renderIcon(packageName, side)?.also {
                writeCached(dir, packageName, file, it)
            } ?: continue
            iconCache.put(key, bytes)
            output[packageName] = bytes
        }
        return output
    }

    private fun lastUpdateOf(packageName: String): Long? = runCatching {
        context.packageManager.getPackageInfo(packageName, 0).lastUpdateTime
    }.getOrNull()

    private fun readCached(file: File): ByteArray? = runCatching {
        if (file.isFile && file.length() > 0) file.readBytes() else null
    }.getOrNull()

    private fun writeCached(dir: File, packageName: String, file: File, bytes: ByteArray) {
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) return
            dir.listFiles { _, name -> name.startsWith("$packageName@") }
                ?.forEach { it.delete() }
            val temp = File(dir, "${file.name}.tmp")
            temp.writeBytes(bytes)
            if (!temp.renameTo(file)) temp.delete()
        }
    }

    private fun renderIcon(packageName: String, side: Int): ByteArray? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).let { canvas ->
            drawable.setBounds(0, 0, side, side)
            drawable.draw(canvas)
        }
        ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            bitmap.recycle()
            stream.toByteArray()
        }
    }.getOrNull()

    private fun uidOf(packageName: String): Int = runCatching {
        context.packageManager.getPackageUid(packageName, 0)
    }.getOrDefault(-1)

    private fun isSystemApp(info: ApplicationInfo): Boolean =
        (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
}


private fun <T> Result<T>.ship(result: MethodChannel.Result) =
    ChannelResults.ship(result, this, "apps_unavailable")
