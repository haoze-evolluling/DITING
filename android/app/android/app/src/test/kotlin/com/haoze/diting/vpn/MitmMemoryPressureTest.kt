package com.haoze.diting.vpn

import android.content.ComponentCallbacks2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MitmMemoryPressureTest {
    @Test fun foregroundPressureLevelsMapToElevatedOrHigh() {
        assertEquals(
            MitmMemoryPressure.ELEVATED,
            MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE),
        )
        assertEquals(
            MitmMemoryPressure.HIGH,
            MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL),
        )
    }

    @Test fun backgroundPressureLevelsMapToElevatedOrHigh() {
        assertEquals(
            MitmMemoryPressure.ELEVATED,
            MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND),
        )
        assertEquals(
            MitmMemoryPressure.ELEVATED,
            MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_MODERATE),
        )
        assertEquals(
            MitmMemoryPressure.HIGH,
            MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_COMPLETE),
        )
    }

    @Test fun unrelatedLevelsAreIgnored() {
        assertNull(MitmMemoryPressure.fromTrimLevel(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertNull(MitmMemoryPressure.fromTrimLevel(0))
    }
}