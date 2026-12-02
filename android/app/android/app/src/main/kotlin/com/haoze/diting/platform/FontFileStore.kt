package com.haoze.diting.platform

import android.content.Context
import java.io.File

/**
 * 自定义字体文件的导入校验、落盘与删除。
 *
 * 字体只按内容摘要存到应用私有目录，避免文件名冲突；删除时也只允许操作该目录。
 */
internal class FontFileStore(private val context: Context) {

    fun save(bytes: ByteArray): File {
        require(bytes.size >= MIN_FONT_BYTES) { "这不是有效的字体文件" }
        require(isSfnt(bytes)) { "只支持 TTF / OTF 字体文件" }
        val dir = directory().apply { mkdirs() }
        val digest = sha1Hex(bytes).take(20)
        return File(dir, "$digest.ttf").apply { writeBytes(bytes) }
    }

    fun delete(path: String) {
        runCatching {
            val dir = directory()
            val target = File(path)
            if (target.parentFile?.canonicalPath == dir.canonicalPath) {
                target.delete()
            }
        }
    }

    private fun directory(): File = File(context.filesDir, FONT_DIR)

    private fun isSfnt(bytes: ByteArray): Boolean {
        val magic = bytes.copyOfRange(0, 4)
        return (magic[0].toInt() == 0 && magic[1].toInt() == 1) ||
            (magic[0] == 'O'.code.toByte() && magic[1] == 'T'.code.toByte()) ||
            (magic[0] == 't'.code.toByte() && magic[1] == 'r'.code.toByte()) ||
            (magic[0] == 't'.code.toByte() && magic[1] == 't'.code.toByte() &&
                magic[2] == 'c'.code.toByte())
    }

    companion object {
        private const val FONT_DIR = "fonts"
        private const val MIN_FONT_BYTES = 1024
    }
}
