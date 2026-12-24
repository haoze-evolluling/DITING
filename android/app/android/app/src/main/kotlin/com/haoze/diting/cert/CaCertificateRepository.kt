package com.haoze.diting.cert

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.haoze.diting.engine.Engine
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** 根证书的生成、检查与导出，供 Flutter 通道和独立 Compose Activity 共用。 */
internal class CaCertificateRepository(context: Context) {
    private val app = context.applicationContext

    fun inspect(regenerate: Boolean): Map<String, Any?> {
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

    fun saveToDownloads(): Map<String, Any?> {
        val pem = currentPem()
            ?: return saveResult(false, null, "还没有可用证书，请先重新生成根证书")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveToPrivateDownloads(pem)
        }
        return runCatching {
            val resolver = app.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, CaInspectionBridge.EXPORTED_CERTIFICATE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/x-x509-ca-cert")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法在下载目录创建文件")
            val stream = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("无法写入下载目录")
            stream.use { it.write(pem.toByteArray(Charsets.UTF_8)) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            saveResult(true, "Download/${CaInspectionBridge.EXPORTED_CERTIFICATE_NAME}", null)
        }.getOrElse { saveToPrivateDownloads(pem) }
    }

    fun export(uri: Uri) {
        val pem = currentPem() ?: error("证书引擎未返回根证书")
        val stream = app.contentResolver.openOutputStream(uri, "w")
            ?: error("无法写入所选位置")
        stream.use { it.write(pem.toByteArray(Charsets.UTF_8)) }
    }

    private fun saveToPrivateDownloads(pem: String): Map<String, Any?> = runCatching {
        val root = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(app.filesDir, "downloads")
        if (!root.exists()) root.mkdirs()
        val file = File(root, CaInspectionBridge.EXPORTED_CERTIFICATE_NAME)
        file.writeText(pem, Charsets.UTF_8)
        saveResult(true, file.absolutePath, null)
    }.getOrElse { saveResult(false, null, describe(it)) }

    private fun saveResult(saved: Boolean, name: String?, error: String?): Map<String, Any?> =
        mapOf("saved" to saved, "name" to name, "error" to error)

    private fun unavailable(error: String?): Map<String, Any?> = mapOf(
        "available" to false,
        "installed" to false,
        "fingerprintSha256" to null,
        "pem" to null,
        "error" to error,
    )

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
        File(app.filesDir, MITM_DIR).apply { mkdirs() }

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

    companion object {
        const val MITM_DIR = "go-mitm"
        const val CA_CERT_FILE = "ca.crt"
        const val CA_KEY_FILE = "ca.key"
        const val MITM_BLACKLIST_FILE = "mitm_blacklist.txt"
    }
}
