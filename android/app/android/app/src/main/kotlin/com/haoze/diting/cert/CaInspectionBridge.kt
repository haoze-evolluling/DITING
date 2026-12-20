package com.haoze.diting.cert

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.engine.Engine
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.json.JSONObject

class CaInspectionBridge(private val context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/https_inspection"

        const val EXPORTED_CERTIFICATE_NAME = "谛听-HTTPS-Inspection-Root-CA.crt"

        private val worker = singleThreadExecutor("diting-ca")

        private const val MITM_DIR = "go-mitm"
        private const val CA_CERT_FILE = "ca.crt"
        private const val CA_KEY_FILE = "ca.key"
        private const val MITM_BLACKLIST_FILE = "mitm_blacklist.txt"
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "inspectCa" -> {
                val regenerate = call.argument<Boolean>("regenerate") ?: false
                runAsync(result, "ca_inspect_failed") { inspect(regenerate) }
            }
            "exportCa" -> {
                val uri = call.argument<String>("uri").orEmpty()
                runAsync(result, "ca_export_failed") { export(Uri.parse(uri)) }
            }
            "saveCa" -> runAsync(result, "ca_save_failed") { saveToDownloads() }
            "setMitmHostScope" -> {
                val content = call.argument<String>("content").orEmpty()
                runAsync(result, "mitm_host_scope_failed") { setHostScope(content) }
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

    private fun setHostScope(content: String): String = mitmAnswer(
        DataPlaneQueryService.OP_SET_MITM_HOST_SCOPE,
        DataPlaneQueryService.INACTIVE_HOST_LIST,
        JSONObject().put("content", content),
    )

    /**
     * The MITM engine lives in the data-plane process, so the answer comes back
     * over the query Binder. A stopped data plane is the ordinary "tunnel not
     * running" answer; only a genuine transport failure throws, which
     * [runAsync] reports to the caller as a channel error.
     */
    private fun mitmAnswer(op: String, inactive: String, args: JSONObject = JSONObject()): String {
        val outcome = DataPlaneClient.call(context, DataPlaneClient.activeMode(context), op, args)
        outcome.textOrNull()?.let { return it }
        if (outcome.inactive) return inactive
        throw IllegalStateException(outcome.errorOrNull())
    }

    private fun inspect(regenerate: Boolean): Map<String, Any?> {
        if (regenerate) reset()

        val cached = if (regenerate) null else readCachedPem()
        val text = when (val outcome = if (cached != null) Success(cached) else generate()) {
            is Failure -> return unavailable(outcome.message)
            is Success -> outcome.value
        }
        if (text.isEmpty()) return unavailable("证书引擎未返回根证书")

        val fingerprint = runCatching { fingerprintOfPem(text) }.getOrNull()
        return mapOf(
            "available" to true,
            "installed" to (fingerprint != null && isInstalled(fingerprint)),
            "fingerprintSha256" to fingerprint,
            "pem" to text,
            "error" to if (fingerprint == null) "根证书无法解析" else null,
        )
    }

    private fun unavailable(error: String?): Map<String, Any?> = mapOf(
        "available" to false,
        "installed" to false,
        "fingerprintSha256" to null,
        "pem" to null,
        "error" to error,
    )

    private fun saveToDownloads(): Map<String, Any?> {
        val pem = currentPem()
            ?: return saveResult(false, null, "还没有可用证书，请先重新生成根证书")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveToPrivateDownloads(pem)
        }
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, EXPORTED_CERTIFICATE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/x-x509-ca-cert")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return saveResult(false, null, "无法在下载目录创建文件")
            val stream = resolver.openOutputStream(uri)
                ?: return saveResult(false, null, "无法写入下载目录")
            stream.use { it.write(pem.toByteArray(Charsets.UTF_8)) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            saveResult(true, "Download/$EXPORTED_CERTIFICATE_NAME", null)
        }.getOrElse { saveToPrivateDownloads(pem) }
    }

    private fun saveToPrivateDownloads(pem: String): Map<String, Any?> = runCatching {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!root.exists()) root.mkdirs()
        val file = File(root, EXPORTED_CERTIFICATE_NAME)
        file.writeText(pem, Charsets.UTF_8)
        saveResult(true, file.absolutePath, null)
    }.getOrElse { saveResult(false, null, describe(it)) }

    private fun saveResult(saved: Boolean, name: String?, error: String?): Map<String, Any?> =
        mapOf("saved" to saved, "name" to name, "error" to error)

    private fun export(uri: Uri) {
        val pem = currentPem() ?: error("证书引擎未返回根证书")
        val stream = context.contentResolver.openOutputStream(uri, "w")
            ?: error("无法写入所选位置")
        stream.use { it.write(pem.toByteArray(Charsets.UTF_8)) }
    }

    private fun currentPem(): String? = readCachedPem() ?: (generate() as? Success)?.value

    private fun readCachedPem(): String? = runCatching {
        File(certificateDirectory(), CA_CERT_FILE)
            .takeIf { it.isFile }
            ?.readText(Charsets.UTF_8)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun generate(): Outcome = runCatching {
        val engine = Engine()
        try {
            engine.startStackMitm(certificateDirectory().absolutePath)
        } finally {
            runCatching { engine.stopStackMitm() }
            runCatching { engine.stop() }
            runCatching { engine.close() }
        }
    }.fold(
        onSuccess = { Success(it) },
        onFailure = { Failure(describe(it)) },
    )

    private fun reset() {
        val managed = setOf(CA_CERT_FILE, CA_KEY_FILE, MITM_BLACKLIST_FILE)
        certificateDirectory().listFiles()
            ?.filter { it.name in managed }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun certificateDirectory(): File =
        File(context.filesDir, MITM_DIR).apply { mkdirs() }

    private fun isInstalled(fingerprint: String): Boolean = runCatching {
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        store.aliases().asSequence()
            .filter { it.startsWith("user:") }
            .mapNotNull { store.getCertificate(it) as? X509Certificate }
            .any { certificate -> fingerprintOfBytes(certificate.encoded) == fingerprint }
    }.getOrDefault(false)

    private fun fingerprintOfPem(pem: String): String {
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(pem.byteInputStream()) as X509Certificate
        return fingerprintOfBytes(certificate.encoded)
    }

    private fun fingerprintOfBytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString(":") { "%02X".format(it) }

    private fun describe(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            error is UnsatisfiedLinkError -> "证书引擎加载失败：$message"
            message.isEmpty() -> error.javaClass.simpleName
            else -> message
        }
    }

    private sealed interface Outcome

    private class Success(val value: String) : Outcome

    private class Failure(val message: String) : Outcome
}
