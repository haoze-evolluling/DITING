package com.haoze.diting.composeshared

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.ui.graphics.Color

/**
 * 原生 Compose 页面共用的界面快照字段：主题色、字号缩放、字体与窗口边距。
 * 键名与 Flutter 侧 `composePageChromePayload` 一一对应。
 */
internal data class ComposePageChrome(
    val colors: ComposeColors,
    val textScale: Float,
    val topInset: Float,
    val listTopPadding: Float,
    val bottomInset: Float,
    val showBack: Boolean,
    val fontFamily: String?,
    val fontPath: String?,
    val locale: String? = null,
) {
    companion object {
        fun fromPayload(payload: Map<*, *>?): ComposePageChrome {
            val defaults = ComposeColors()
            if (payload == null) {
                return ComposePageChrome(
                    colors = defaults,
                    textScale = 1f,
                    topInset = 0f,
                    listTopPadding = ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                    bottomInset = ComposeTokens.PAGE_BOTTOM_GAP,
                    showBack = true,
                    fontFamily = null,
                    fontPath = null,
                    locale = null,
                )
            }
            fun color(key: String, default: Color): Color =
                (payload[key] as? Number)?.toLong()?.let { Color((it and 0xFFFFFFFFL).toInt()) } ?: default

            fun float(key: String, default: Float): Float =
                (payload[key] as? Number)?.toFloat() ?: default

            fun bool(key: String, default: Boolean): Boolean =
                payload[key] as? Boolean ?: default

            return ComposePageChrome(
                colors = ComposeColors(
                    page = color(KEY_PAGE_COLOR, defaults.page),
                    card = color(KEY_CARD_COLOR, defaults.card),
                    block = color(KEY_BLOCK_COLOR, defaults.block),
                    inset = color(KEY_INSET_COLOR, defaults.inset),
                    floating = color(KEY_FLOATING_COLOR, defaults.floating),
                    onSurface = color(KEY_ON_SURFACE, defaults.onSurface),
                    onSurfaceVariant = color(KEY_ON_SURFACE_VARIANT, defaults.onSurfaceVariant),
                    primary = color(KEY_PRIMARY, defaults.primary),
                    onPrimary = color(KEY_ON_PRIMARY, defaults.onPrimary),
                    primaryContainer = color(KEY_PRIMARY_CONTAINER, defaults.primaryContainer),
                    secondary = color(KEY_SECONDARY, defaults.secondary),
                    onSecondary = color(KEY_ON_SECONDARY, defaults.onSecondary),
                    onPrimaryContainer = color(KEY_ON_PRIMARY_CONTAINER, defaults.onPrimaryContainer),
                    secondaryContainer = color(KEY_SECONDARY_CONTAINER, defaults.secondaryContainer),
                    onSecondaryContainer = color(KEY_ON_SECONDARY_CONTAINER, defaults.onSecondaryContainer),
                    tertiary = color(KEY_TERTIARY, defaults.tertiary),
                    tertiaryContainer = color(KEY_TERTIARY_CONTAINER, defaults.tertiaryContainer),
                    error = color(KEY_ERROR, defaults.error),
                    onError = color(KEY_ON_ERROR, defaults.onError),
                    errorContainer = color(KEY_ERROR_CONTAINER, defaults.errorContainer),
                    onErrorContainer = color(KEY_ON_ERROR_CONTAINER, defaults.onErrorContainer),
                    success = color(KEY_SUCCESS, defaults.success),
                    successContainer = color(KEY_SUCCESS_CONTAINER, defaults.successContainer),
                    onSuccessContainer = color(KEY_ON_SUCCESS_CONTAINER, defaults.onSuccessContainer),
                    warning = color(KEY_WARNING, defaults.warning),
                    warningContainer = color(KEY_WARNING_CONTAINER, defaults.warningContainer),
                    onWarningContainer = color(KEY_ON_WARNING_CONTAINER, defaults.onWarningContainer),
                    destructive = color(KEY_DESTRUCTIVE, defaults.destructive),
                    outline = color(KEY_OUTLINE, defaults.outline),
                    outlineVariant = color(KEY_OUTLINE_VARIANT, defaults.outlineVariant),
                    surface = color(KEY_SURFACE, defaults.surface),
                    surfaceContainerLowest = color(KEY_SURFACE_CONTAINER_LOWEST, defaults.surfaceContainerLowest),
                    inversePrimary = color(KEY_INVERSE_PRIMARY, defaults.inversePrimary),
                    surfaceContainerHigh = color(KEY_SURFACE_CONTAINER_HIGH, defaults.surfaceContainerHigh),
                    surfaceContainerHighest = color(
                        KEY_SURFACE_CONTAINER_HIGHEST,
                        defaults.surfaceContainerHighest,
                    ),
                    shadow = color(KEY_SHADOW, defaults.shadow),
                    scrim = color(KEY_SCRIM, defaults.scrim),
                    brightnessDark = bool(KEY_BRIGHTNESS_DARK, defaults.brightnessDark),
                ),
                textScale = float(KEY_TEXT_SCALE, 1f),
                topInset = float(KEY_TOP_INSET, 0f),
                listTopPadding = float(KEY_LIST_TOP_PADDING, ComposeTokens.PAGE_TOOLBAR_HEIGHT),
                bottomInset = float(KEY_BOTTOM_INSET, ComposeTokens.PAGE_BOTTOM_GAP),
                showBack = bool(KEY_SHOW_BACK, true),
                fontFamily = payload[KEY_FONT_FAMILY] as? String,
                fontPath = payload[KEY_FONT_PATH] as? String,
                locale = payload[KEY_LOCALE] as? String,
            )
        }

        const val KEY_PAGE_COLOR = "pageColor"
        const val KEY_CARD_COLOR = "cardColor"
        const val KEY_BLOCK_COLOR = "blockColor"
        const val KEY_INSET_COLOR = "insetColor"
        const val KEY_FLOATING_COLOR = "floatingColor"
        const val KEY_ON_SURFACE = "onSurface"
        const val KEY_ON_SURFACE_VARIANT = "onSurfaceVariant"
        const val KEY_PRIMARY = "primary"
        const val KEY_ON_PRIMARY = "onPrimary"
        const val KEY_PRIMARY_CONTAINER = "primaryContainer"
        const val KEY_SECONDARY = "secondary"
        const val KEY_ON_SECONDARY = "onSecondary"
        const val KEY_ON_PRIMARY_CONTAINER = "onPrimaryContainer"
        const val KEY_SECONDARY_CONTAINER = "secondaryContainer"
        const val KEY_ON_SECONDARY_CONTAINER = "onSecondaryContainer"
        const val KEY_TERTIARY = "tertiary"
        const val KEY_TERTIARY_CONTAINER = "tertiaryContainer"
        const val KEY_ERROR = "error"
        const val KEY_ON_ERROR = "onError"
        const val KEY_ERROR_CONTAINER = "errorContainer"
        const val KEY_ON_ERROR_CONTAINER = "onErrorContainer"
        const val KEY_SUCCESS = "success"
        const val KEY_SUCCESS_CONTAINER = "successContainer"
        const val KEY_ON_SUCCESS_CONTAINER = "onSuccessContainer"
        const val KEY_WARNING = "warning"
        const val KEY_WARNING_CONTAINER = "warningContainer"
        const val KEY_ON_WARNING_CONTAINER = "onWarningContainer"
        const val KEY_DESTRUCTIVE = "destructive"
        const val KEY_OUTLINE = "outline"
        const val KEY_OUTLINE_VARIANT = "outlineVariant"
        const val KEY_SURFACE_CONTAINER_LOWEST = "surfaceContainerLowest"
        const val KEY_INVERSE_PRIMARY = "inversePrimary"
        const val KEY_SURFACE = "surface"
        const val KEY_SURFACE_CONTAINER_HIGH = "surfaceContainerHigh"
        const val KEY_SURFACE_CONTAINER_HIGHEST = "surfaceContainerHighest"
        const val KEY_SHADOW = "shadow"
        const val KEY_SCRIM = "scrim"
        const val KEY_BRIGHTNESS_DARK = "brightnessDark"
        const val KEY_TEXT_SCALE = "textScale"
        const val KEY_TOP_INSET = "topInset"
        const val KEY_LIST_TOP_PADDING = "listTopPadding"
        const val KEY_BOTTOM_INSET = "bottomInset"
        const val KEY_SHOW_BACK = "showBack"
        const val KEY_FONT_FAMILY = "fontFamily"
        const val KEY_FONT_PATH = "fontPath"
        const val KEY_LOCALE = "locale"
    }
}

