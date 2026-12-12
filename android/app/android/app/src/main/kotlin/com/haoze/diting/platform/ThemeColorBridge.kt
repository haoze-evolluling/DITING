package com.haoze.diting.platform

import android.content.Context
import android.os.Build
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class ThemeColorBridge(private val context: Context) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/theme_color"

        private const val ACCENT_COLOR = "system_accent1_500"
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "systemColor" -> result.success(systemColor())
            else -> result.notImplemented()
        }
    }

    private fun systemColor(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            val id = context.resources.getIdentifier(ACCENT_COLOR, "color", "android")
            if (id == 0) null else context.getColor(id)
        } catch (_: Exception) {
            null
        }
    }
}
