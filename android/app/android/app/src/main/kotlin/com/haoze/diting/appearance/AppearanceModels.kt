package com.haoze.diting.appearance

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

internal const val APPEARANCE_UI_CONTAINER = "dns_vpn_prefs"
internal const val APPEARANCE_NOTIFICATION_CONTAINER = "notification_settings_prefs"

internal const val MAX_WALLPAPER_IMAGES = 12
internal const val MAX_WALLPAPER_BLUR = 30.0
internal const val MIN_WALLPAPER_OPACITY = 0.5
internal const val MIN_TEXT_SCALE = 0.8f
internal const val MAX_TEXT_SCALE = 1.4f
internal const val MIN_BOTTOM_BAR_ITEMS = 2
internal const val MAX_BOTTOM_BAR_ITEMS = 4

internal const val DEFAULT_PRIMARY_COLOR = 0xFF007AFF.toInt()
internal val DEFAULT_THEME_COLORS: List<Int> = listOf(
    0xFF1E293B.toInt(),
    0xFF1976D2.toInt(),
    0xFF00897B.toInt(),
    0xFFE91E63.toInt(),
    0xFF7B1FA2.toInt(),
    0xFFD97706.toInt(),
    0xFF4F46E5.toInt(),
    0xFF008FB6.toInt(),
    0xFF388E3C.toInt(),
    0xFF827717.toInt(),
    0xFF795548.toInt(),
)

private val LEGACY_THEME_SEEDS = mapOf(
    "purple" to 0xFFAF52DE.toInt(),
    "blue" to 0xFF007AFF.toInt(),
    "cyan" to 0xFF32ADE6.toInt(),
    "green" to 0xFF34C759.toInt(),
    "orange" to 0xFFFF9500.toInt(),
    "red" to 0xFFFF3B30.toInt(),
    "pink" to 0xFFFF2D55.toInt(),
    "indigo" to 0xFFD4A017.toInt(),
)

internal enum class AppThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
    }
}

internal enum class BottomBarStyle(val storageValue: String) {
    FLOATING("floating"),
    DOCKED("docked");

    companion object {
        fun fromStorage(raw: String?): BottomBarStyle =
            entries.firstOrNull { it.storageValue == raw } ?: FLOATING
    }
}

internal enum class TabTransition(val storageValue: String) {
    NONE("none"),
    FADE("fade"),
    SLIDE("slide"),
    SCALE("scale");

    companion object {
        fun fromStorage(raw: String?): TabTransition =
            entries.firstOrNull { it.storageValue == raw } ?: SLIDE
    }
}

internal enum class LiquidGlassMode(val storageValue: String) {
    NONE("none"),
    ULTRA("ultra");

    val enabled: Boolean get() = this != NONE

    companion object {
        fun fromStorage(raw: String?): LiquidGlassMode =
            entries.firstOrNull { it.storageValue == raw } ?: NONE
    }
}

internal enum class WallpaperEffect(val storageValue: String) {
    TOP("top"),
    CLEAR("clear"),
    MUTED("muted"),
    BLUR("blur"),
    FADE("fade"),
    ORIGINAL("original");

    fun fade(isLight: Boolean): Double = when (this) {
        CLEAR -> if (isLight) 0.10 else 0.22
        MUTED -> 0.30
        BLUR -> if (isLight) 0.36 else 0.50
        FADE -> if (isLight) 0.74 else 0.78
        TOP -> 0.0
        ORIGINAL -> if (isLight) 0.0 else 0.30
    }

    val blur: Double
        get() = when (this) {
            BLUR -> 16.0
            TOP -> 4.0
            else -> 0.0
        }

    fun opacity(isLight: Boolean): Double = when (this) {
        CLEAR, MUTED -> if (isLight) 0.78 else 0.74
        BLUR -> 0.74
        FADE -> 0.80
        TOP -> 1.0
        ORIGINAL -> if (isLight) 0.72 else 0.66
    }

    val saturation: Double get() = if (this == MUTED) 0.35 else 1.0

    fun titleContrast(): Double = when (this) {
        CLEAR, MUTED -> 3.5
        else -> 4.5
    }

    companion object {
        fun fromStorage(raw: String?): WallpaperEffect =
            entries.firstOrNull { it.storageValue == raw } ?: CLEAR
    }
}