/** 把 Flutter 下发的界面快照写入 Intent extras。 */
internal fun composeIntent(context: Context, activityClass: Class<*>, payload: Map<*, *>?): Intent =
    Intent(context, activityClass).putExtras(composePayloadBundle(payload))

internal fun composePayloadBundle(payload: Map<*, *>?): Bundle {
    val extras = Bundle()
    payload?.forEach { (rawKey, value) ->
        val key = rawKey as? String ?: return@forEach
        when (val converted = toBundleValue(value)) {
            null -> Unit
            is Boolean -> extras.putBoolean(key, converted)
            is Int -> extras.putInt(key, converted)
            is Long -> extras.putLong(key, converted)
            is Float -> extras.putFloat(key, converted)
            is Double -> extras.putDouble(key, converted)
            is String -> extras.putString(key, converted)
            is Number -> extras.putDouble(key, converted.toDouble())
        }
    }
    return extras
}

private const val JSON_PREFIX = "\u0001json:"

private fun toBundleValue(value: Any?): Any? = when (value) {
    null -> null
    is Boolean, is Int, is Long, is Float, is Double, is String, is Number -> value
    is Map<*, *> -> JSON_PREFIX + org.json.JSONObject(value).toString()
    is List<*> -> JSON_PREFIX + org.json.JSONArray(value).toString()
    else -> null
}

