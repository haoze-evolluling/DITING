package com.haoze.diting.core.rule

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile

internal class RuleSnapshotPayloadWriter(private val out: OutputStream) : Closeable {
    private var position = 0L
    private var countOffset = -1L
    private var count = 0
    private val patches = ArrayList<LongArray>()

    fun writeStart(
        filterEnabled: Boolean,
        blockIndexUsable: Boolean,
        importantBlockUsable: Boolean,
        allowIndexUsable: Boolean,
        importantAllowUsable: Boolean,
        triePaths: List<String?>,
        appAllowlist: Map<String, Set<String>>,
    ) {
        writeByte(LAYOUT)
        var flags = 0
        if (blockIndexUsable) flags = flags or 1
        if (importantBlockUsable) flags = flags or 2
        if (allowIndexUsable) flags = flags or 4
        if (importantAllowUsable) flags = flags or 8
        if (filterEnabled) flags = flags or 16
        writeByte(flags)
        for (path in triePaths) writeOptionalText(path)
        writeInt(appAllowlist.size)
        for ((packageName, domains) in appAllowlist) {
            writeText(packageName)
            writeInt(domains.size)
            for (domain in domains) writeText(domain)
        }
    }

    fun beginRows() {
        countOffset = position
        count = 0
        writeInt(0)
    }

    fun writeRow(row: EnabledRule) {
        writeText(row.pattern)
        writeText(row.source)
        var flags = 0
        if (row.important) flags = flags or 1
        if (row.appInverted) flags = flags or 2
        if (row.isWildcard) flags = flags or 4
        if (row.isRegex) flags = flags or 8
        writeByte(flags)
        writeOptionalText(row.appScope)
        writeOptionalText(row.denyallow)
        writeOptionalText(row.dnsType)
        count++
    }

    fun endRows() {
        patches.add(longArrayOf(countOffset, count.toLong()))
        countOffset = -1L
        count = 0
    }

    fun patchCounts(file: File) {
        if (patches.isEmpty()) return
        RandomAccessFile(file, "rw").use { raf ->
            for (patch in patches) {
                raf.seek(patch[0])
                val value = patch[1].toInt()
                raf.write(
                    byteArrayOf(
                        (value and 0xFF).toByte(),
                        ((value ushr 8) and 0xFF).toByte(),
                        ((value ushr 16) and 0xFF).toByte(),
                        ((value ushr 24) and 0xFF).toByte(),
                    ),
                )
            }
        }
    }

    override fun close() {
        out.flush()
        out.close()
    }

    private fun writeByte(value: Int) {
        out.write(value and 0xFF)
        position++
    }

    private fun writeInt(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
        position += 4
    }

    private fun writeText(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        out.write(bytes)
        position += bytes.size
    }

    private fun writeOptionalText(value: String?) {
        if (value == null) writeInt(NULL_TEXT) else writeText(value)
    }

    companion object {
        private const val LAYOUT = 1
        private const val NULL_TEXT = -1
    }
}
