package com.haoze.diting.platform

import android.content.Context
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.log.AppDatabase
import com.haoze.diting.log.DbWriteHealth
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class DbHealthBridge(private val context: Context) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/db_health"

        private fun logDatabase(context: Context): String =
            RuleDataset.active(context).logsDatabase()

        private val workers = singleThreadExecutor("diting-db-health")
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "status" -> workers.execute {
                ChannelResults.ship(
                    result,
                    runCatching { DbWriteHealth.snapshot() + probe() },
                    "db_health_failed",
                )
            }
            "backup", "backupIfDue" -> {
                val database = call.argument<String>("database").orEmpty()
                if (database.isBlank()) {
                    ChannelResults.error(result, "badRequest", "missing database")
                } else {
                    val dueOnly = call.method == "backupIfDue"
                    workers.execute {
                        ChannelResults.ship(
                            result,
                            runCatching {
                                if (dueOnly) {
                                    DatabaseRecoveryStore.backupIfDue(
                                        context.applicationContext,
                                        database,
                                    )
                                } else {
                                    DatabaseRecoveryStore.backup(
                                        context.applicationContext,
                                        database,
                                    )
                                }
                            },
                            "backup_failed",
                        )
                    }
                }
            }
            "preflight" -> {
                val database = call.argument<String>("database").orEmpty()
                if (database.isBlank()) {
                    ChannelResults.error(result, "badRequest", "missing database")
                } else {
                    workers.execute {
                        ChannelResults.ship(
                            result,
                            runCatching {
                                AppDatabase.preflight(context.applicationContext, database)
                            },
                            "preflight_failed",
                        )
                    }
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun probe(): Map<String, Any> {
        val database = logDatabase(context.applicationContext)
        return runCatching {
            AppDatabase.probe(context.applicationContext, database)
        }.getOrElse { error ->
            mapOf(
                "probeDatabase" to database,
                "probeOk" to false,
                "probeCause" to "${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }
}
