package com.haoze.diting.vpn

import android.content.ComponentCallbacks2

internal object MitmMemoryPressure {
    const val NORMAL = "normal"
    const val ELEVATED = "elevated"
    const val HIGH = "high"

    fun fromTrimLevel(level: Int): String? = when (level) {
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
        ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
        ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
        ComponentCallbacks2.TRIM_MEMORY_MODERATE -> ELEVATED

        ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
        ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> HIGH

        else -> null
    }
}