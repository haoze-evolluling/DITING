package com.haoze.diting.cert

import android.content.Context
import android.net.Uri
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class CaInspectionBridge(private val context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/https_inspection"

        const val EXPORTED_CERTIFICATE_NAME = "谛听-HTTPS-Inspection-Root-CA.crt"

        private val worker = singleThreadExecutor("diting-ca")
    }

    private val repository = CaCertificateRepository(context)

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "inspectCa" -> {
                val regenerate = call.argument<Boolean>("regenerate") ?: false
                runAsync(result, "ca_inspect_failed") { repository.inspect(regenerate) }
            }
            "exportCa" -> {
                val uri = call.argument<String>("uri").orEmpty()
                runAsync(result, "ca_export_failed") { repository.export(Uri.parse(uri)) }
            }
            "saveCa" -> runAsync(result, "ca_save_failed") { repository.saveToDownloads() }
            "setMitmHostScope" -> {
                val content = call.argument<String>("content").orEmpty()
                runAsync(result, "mitm_host_scope_failed") {
                    MitmHostScopeApplier.apply(context, content)
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun runAsync(
        result: MethodChannel.Result,
        errorCode: String,
        block: () -> Any?,
    ) {
        worker.execute { ChannelResults.ship(result, runCatching(block), errorCode) }
    }
}
