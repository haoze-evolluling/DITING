package com.haoze.diting.platform

import java.security.MessageDigest

/** SHA-1 十六进制摘要；调用方按需截取长度，用于缓存文件名。 */
internal fun sha1Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-1").digest(bytes)
        .joinToString("") { "%02x".format(it) }