internal data class WallpaperProps(
    val file: String? = null,
    val enabled: Boolean = false,
    val effect: WallpaperEffect = WallpaperEffect.CLEAR,
    val fade: Double? = null,
    val blur: Double? = null,
    val title: Double? = null,
    val opacity: Double? = null,
    val legible: Boolean = true,
    val focusX: Double = 0.5,
    val focusY: Double = 0.5,
    val separate: Boolean = false,
    val history: List<WallpaperProps> = emptyList(),
) {
    val isAdjusted: Boolean
        get() = fade != null || blur != null || title != null || opacity != null

    val blurValue: Double get() = blur ?: effect.blur

    fun fadeOf(isLight: Boolean): Double = fade ?: effect.fade(isLight)

    val files: Set<String>
        get() {
            val result = linkedSetOf<String>()
            if (file != null) result.add(file)
            history.forEach { item -> item.file?.let { result.add(it) } }
            return result
        }

    fun resetLook(): WallpaperProps =
        copy(fade = null, blur = null, title = null, opacity = null)

    private fun keep(current: String?, items: List<WallpaperProps>): List<WallpaperProps> {
        val seen = linkedSetOf<String>()
        if (current != null) seen.add(current)
        return items.filter { item ->
            val name = item.file ?: return@filter false
            seen.add(name)
        }.take(MAX_WALLPAPER_IMAGES - if (current == null) 0 else 1)
    }

    private fun withCurrent(): List<WallpaperProps> = buildList<WallpaperProps> {
        if (file != null) add(copyWith(history = emptyList()))
        addAll(history)
    }

    fun showFile(name: String): WallpaperProps {
        val saved = history.firstOrNull { it.file == name }
        val look = if (separate && saved != null) saved else this
        return look.copyWith(
            file = name,
            enabled = true,
            focusX = saved?.focusX ?: 0.5,
            focusY = saved?.focusY ?: 0.5,
            history = keep(name, withCurrent()),
        )
    }

    fun forget(name: String): WallpaperProps {
        val deletingCurrent = file == name
        val kept = history.filter { it.file != name }
        val next = if (deletingCurrent) kept.lastOrNull()?.file else file
        return copyWith(
            file = next,
            clearFile = next == null,
            enabled = if (next == null) false else enabled,
            history = keep(next, kept),
        )
    }

    fun copyWith(
        file: String? = this.file,
        clearFile: Boolean = false,
        enabled: Boolean = this.enabled,
        effect: WallpaperEffect = this.effect,
        fade: Double? = this.fade,
        clearFade: Boolean = false,
        blur: Double? = this.blur,
        clearBlur: Boolean = false,
        title: Double? = this.title,
        clearTitle: Boolean = false,
        opacity: Double? = this.opacity,
        clearOpacity: Boolean = false,
        legible: Boolean = this.legible,
        focusX: Double = this.focusX,
        focusY: Double = this.focusY,
        separate: Boolean = this.separate,
        history: List<WallpaperProps> = this.history,
    ): WallpaperProps = WallpaperProps(
        file = if (clearFile) null else file,
        enabled = enabled,
        effect = effect,
        fade = if (clearFade) null else fade,
        blur = if (clearBlur) null else blur,
        title = if (clearTitle) null else title,
        opacity = if (clearOpacity) null else opacity,
        legible = legible,
        focusX = focusX,
        focusY = focusY,
        separate = separate,
        history = history,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        file?.let { put("file", it) }
        if (enabled) put("enabled", true)
        put("effect", effect.storageValue)
        fade?.let { put("fade", it) }
        blur?.let { put("blur", it) }
        title?.let { put("title", it) }
        opacity?.let { put("opacity", it) }
        if (!legible) put("legible", false)
        if (focusX != 0.5) put("focusX", focusX)
        if (focusY != 0.5) put("focusY", focusY)
        if (separate) put("separate", true)
        if (history.isNotEmpty()) {
            put(
                "history",
                JSONArray().apply {
                    history.forEach { put(it.copyWith(history = emptyList()).toJson()) }
                },
            )
        }
    }

    companion object {
        fun fromJson(raw: Any?): WallpaperProps {
            val map = raw as? JSONObject ?: return WallpaperProps()
            val file = map.optString("file").trim().takeIf { it.isNotEmpty() }
            val historyRaw = map.optJSONArray("history")
            val history = buildList {
                if (historyRaw != null) {
                    val limit = min(historyRaw.length(), MAX_WALLPAPER_IMAGES)
                    for (i in 0 until limit) {
                        historyRaw.optJSONObject(i)?.let { add(fromJson(it)) }
                    }
                }
            }
            return WallpaperProps(
                file = file,
                enabled = map.optBoolean("enabled", false),
                effect = WallpaperEffect.fromStorage(map.optString("effect")),
                fade = doubleOf(map, "fade", 1.0),
                blur = doubleOf(map, "blur", MAX_WALLPAPER_BLUR),
                title = doubleOf(map, "title", 1.0),
                opacity = doubleOf(map, "opacity", 1.0),
                legible = map.optBoolean("legible", true),
                focusX = doubleOf(map, "focusX", 1.0) ?: 0.5,
                focusY = doubleOf(map, "focusY", 1.0) ?: 0.5,
                separate = map.optBoolean("separate", false),
                history = history,
            )
        }

        private fun doubleOf(map: JSONObject, key: String, max: Double): Double? =
            if (map.has(key) && !map.isNull(key)) {
                map.optDouble(key).takeIf { !it.isNaN() }?.coerceIn(0.0, max)
            } else {
                null
            }
    }
}

