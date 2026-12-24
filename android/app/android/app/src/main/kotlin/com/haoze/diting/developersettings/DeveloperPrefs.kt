package com.haoze.diting.developersettings

import android.content.Context
import java.io.File

internal const val DEVELOPER_PREFS = "dns_vpn_prefs"
internal const val KEY_DEVELOPER_MODE = "developer_mode_enabled"

internal const val DATABASE_COUNT = 7

private val DATABASES = listOf(
    "diting_normal_rules_v2",
    "diting_normal_logs_v2",
    "diting_express_rules_v2",
    "diting_express_logs_v2",
    "diting_server_rules_v2",
    "diting_server_logs_v2",
    "diting_global_v2",
)

internal object DeveloperPrefs {
    fun read(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DEVELOPER_MODE, false)

    fun write(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_DEVELOPER_MODE, value).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(DEVELOPER_PREFS, Context.MODE_PRIVATE)
}

/** 与 Flutter `_StorageCard._databaseBytes` 一致：统计 7 个数据库及 -wal/-shm 的字节数。 */
internal fun developerDatabaseBytes(context: Context): Long {
    var total = 0L
    for (name in DATABASES) {
        val base = context.applicationContext.getDatabasePath(name).path
        for (suffix in listOf("", "-wal", "-shm")) {
            val file = File(base + suffix)
            if (file.exists()) total += file.length()
        }
    }
    return total
}
