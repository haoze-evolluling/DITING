package com.haoze.diting.platform

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal object UpdateApkDownloader {
    fun download(
        url: String,
        directory: File,
        fileName: String,
        onProgress: (Long, Long) -> Unit,
        openConnection: (URL) -> HttpURLConnection = {
            it.openConnection() as? HttpURLConnection
                ?: throw IOException("下载地址必须使用 HTTP 或 HTTPS")
        },
    ): File {
        val source = URL(url)
        if (source.protocol != "http" && source.protocol != "https") {
            throw IOException("下载地址必须使用 HTTP 或 HTTPS")
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("无法创建更新下载目录")
        }
        val target = File(directory, fileName)
        val temp = File.createTempFile(".update-", ".part", directory)
        var connection: HttpURLConnection? = null
        try {
            val http = openConnection(source).apply {
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "DITING-Android")
            }
            connection = http
            val code = http.responseCode
            if (code !in 200..299 || code == HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("服务器返回 $code")
            }
            val total = http.contentLengthLong.takeIf { it > 0L } ?: -1L
            var downloaded = 0L
            http.inputStream.use { input ->
                temp.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReported = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 256 * 1024) {
                            lastReported = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            if (downloaded == 0L || (total > 0L && downloaded != total)) {
                throw IOException("安装包下载不完整，请重试")
            }
            // Both files are in the same directory. Publish with a single rename
            // so a failed download never replaces an existing complete APK.
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
            onProgress(downloaded, total)
            return target
        } finally {
            runCatching { connection?.disconnect() }
            runCatching { temp.delete() }
        }
    }
}