internal data class ImportedFont(
    val family: String,
    val label: String,
    val path: String,
)

internal enum class NotificationStatItem(val id: String, val glyph: Int) {
    TOTAL("total", 0xea70),
    PASSED("passed", 0xea67),
    FILTERED("filtered", 0xeaa5),
    FAILED("failed", 0xea05),
    CACHED("cached", 0xea88),
    REWRITTEN("rewritten", 0xea03),
    SPEED("speed", 0xeab1);

    val labelKey: String
        get() = when (this) {
            TOTAL -> "notificationStatTotal"
            PASSED -> "logPassed"
            FILTERED -> "logFiltered"
            FAILED -> "commonFailed"
            CACHED -> "logCacheHits"
            REWRITTEN -> "commonRewrite"
            SPEED -> "notificationStatSpeed"
        }

    companion object {
        fun fromId(id: String): NotificationStatItem? = entries.firstOrNull { it.id == id }
        fun fromName(raw: String): NotificationStatItem? = when (raw) {
            "total" -> TOTAL
            "passed" -> PASSED
            "filtered" -> FILTERED
            "failed" -> FAILED
            "cached" -> CACHED
            "rewritten" -> REWRITTEN
            "speed" -> SPEED
            else -> null
        }
    }
}

internal data class BottomBarDestination(
    val id: String,
    val labelKey: String,
    val glyph: Int,
) {
    val filledGlyph: Int
        get() = when (id) {
            "home" -> 0xfe1f
            "feature_hub" -> 0xf699
            "app_traffic_stats" -> 0xf670
            "settings" -> 0xf69e
            else -> glyph
        }

    companion object {
        val ALL = listOf(
            BottomBarDestination("home", "bottomBarHome", 0xf02c),
            BottomBarDestination("feature_hub", "bottomBarFeatureHub", 0xeb10),
            BottomBarDestination("log_dashboard", "bottomBarLogDashboard", 0xfea7),
            BottomBarDestination("app_traffic_stats", "bottomBarAppTraffic", 0xea5d),
            BottomBarDestination("network_tools", "bottomBarNetworkTools", 0xebca),
            BottomBarDestination("settings", "bottomBarSettings", 0xeb20),
        )
        val DEFAULT_IDS = listOf("home", "feature_hub", "log_dashboard")

        fun fromId(id: String): BottomBarDestination? = ALL.firstOrNull { it.id == id }
        fun fromStorage(raw: String?): BottomBarDestination? = fromId(raw ?: return null)
    }
}

internal data class AppearanceData(
    val themeMode: AppThemeMode,
    val selectedColor: Int?,
    val themeColors: List<Int>,
    val pureBlack: Boolean,
    val textScale: Float,
    val bottomBarStyle: BottomBarStyle,
    val tabTransition: TabTransition,
    val liquidGlass: LiquidGlassMode,
    val hapticEnabled: Boolean,
    val launcherIconStyle: String,
    val homeOpacityPowerButton: Float,
    val homeOpacityPoem: Float,
    val homeSentenceRunning: String,
    val homeSentenceStopped: String,
    val bottomBarIds: List<String>,
    val notificationPersistent: Boolean,
    val notificationStats: List<NotificationStatItem>,
    val notificationRunningText: String,
    val notificationStoppedText: String,
    val wallpaper: WallpaperProps,
    val fontFamily: String?,
    val importedFonts: List<ImportedFont>,
    val systemColor: Int?,
) {
    fun fontLabel(strings: Map<String, String>): String {
        val family = fontFamily ?: return strings["fontSystemDefault"].orEmpty()
        return importedFonts.firstOrNull { it.family == family }?.label ?: family
    }

    fun fontPath(): String? =
        fontFamily?.let { family -> importedFonts.firstOrNull { it.family == family }?.path }

    fun themeColorLabel(strings: Map<String, String>): String =
        if (selectedColor == null) {
            if (systemColor != null) strings["appearanceDynamicColor"].orEmpty()
            else strings["commonFollowSystem"].orEmpty()
        } else {
            themeColorHex(selectedColor)
        }

    fun isThemeColorDefault(): Boolean =
        selectedColor == null && themeColors == DEFAULT_THEME_COLORS
}

