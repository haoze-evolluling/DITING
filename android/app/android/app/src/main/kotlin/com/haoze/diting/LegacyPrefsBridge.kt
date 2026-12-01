package com.haoze.diting

import android.content.Context
import android.content.SharedPreferences
import com.haoze.diting.platform.ChannelResults
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class LegacyPrefsBridge(private val context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/legacy_prefs"

        val CONTAINERS = setOf(
            "dns_vpn_prefs",
            "diting_express_prefs",
            "express_vpn_prefs",
            "diting_settings",
            "diting_server_prefs",
            "automation_prefs",
            "permission_disclosures",
            "mode_permission_preferences",
            "notification_settings_prefs",
            "diting_crash_state",
            "network_tools_settings",
            "recognition_members",
            "diting_config_resources",
        )
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        if (call.method == "versionInfo") {
            result.success(versionInfo())
            return
        }
        if (call.method == "readAllAll") {
            readAllAll(result)
            return
        }
        val container = call.argument<String>("container")
        if (container == null || container !in CONTAINERS) {
            ChannelResults.error(
                result,
                "invalid_container",
                "Unknown SharedPreferences container: ${container ?: "null"}",
            )
            return
        }
        val prefs = context.getSharedPreferences(container, Context.MODE_PRIVATE)
        when (call.method) {
            "readAll" -> result.success(readable(prefs.all))
            "put" -> put(call, prefs, result)
            "remove" -> {
                val key = call.argument<String>("key")
                if (key == null) {
                    ChannelResults.error(result, "invalid_key", "Missing key")
                } else {
                    prefs.edit().remove(key).apply()
                    result.success(null)
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun versionInfo(): Map<String, Any> {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return mapOf(
            "name" to (info.versionName ?: ""),
            "code" to info.longVersionCode,
        )
    }

    private fun readAllAll(result: MethodChannel.Result) {
        Thread {
            val snapshot = HashMap<String, Map<String, Any?>>()
            for (container in CONTAINERS) {
                val prefs = context.getSharedPreferences(container, Context.MODE_PRIVATE)
                snapshot[container] = readable(prefs.all)
            }
            ChannelResults.success(result, snapshot)
        }.start()
    }

    private fun put(call: MethodCall, prefs: SharedPreferences, result: MethodChannel.Result) {
        val key = call.argument<String>("key")
        val type = call.argument<String>("type")
        val value = call.argument<Any>("value")
        if (key == null || type == null) {
            ChannelResults.error(result, "invalid_argument", "Missing key or type")
            return
        }
        val editor = prefs.edit()
        try {
            when (type) {
                "string" -> editor.putString(key, value as String)
                "bool" -> editor.putBoolean(key, value as Boolean)
                "int" -> editor.putInt(key, (value as Number).toInt())
                "long" -> editor.putLong(key, (value as Number).toLong())
                "float" -> editor.putFloat(key, (value as Number).toFloat())
                "string_set" -> editor.putStringSet(key, (value as List<*>).map { it.toString() }.toSet())
                else -> {
                    ChannelResults.error(result, "invalid_type", "Unsupported value type")
                    return
                }
            }
        } catch (error: ClassCastException) {
            ChannelResults.error(result, "invalid_value", "Value does not match type $type")
            return
        }
        editor.apply()
        result.success(null)
    }

    private fun readable(values: Map<String, *>): Map<String, Any?> =
        values.mapValues { (_, value) ->
            if (value is Set<*>) value.map { it.toString() } else value
        }
}
