package com.haoze.diting.appearance

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.platform.FontFileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class AppearanceStore(private val context: Context) {
    private val ui: SharedPreferences =
        context.getSharedPreferences(APPEARANCE_UI_CONTAINER, Context.MODE_PRIVATE)
    private val notification: SharedPreferences =
        context.getSharedPreferences(APPEARANCE_NOTIFICATION_CONTAINER, Context.MODE_PRIVATE)
    private val fontStore = FontFileStore(context)

    fun load(strings: Map<String, String>): AppearanceData {
        val selected = decodeThemeColor(ui.getString(KEY_THEME_COLOR, null))
        val storedColors = parseJsonArray(ui.getString(KEY_THEME_COLORS, null))
            ?.intList()
            ?.map { it and 0xFFFFFFFF.toInt() }
            ?.distinct()
        val colors = (storedColors ?: DEFAULT_THEME_COLORS).toMutableList()
        if (isLegacyThemeColor(ui.getString(KEY_THEME_COLOR, null)) &&
            selected != null &&
            !colors.contains(selected)
        ) {
            colors.add(selected)
        }
        val componentOpacity = normalizeOpacity(
            ui.getFloat(KEY_COMPONENT_OPACITY, 1f).toDouble(),
        )
        val powerOpacity = normalizeOpacity(
            ui.getFloat(KEY_POWER_OPACITY, componentOpacity).toDouble(),
        )
        val poemOpacity = normalizeOpacity(
            ui.getFloat(KEY_POEM_OPACITY, componentOpacity).toDouble(),
        )
        val runningDefault = strings["taglineRunning"].orEmpty()
        val stoppedDefault = strings["taglineStopped"].orEmpty()
        val running = ui.getString(KEY_SENTENCE_RUNNING, null) ?: runningDefault
        val stopped = ui.getString(KEY_SENTENCE_STOPPED, null) ?: stoppedDefault
        val bottomBarIds = parseJsonArray(ui.getString(KEY_BOTTOM_BAR_IDS, null))
            ?.stringList()
            ?.filter { BottomBarDestination.fromId(it) != null }
            ?.distinct()
            ?.let { ids ->
                if (ids.size < MIN_BOTTOM_BAR_ITEMS) BottomBarDestination.DEFAULT_IDS else ids.take(MAX_BOTTOM_BAR_ITEMS)
            }
            ?: BottomBarDestination.DEFAULT_IDS
        val persistent = notification.getBoolean(KEY_NOTIFICATION_PERSISTENT, true)
        val speed = notification.getBoolean(KEY_NOTIFICATION_SPEED, false)
        val statsRaw = notification.getString(KEY_NOTIFICATION_STATS_ITEMS, null)
        val stats = if (statsRaw == null) {
            if (speed) listOf(NotificationStatItem.SPEED) else emptyList()
        } else {
            statsRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .distinct()
                .mapNotNull { NotificationStatItem.fromId(it) }
        }
        val fonts = parseFonts(ui.getString(KEY_IMPORTED_FONTS, null))
        val familyRaw = ui.getString(KEY_FONT_FAMILY, null)?.trim()
        val family = familyRaw?.takeIf { it.isNotEmpty() }
        val wallpaper = parseJsonObject(ui.getString(KEY_WALLPAPER_PROPS, null))
            ?.let { WallpaperProps.fromJson(it) }
            ?: WallpaperProps()
        return AppearanceData(
            themeMode = AppThemeMode.fromStorage(ui.getString(KEY_THEME_MODE, null)),
            selectedColor = selected,
            themeColors = colors,
            pureBlack = ui.getBoolean(KEY_PURE_BLACK, false),
            textScale = clampTextScale(ui.getFloat(KEY_TEXT_SCALE, 1f).toDouble()),
            bottomBarStyle = BottomBarStyle.fromStorage(ui.getString(KEY_BOTTOM_BAR_STYLE, null)),
            tabTransition = TabTransition.fromStorage(ui.getString(KEY_TAB_TRANSITION, null)),
            liquidGlass = LiquidGlassMode.fromStorage(ui.getString(KEY_LIQUID_GLASS, null)),
            hapticEnabled = ui.getBoolean(KEY_HAPTIC, true),
            launcherIconStyle = ui.getString(KEY_LAUNCHER_ICON, "default") ?: "default",
            homeOpacityPowerButton = powerOpacity,
            homeOpacityPoem = poemOpacity,
            homeSentenceRunning = running,
            homeSentenceStopped = stopped,
            bottomBarIds = bottomBarIds,
            notificationPersistent = persistent,
            notificationStats = stats,
            notificationRunningText = notification.getString(KEY_RUNNING_TEXT, "").orEmpty(),
            notificationStoppedText = notification.getString(KEY_STOPPED_TEXT, "").orEmpty(),
            wallpaper = wallpaper,
            fontFamily = family,
            importedFonts = fonts,
            systemColor = systemColor(),
        )
    }

    private fun systemColor(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return runCatching {
            val id = context.resources.getIdentifier(
                "system_accent1_500",
                "color",
                "android",
            )
            if (id == 0) null else context.getColor(id)
        }.getOrNull()
    }

    fun setThemeMode(mode: AppThemeMode) {
        ui.edit().putString(KEY_THEME_MODE, mode.storageValue).apply()
    }

    fun selectColor(color: Int?) {
        ui.edit().putString(KEY_THEME_COLOR, encodeThemeColor(color)).apply()
    }

    fun addColor(color: Int): Boolean {
        val current = load(emptyMap()).themeColors
        if (current.contains(color)) return false
        val array = JSONArray()
        current.forEach { array.put(it) }
        array.put(color)
        ui.edit()
            .putString(KEY_THEME_COLORS, array.toString())
            .apply()
        return true
    }

    fun removeColor(color: Int) {
        val data = load(emptyMap())
        val colors = data.themeColors.filter { it != color }
        val selected = if (data.selectedColor == color) null else data.selectedColor
        ui.edit()
            .putString(KEY_THEME_COLOR, encodeThemeColor(selected))
            .putString(KEY_THEME_COLORS, JSONArray(colors).toString())
            .apply()
    }

    fun resetColors() {
        ui.edit()
            .putString(KEY_THEME_COLOR, encodeThemeColor(null))
            .putString(KEY_THEME_COLORS, JSONArray(DEFAULT_THEME_COLORS).toString())
            .apply()
    }

    fun setPureBlack(value: Boolean) {
        ui.edit().putBoolean(KEY_PURE_BLACK, value).apply()
    }

    fun setTextScale(value: Float) {
        ui.edit().putFloat(KEY_TEXT_SCALE, clampTextScale(value.toDouble())).apply()
    }

    fun setHomeOpacity(powerButton: Boolean, value: Float) {
        val clamped = normalizeOpacity(value.toDouble())
        ui.edit()
            .putFloat(
                if (powerButton) KEY_POWER_OPACITY else KEY_POEM_OPACITY,
                clamped,
            )
            .apply()
    }

    fun setHomeSentence(running: String? = null, stopped: String? = null) {
        val data = load(emptyMap())
        ui.edit()
            .putString(KEY_SENTENCE_RUNNING, running ?: data.homeSentenceRunning)
            .putString(KEY_SENTENCE_STOPPED, stopped ?: data.homeSentenceStopped)
            .apply()
    }

    fun setBottomBarStyle(style: BottomBarStyle) {
        ui.edit().putString(KEY_BOTTOM_BAR_STYLE, style.storageValue).apply()
    }

    fun saveBottomBarIds(ids: List<String>) {
        val unique = ids.filter { BottomBarDestination.fromId(it) != null }.distinct()
        val finalIds = if (unique.size < MIN_BOTTOM_BAR_ITEMS) {
            BottomBarDestination.DEFAULT_IDS
        } else {
            unique.take(MAX_BOTTOM_BAR_ITEMS)
        }
        ui.edit().putString(KEY_BOTTOM_BAR_IDS, JSONArray(finalIds).toString()).apply()
    }

    fun setTabTransition(transition: TabTransition) {
        ui.edit().putString(KEY_TAB_TRANSITION, transition.storageValue).apply()
    }

    fun setLiquidGlass(mode: LiquidGlassMode) {
        ui.edit().putString(KEY_LIQUID_GLASS, mode.storageValue).apply()
    }

    fun setHaptic(enabled: Boolean) {
        ui.edit().putBoolean(KEY_HAPTIC, enabled).apply()
    }

    fun setLauncherIcon(style: String) {
        ui.edit().putString(KEY_LAUNCHER_ICON, style).apply()
    }

    fun setNotificationPersistent(value: Boolean) {
        notification.edit().putBoolean(KEY_NOTIFICATION_PERSISTENT, value).apply()
    }

    fun saveNotificationStats(
        items: List<NotificationStatItem>,
        strings: Map<String, String>,
    ) {
        val ids = items.map { it.id }.distinct()
        notification.edit()
            .putString(KEY_NOTIFICATION_STATS_ITEMS, ids.joinToString(","))
            .putBoolean(KEY_NOTIFICATION_SPEED, ids.contains(NotificationStatItem.SPEED.id))
            .putString(KEY_NOTIFICATION_STATS_LABELS, buildStatLabels(strings))
            .apply()
    }

    fun writeNotificationStatLabels(strings: Map<String, String>) {
        notification.edit()
            .putString(KEY_NOTIFICATION_STATS_LABELS, buildStatLabels(strings))
            .apply()
    }

    private fun buildStatLabels(strings: Map<String, String>): String {
        val json = JSONObject()
        for (item in NotificationStatItem.entries) {
            if (item == NotificationStatItem.SPEED) continue
            json.put(item.id, strings[item.labelKey].orEmpty())
        }
        return json.toString()
    }

    fun setNotificationTexts(running: String? = null, stopped: String? = null) {
        val data = load(emptyMap())
        notification.edit()
            .putString(KEY_RUNNING_TEXT, running ?: data.notificationRunningText)
            .putString(KEY_STOPPED_TEXT, stopped ?: data.notificationStoppedText)
            .apply()
    }

    fun setFontFamily(family: String?) {
        ui.edit().putString(KEY_FONT_FAMILY, family.orEmpty()).apply()
    }

    fun saveFonts(fonts: List<ImportedFont>) {
        val array = JSONArray()
        for (font in fonts) {
            array.put(
                JSONObject().apply {
                    put("family", font.family)
                    put("label", font.label)
                    put("path", font.path)
                },
            )
        }
        ui.edit().putString(KEY_IMPORTED_FONTS, array.toString()).apply()
    }

    fun importFont(uri: Uri, strings: Map<String, String>): FontImportResult {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return FontImportResult.failed(strings["fontReadFailed"] ?: "无法读取字体文件")
        if (bytes.size < 1024) {
            return FontImportResult.failed(strings["fontParseFailed"] ?: "不是有效的字体文件")
        }
        val magic = bytes.copyOfRange(0, 4)
        val valid = (magic[0].toInt() == 0 && magic[1].toInt() == 1) ||
            (magic[0] == 'O'.code.toByte() && magic[1] == 'T'.code.toByte()) ||
            (magic[0] == 't'.code.toByte() && magic[1] == 'r'.code.toByte()) ||
            (magic[0] == 't'.code.toByte() && magic[1] == 't'.code.toByte() &&
                magic[2] == 'c'.code.toByte())
        if (!valid) {
            return FontImportResult.failed(strings["fontParseFailed"] ?: "只支持 TTF / OTF 字体文件")
        }
        val file = runCatching { fontStore.save(bytes) }.getOrNull()
            ?: return FontImportResult.failed(strings["fontParseFailed"] ?: "无法保存字体文件")
        val name = displayName(uri) ?: uri.lastPathSegment.orEmpty()
        val dot = name.lastIndexOf('.')
        val stem = (if (dot > 0) name.substring(0, dot) else name).trim()
        val fallback = strings["fontCustomName"].orEmpty().ifEmpty { "Custom" }
        val base = stem.ifEmpty { fallback }
        val fonts = load(emptyMap()).importedFonts
        val taken = fonts.map { it.family }.toSet()
        var family = base
        if (taken.contains(family)) {
            var index = 2
            while (taken.contains("$base $index")) index++
            family = "$base $index"
        }
        val font = ImportedFont(family = family, label = base, path = file.absolutePath)
        saveFonts(fonts + font)
        return FontImportResult(font = font)
    }

    fun deleteFont(font: ImportedFont) {
        val data = load(emptyMap())
        saveFonts(data.importedFonts.filter { it != font })
        if (data.fontFamily == font.family) setFontFamily(null)
        fontStore.delete(font.path)
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index < 0) null else cursor.getString(index)
            }
    }.getOrNull()

    fun wallpaperDir(): File = File(context.filesDir, "wallpaper").apply { mkdirs() }

    private fun saveWallpaper(props: WallpaperProps) {
        ui.edit().putString(KEY_WALLPAPER_PROPS, props.toJson().toString()).apply()
    }

    fun setWallpaperEnabled(value: Boolean) {
        val props = load(emptyMap()).wallpaper
        val next = if (!value) {
            props.copyWith(enabled = false)
        } else if (props.file != null) {
            props.copyWith(enabled = true)
        } else {
            val file = props.history.firstOrNull()?.file ?: return
            props.showFile(file)
        }
        saveWallpaper(next)
    }

    fun setWallpaperEffect(effect: WallpaperEffect) {
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.resetLook().copy(effect = effect))
    }

    fun setWallpaperFade(value: Double?) {
        val props = load(emptyMap()).wallpaper
        val coerce = value?.coerceIn(0.0, 1.0)
        saveWallpaper(
            if (coerce == null) props.copyWith(clearFade = true) else props.copyWith(fade = coerce),
        )
    }

    fun setWallpaperBlur(value: Double?) {
        val props = load(emptyMap()).wallpaper
        val coerce = value?.coerceIn(0.0, MAX_WALLPAPER_BLUR)
        saveWallpaper(
            if (coerce == null) props.copyWith(clearBlur = true) else props.copyWith(blur = coerce),
        )
    }

    fun setWallpaperTitle(value: Double?) {
        val props = load(emptyMap()).wallpaper
        val coerce = value?.coerceIn(0.0, 1.0)
        saveWallpaper(
            if (coerce == null) props.copyWith(clearTitle = true) else props.copyWith(title = coerce),
        )
    }

    fun setWallpaperOpacity(value: Double?) {
        val props = load(emptyMap()).wallpaper
        val coerce = value?.coerceIn(0.0, 1.0)
        saveWallpaper(
            if (coerce == null) props.copyWith(clearOpacity = true) else props.copyWith(opacity = coerce),
        )
    }

    fun setWallpaperLegible(value: Boolean) {
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.copyWith(legible = value))
    }

    fun setWallpaperSeparate(value: Boolean) {
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.copyWith(separate = value))
    }

    fun setWallpaperFocus(x: Double, y: Double) {
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.copyWith(focusX = x.coerceIn(0.0, 1.0), focusY = y.coerceIn(0.0, 1.0)))
    }

    fun resetWallpaperLook() {
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.resetLook())
    }

    fun selectWallpaper(file: String) {
        val props = load(emptyMap()).wallpaper
        if (!props.files.contains(file)) return
        saveWallpaper(props.showFile(file))
    }

    fun importWallpaper(uri: Uri): String? {
        val file = runCatching { importWallpaperFile(uri) }.getOrNull() ?: return null
        val props = load(emptyMap()).wallpaper
        saveWallpaper(props.showFile(file.name))
        cleanWallpapers(load(emptyMap()).wallpaper.files)
        return file.name
    }

    fun removeWallpapers(files: Set<String>) {
        if (files.isEmpty()) return
        val props = load(emptyMap()).wallpaper
        var next = props
        for (file in files) next = next.forget(file)
        saveWallpaper(next)
        val dir = wallpaperDir()
        for (file in files) File(dir, file).delete()
        cleanWallpapers(next.files)
    }

    private fun cleanWallpapers(keep: Set<String>) {
        val dir = wallpaperDir()
        dir.listFiles()?.forEach { file ->
            if (file.isFile && !keep.contains(file.name)) file.delete()
        }
    }

    private fun importWallpaperFile(uri: Uri): File? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val width = bounds.outWidth
        val height = bounds.outHeight
        val scale = min(
            1.0,
            min(
                4096.0 / max(width, height),
                sqrt(12_000_000.0 / (width.toDouble() * height)),
            ),
        )
        val targetWidth = max(1, (width * scale).roundToInt())
        val targetHeight = max(1, (height * scale).roundToInt())
        val options = BitmapFactory.Options().apply {
            inSampleSize = if (scale >= 1.0) 1 else sampleSize(width, height, targetWidth, targetHeight)
        }
        val decoded = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull() ?: return null
        var scaled = if (decoded.width == targetWidth && decoded.height == targetHeight) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
        val oriented = applyOrientation(uri, scaled)
        if (oriented !== scaled) {
            scaled.recycle()
            scaled = oriented
        }
        val flattened = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(flattened).apply {
            drawColor(Color.WHITE)
            drawBitmap(scaled, 0f, 0f, Paint())
        }
        scaled.recycle()
        val dir = wallpaperDir()
        val target = File(dir, "wallpaper_${System.currentTimeMillis()}.jpg")
        val temp = File(dir, target.name + ".part")
        val ok = runCatching {
            temp.outputStream().use { flattened.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }.getOrDefault(false)
        flattened.recycle()
        if (!ok) {
            temp.delete()
            return null
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.delete()
            return null
        }
        return target
    }

    private fun applyOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        if (matrix.isIdentity) return bitmap
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun sampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        val minWidth = max(1, targetWidth / 2)
        val minHeight = max(1, targetHeight / 2)
        var size = 1
        while (width / (size * 2) >= minWidth && height / (size * 2) >= minHeight) {
            size *= 2
        }
        return size
    }

    companion object {
        const val KEY_THEME_MODE = "app_theme_mode"
        const val KEY_THEME_COLOR = "theme_color_style"
        const val KEY_THEME_COLORS = "theme_color_schemes"
        const val KEY_PURE_BLACK = "pure_black_theme"
        const val KEY_TEXT_SCALE = "app_text_scale"
        const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
        const val KEY_TAB_TRANSITION = "tab_transition"
        const val KEY_LIQUID_GLASS = "liquid_glass_mode"
        const val KEY_HAPTIC = "bottom_bar_haptic_enabled"
        const val KEY_LAUNCHER_ICON = "launcher_icon_style"
        const val KEY_COMPONENT_OPACITY = "home_component_opacity"
        const val KEY_POWER_OPACITY = "home_power_button_opacity"
        const val KEY_POEM_OPACITY = "home_poem_opacity"
        const val KEY_SENTENCE_RUNNING = "home_sentence_running"
        const val KEY_SENTENCE_STOPPED = "home_sentence_stopped"
        const val KEY_BOTTOM_BAR_IDS = "bottom_bar_destinations"
        const val KEY_NOTIFICATION_PERSISTENT = "persistent"
        const val KEY_NOTIFICATION_SPEED = "speed"
        const val KEY_NOTIFICATION_STATS_ITEMS = "stats_items"
        const val KEY_NOTIFICATION_STATS_LABELS = "stats_labels"
        const val KEY_RUNNING_TEXT = "custom_running_text"
        const val KEY_STOPPED_TEXT = "custom_stopped_text"
        const val KEY_WALLPAPER_PROPS = "wallpaper_props"
        const val KEY_FONT_FAMILY = "app_font_family"
        const val KEY_IMPORTED_FONTS = "app_imported_fonts"
    }
}

internal data class FontImportResult(
    val font: ImportedFont? = null,
    val cancelled: Boolean = false,
    val error: String? = null,
) {
    companion object {
        fun failed(error: String): FontImportResult = FontImportResult(error = error)
    }
}

internal fun refreshNotificationPlane(context: Context) {
    Thread {
        for (mode in listOf(DataPlaneState.Mode.NORMAL, DataPlaneState.Mode.EXPRESS)) {
            if (!DataPlaneState.isRunning(context, mode)) continue
            DataPlaneClient.call(
                context,
                mode,
                DataPlaneQueryService.OP_REFRESH_NOTIFICATION,
            )
        }
    }.start()
}