internal fun themeColorHex(color: Int): String {
    val value = color.toLong() and 0xFFFFFFFFL
    val alpha = ((value shr 24) and 0xFF).toInt()
    val rgb = (value and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
    if (alpha == 0xFF) return "#$rgb"
    val alphaHex = alpha.toString(16).padStart(2, '0').uppercase()
    return "#$alphaHex$rgb"
}

internal fun decodeThemeColor(raw: String?): Int? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty() || value == "system" || value == "dynamic") return null
    if (value.startsWith("#")) {
        return value.substring(1).toLongOrNull(16)?.let { (it and 0xFFFFFFFFL).toInt() }
    }
    return LEGACY_THEME_SEEDS[value]
}

internal fun encodeThemeColor(color: Int?): String =
    if (color == null) "system"
    else "#${(color.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0').uppercase()}"

internal fun isLegacyThemeColor(raw: String?): Boolean {
    val value = raw?.trim().orEmpty()
    return value.isNotEmpty() && value != "system" && value != "dynamic" && !value.startsWith("#")
}

internal fun clampTextScale(value: Float): Float =
    value.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)

internal fun parseColorInput(input: String): Int? {
    val clean = input.trim().replace(" ", "").lowercase()
    if (Regex("^#?[0-9a-f]{6}$").matches(clean)) {
        val hex = if (clean.startsWith("#")) clean.substring(1) else clean
        val parsed = ("ff$hex").toLongOrNull(16) ?: return null
        return (parsed and 0xFFFFFFFFL).toInt()
    }
    if (Regex("^#?[0-9a-f]{8}$").matches(clean)) {
        val hex = if (clean.startsWith("#")) clean.substring(1) else clean
        val parsed = hex.toLongOrNull(16) ?: return null
        return (parsed and 0xFFFFFFFFL).toInt()
    }
    val match = Regex("^rgba?\\((\\d+),(\\d+),(\\d+)(?:,([\\d.]+))?\\)$").matchEntire(clean)
    if (match != null) {
        val r = match.groupValues[1].toIntOrNull() ?: return null
        val g = match.groupValues[2].toIntOrNull() ?: return null
        val b = match.groupValues[3].toIntOrNull() ?: return null
        val alphaText = match.groupValues[4]
        val alpha = if (alphaText.isEmpty()) 1.0 else alphaText.toDoubleOrNull() ?: 1.0
        val alphaValue = kotlin.math.round(alpha * 255).toInt().coerceIn(0, 255)
        return (alphaValue shl 24) or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }
    return null
}

internal fun parseJsonObject(raw: String?): JSONObject? {
    if (raw.isNullOrBlank()) return null
    return runCatching { JSONObject(raw) }.getOrNull()
}

internal fun parseJsonArray(raw: String?): JSONArray? {
    if (raw.isNullOrBlank()) return null
    return runCatching { JSONArray(raw) }.getOrNull()
}

internal fun JSONArray.stringList(): List<String> = buildList {
    for (i in 0 until length()) {
        val value = opt(i) as? String ?: continue
        if (value.isNotEmpty()) add(value)
    }
}

internal fun JSONArray.intList(): List<Int> = buildList {
    for (i in 0 until length()) {
        val value = opt(i) as? Number ?: continue
        add(value.toLong().toInt())
    }
}

internal fun parseFonts(raw: String?): List<ImportedFont> {
    val array = parseJsonArray(raw) ?: return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val family = obj.optString("family")
            val path = obj.optString("path")
            if (family.isEmpty() || path.isEmpty()) continue
            val label = obj.optString("label").takeIf { it.isNotEmpty() } ?: family
            add(ImportedFont(family, label, path))
        }
    }
}

internal fun formatTemplate(template: String, values: Map<String, Any>): String {
    var result = template
    for ((key, value) in values) {
        result = result.replace("{$key}", value.toString())
    }
    return result
}

internal fun normalizeOpacity(value: Double): Float =
    value.coerceIn(0.1, 1.0).toFloat()

internal fun clampTextScale(value: Double): Float =
    clampTextScale(value.toFloat())

@Suppress("unused")
private fun unusedMath() = Pair(max(1, 2), min(1, 2))
