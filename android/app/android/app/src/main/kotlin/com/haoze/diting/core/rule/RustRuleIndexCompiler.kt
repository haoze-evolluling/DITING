package com.haoze.diting.core.rule

import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

internal class RustRuleIndexCompiler private constructor() {
    external fun compile(packed: ByteArray, dedupeHierarchy: Boolean): ByteArray?
    external fun compileFile(packedPath: String, outputPath: String, dedupeHierarchy: Boolean): Boolean

    companion object {
        private val instance: RustRuleIndexCompiler by lazy {
            try {
                System.loadLibrary("diting_native")
                RustRuleIndexCompiler()
            } catch (error: Throwable) {
                throw IllegalStateException(
                    "native rule index writer unavailable; build it with " +
                        "`python rust/build_android.py`",
                    error,
                )
            }
        }

        fun compileDocumentToFile(
            dedupeHierarchy: Boolean,
            packedFile: File,
            outputFile: File,
            forEachRule: ((EnabledRule) -> Unit) -> Unit,
        ): Boolean {
            packedFile.parentFile?.mkdirs()
            outputFile.parentFile?.mkdirs()
            var count = 0
            DataOutputStream(
                BufferedOutputStream(FileOutputStream(packedFile), 1 shl 16),
            ).use { out ->
                out.writeInt(0)
                forEachRule { rule ->
                    writeString(out, rule.pattern)
                    writeString(out, rule.source)
                    var flags = 0
                    if (rule.isWildcard) flags = flags or 1
                    if (rule.appInverted) flags = flags or 2
                    if (rule.isRegex) flags = flags or 4
                    out.writeByte(flags)
                    writeOptionalString(out, rule.appScope)
                    writeOptionalString(out, rule.denyallow)
                    writeOptionalString(out, rule.dnsType)
                    count++
                }
                out.flush()
            }
            RandomAccessFile(packedFile, "rw").use { file ->
                file.seek(0)
                file.writeInt(count)
            }
            return instance.compileFile(
                packedFile.absolutePath,
                outputFile.absolutePath,
                dedupeHierarchy,
            )
        }

        private fun writeString(out: DataOutputStream, value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            out.writeInt(bytes.size)
            out.write(bytes)
        }

        private fun writeOptionalString(out: DataOutputStream, value: String?) {
            if (value == null) {
                out.writeInt(-1)
            } else {
                writeString(out, value)
            }
        }
    }
}