@Suppress("DEPRECATION")
internal fun composeBundlePayload(bundle: Bundle?): Map<String, Any?> {
    if (bundle == null) return emptyMap()
    val payload = HashMap<String, Any?>(bundle.size())
    for (key in bundle.keySet()) {
        payload[key] = fromBundleValue(bundle.get(key))
    }
    return payload
}

private fun fromBundleValue(value: Any?): Any? = when (value) {
    is Bundle -> composeBundlePayload(value)
    is List<*> -> value.map { fromBundleValue(it) }
    is String -> if (value.startsWith(JSON_PREFIX)) parseJson(value.removePrefix(JSON_PREFIX)) else value
    else -> value
}

private fun parseJson(raw: String): Any? {
    val text = raw.trim()
    if (text.startsWith("[")) {
        val array = org.json.JSONArray(text)
        return (0 until array.length()).map { parseJsonValue(array.opt(it)) }
    }
    val obj = org.json.JSONObject(text)
    val map = HashMap<String, Any?>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        map[key] = parseJsonValue(obj.opt(key))
    }
    return map
}

private fun parseJsonValue(value: Any?): Any? = when (value) {
    org.json.JSONObject.NULL, null -> null
    is org.json.JSONObject -> {
        val map = HashMap<String, Any?>()
        val keys = value.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = parseJsonValue(value.opt(key))
        }
        map
    }
    is org.json.JSONArray -> (0 until value.length()).map { parseJsonValue(value.opt(it)) }
    else -> value
}

internal fun Map<*, *>.string(key: String, default: String): String =
    (this[key] as? String)?.takeIf { it.isNotEmpty() } ?: default

internal fun Map<*, *>.float(key: String, default: Float): Float =
    (this[key] as? Number)?.toFloat() ?: default

internal fun Map<*, *>.bool(key: String, default: Boolean): Boolean =
    this[key] as? Boolean ?: default


/** 解析以 JSON 字符串下发的子页面快照（如「其他设置」内嵌的子页快照）。 */
internal fun composeJsonPayload(json: String?): Map<String, Any?>? {
    if (json.isNullOrEmpty()) return null
    return runCatching {
        val obj = org.json.JSONObject(json)
        buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.get(key)
                put(key, if (value == org.json.JSONObject.NULL) null else value)
            }
        }
    }.getOrNull()
}

/** 用 JSON 字符串快照启动 Activity。 */
internal fun composeJsonIntent(context: Context, activityClass: Class<*>, json: String?): Intent =
    composeIntent(context, activityClass, composeJsonPayload(json))
