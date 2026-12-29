package com.haoze.diting.log

import android.content.Context
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AutoCleanupServiceLoopTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
    }

    @After
    fun tearDown() {
        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_VPN)
        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_SERVER)
    }

    @Test
    fun `loop stays alive until every owner releases`() {
        AutoCleanupServiceLoop.acquire(context, AutoCleanupServiceLoop.OWNER_VPN)
        AutoCleanupServiceLoop.acquire(context, AutoCleanupServiceLoop.OWNER_SERVER)
        assertTrue(AutoCleanupServiceLoop.isRunning())

        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_VPN)
        assertTrue(AutoCleanupServiceLoop.isRunning())

        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_SERVER)
        assertFalse(AutoCleanupServiceLoop.isRunning())
    }

    @Test
    fun `releasing an unknown owner keeps the loop running`() {
        AutoCleanupServiceLoop.acquire(context, AutoCleanupServiceLoop.OWNER_SERVER)

        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_VPN)

        assertTrue(AutoCleanupServiceLoop.isRunning())
    }
}
