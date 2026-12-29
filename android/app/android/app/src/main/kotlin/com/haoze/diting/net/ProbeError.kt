package com.haoze.diting.net

internal class ProbeError(
    val code: String,
    val args: Map<String, Any?> = emptyMap(),
    message: String? = null,
) : Exception(message ?: code)
