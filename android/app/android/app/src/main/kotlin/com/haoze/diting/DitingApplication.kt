package com.haoze.diting

import android.app.Application
import android.util.Log
import com.haoze.diting.automation.AutomationNetworkObserver
import com.haoze.diting.automation.ScheduleController
import com.haoze.diting.automation.StateBroadcaster
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.log.AutoCleanupScheduler
import com.haoze.diting.log.CrashLogWriter
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.platform.CrashGuard
import com.haoze.diting.platform.ServerModeRetirement
import com.haoze.diting.platform.singleThreadExecutor

class DitingApplication : Application() {
    private val startup = singleThreadExecutor("diting-startup")
    private val dataPlaneObserver = singleThreadExecutor("diting-dataplane-observer")

    override fun onCreate() {
        super.onCreate()
        RuntimeEventLog.install(this)
        installUncaughtHandler()
        startup.execute {
            RuntimeEventLog.info("app", "create")
            if (isMainProcess()) ServerModeRetirement.purge(this)
        }
        if (!isMainProcess()) return
        FloatingLogOverlay.register(this)
        observeDataPlane()
        runCatching { AutomationNetworkObserver.start(this) }
            .onFailure { Log.w(TAG, "启动网络自动化监听失败", it) }
        Thread({
            runCatching { ScheduleController.install(this) }
                .onFailure { Log.w(TAG, "安装定时心跳任务失败", it) }
            runCatching { ScheduleController.syncNext(this) }
                .onFailure { Log.w(TAG, "初始化定时任务失败", it) }
            runCatching { AutoCleanupScheduler.install(this) }
                .onFailure { Log.w(TAG, "初始化自动清理任务失败", it) }
        }, "diting-schedule-init").apply { isDaemon = true }.start()
    }

    companion object {
        private const val TAG = "DitingApplication"
    }

    private fun isMainProcess(): Boolean = Application.getProcessName() == packageName

    private fun observeDataPlane() {
        val sync = {
            dataPlaneObserver.execute {
                val running = DataPlaneState.isRunning(
                    this,
                    DataPlaneState.Mode.NORMAL,
                    DataPlaneState.Mode.EXPRESS,
                )
                FloatingLogOverlay.setVpnRunning(this, running)
                runCatching { StateBroadcaster.broadcast(this) }
            }
        }
        DataPlaneState.addListener(this) { sync() }
        sync()
    }

    private fun installUncaughtHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                RuntimeEventLog.fatal(
                    "crash",
                    "uncaught",
                    "thread" to thread.name,
                    "error" to error.toString(),
                )
            }
            runCatching { CrashLogWriter.write(this, thread, error) }
            runCatching { CrashGuard.exportFromCrashHandler(applicationContext) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }
}
