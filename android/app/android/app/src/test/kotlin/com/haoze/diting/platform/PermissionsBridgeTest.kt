package com.haoze.diting.platform

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Looper
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class PermissionsBridgeTest {
    private class RecordingActivity : Activity() {
        @Volatile
        var packageManagerThread: Thread? = null

        override fun getPackageManager(): PackageManager {
            packageManagerThread = Thread.currentThread()
            return super.getPackageManager()
        }
    }

    @Test
    fun `states probes package manager off the main thread`() {
        val activity = Robolectric.buildActivity(RecordingActivity::class.java).create().get()
        val bridge = PermissionsBridge(activity)
        val latch = CountDownLatch(1)
        val value = AtomicReference<Any?>()
        val result = object : MethodChannel.Result {
            override fun success(result: Any?) {
                value.set(result)
                latch.countDown()
            }

            override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                latch.countDown()
            }

            override fun notImplemented() {
                latch.countDown()
            }
        }

        bridge.onMethodCall(MethodCall("states", null), result)

        val deadline = System.currentTimeMillis() + 5_000
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }

        assertTrue(latch.await(1, TimeUnit.SECONDS))
        assertNotNull(value.get())
        assertNotNull(activity.packageManagerThread)
        assertNotEquals(Looper.getMainLooper().thread, activity.packageManagerThread)
        bridge.dispose()
    }
}
