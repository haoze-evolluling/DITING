package com.haoze.diting.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class RuntimeLogStoreTest {
    @Test
    fun `new files stay unique when restarted within the same second`() {
        val context = RuntimeEnvironment.getApplication()
        val files = (0 until 5).map { RuntimeLogStore.newFile(context) }
        assertEquals(files.size, files.map { it.name }.toSet().size)
        assertTrue(files.all { it.name.startsWith("runtime-") && it.name.endsWith(".log") })
        assertTrue(files.all { it.exists() })
    }
}
