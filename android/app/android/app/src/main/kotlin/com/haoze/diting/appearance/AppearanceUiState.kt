package com.haoze.diting.appearance

import com.haoze.diting.composeshared.ComposePageChrome
import org.json.JSONObject

internal data class AppearanceSwatch(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
)

internal data class AppearanceUiState(
    val chrome: ComposePageChrome,
    val strings: Map<String, String>,
    val swatches: Map<Int, AppearanceSwatch>,
    val initialScreen: String,
) {
    fun text(key: String, fallback: String = ""): String =
        strings[key]?.takeIf { it.isNotEmpty() } ?: fallback

    fun template(key: String, values: Map<String, Any>): String =
        formatTemplate(text(key), values)

    companion object {
        fun fromPayload(payload: Map<*, *>?): AppearanceUiState {
            val chrome = ComposePageChrome.fromPayload(payload)
            val strings = parseStrings(payload?.get("stringsJson") as? String)
            val swatches = parseSwatches(payload?.get("swatchSchemesJson") as? String)
            val initial = (payload?.get("initialScreen") as? String)
                ?.takeIf { it.isNotEmpty() } ?: "main"
            return AppearanceUiState(chrome, strings, swatches, initial)
        }

        private fun parseStrings(raw: String?): Map<String, String> {
            val json = parseJsonObject(raw) ?: return emptyMap()
            val result = HashMap<String, String>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = json.optString(key)
                if (value.isNotEmpty()) result[key] = value
            }
            return result
        }

        private fun parseSwatches(raw: String?): Map<Int, AppearanceSwatch> {
            val json = parseJsonObject(raw) ?: return emptyMap()
            val result = HashMap<Int, AppearanceSwatch>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val argb = key.toLongOrNull()?.toInt() ?: continue
                val array = json.optJSONArray(key) ?: continue
                if (array.length() < 3) continue
                result[argb] = AppearanceSwatch(
                    primary = array.optLong(0).toInt(),
                    secondary = array.optLong(1).toInt(),
                    tertiary = array.optLong(2).toInt(),
                )
            }
            return result
        }
    }
}
