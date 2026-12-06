package com.haoze.diting.control

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.haoze.diting.server.ServerDnsService
import com.haoze.diting.server.ServerPreference

class BootAutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext: Context = context.applicationContext
        if (!DataPlaneControl.isAgreementAccepted(appContext)) return
        val mode: String = DataPlaneControl.workMode(appContext)
        if (mode == DataPlaneControl.WORK_MODE_SERVER) {
            if (!ServerPreference.autoStart(appContext)) return
            val pendingResult: BroadcastReceiver.PendingResult = goAsync()
            Thread {
                try {
                    ServerDnsService.start(
                        appContext,
                        ServerPreference.preferRoot(appContext),
                        ServerPreference.lastDnsConfig(appContext),
                    )
                } catch (error: Throwable) {
                    Log.w(TAG, "服务器模式开机自启动失败", error)
                } finally {
                    pendingResult.finish()
                }
            }.start()
            return
        }
        if (!DataPlaneControl.autoStartOnBootEnabled(appContext)) return
        val pendingResult: BroadcastReceiver.PendingResult = goAsync()
        Thread {
            try {
                val result: DataPlaneControl.Result = DataPlaneControl.start(appContext)
                if (result == DataPlaneControl.Result.NeedsApp) {
                    Log.i(TAG, "开机自启动跳过：缺少 VPN 授权或启动参数")
                }
            } catch (error: Throwable) {
                Log.w(TAG, "开机自启动失败", error)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    companion object {
        private const val TAG = "BootAutoStartReceiver"
    }
}
