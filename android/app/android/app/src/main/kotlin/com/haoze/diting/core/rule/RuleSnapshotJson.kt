package com.haoze.diting.core.rule

internal object RuleSnapshotJson {
    private const val HEX = "0123456789abcdef"

    fun appendString(out: StringBuilder, value: String) {
        out.append('"')
        for (character in value) {
            when (character) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    val code = character.code
                    if (code < 0x20) {
                        out.append("\\u00")
                        out.append(HEX[code ushr 4])
                        out.append(HEX[code and 0x0F])
                    } else {
                        out.append(character)
                    }
                }
            }
        }
        out.append('"')
    }

    fun appendStringArray(out: StringBuilder, values: List<String>) {
        out.append('[')
        var first = true
        for (value in values) {
            if (!first) out.append(',')
            first = false
            appendString(out, value)
        }
        out.append(']')
    }

    fun appendBoolean(out: StringBuilder, value: Boolean) {
        out.append(if (value) "true" else "false")
    }
}
