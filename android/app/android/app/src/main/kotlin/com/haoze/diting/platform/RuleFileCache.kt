package com.haoze.diting.platform

import android.content.Context
import android.net.Uri
import java.io.File
import java.security.MessageDigest

class RuleFileCache(context: Context) {

    private val dir = File(context.filesDir, "rules").apply { mkdirs() }

    fun write(uri: Uri, text: String) {
        runCatching {
            val target = fileFor(uri)
            val temp = File(target.parentFile, target.name + ".part")
            temp.writeText(text)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) temp.delete()
        }
    }

    fun read(uri: Uri): String? = runCatching {
        val file = fileFor(uri)
        if (file.exists() && file.length() > 0) file.readText() else null
    }.getOrNull()

    fun delete(uri: Uri) {
        runCatching { fileFor(uri).delete() }
    }

    private fun fileFor(uri: Uri): File =
        File(dir, "rule_" + sha1Hex(uri.toString().toByteArray()).take(24) + ".txt")
}

/** SHA-1 十六进制摘要；调用方按需截取长度，用于缓存文件名。 */
internal fun sha1Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-1").digest(bytes)
        .joinToString("") { "%02x".format(it) }
